package com.eucup;

import com.eucup.support.PostgresIntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.*;
import java.util.stream.StreamSupport;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The whole application against PostgreSQL, through its HTTP API: create a tournament,
 * play the round of 32 with instant simulation, advance, and read the bracket.
 */
@SpringBootTest
@AutoConfigureMockMvc
class TournamentFlowTest extends PostgresIntegrationTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    ObjectMapper json;

    @Test
    void createPlayRoundOf32AndAdvance() throws Exception {
        JsonNode tournament = postJson("/api/tournaments", Map.of("name", "Flow Cup", "userClubIndex", 3, "seed", 2026));
        long id = tournament.get("id").asLong();
        assertEquals(2026, tournament.get("seed").asLong());
        assertEquals("R32", tournament.get("currentRound").asText());

        // 32 clubs with full squads; the user manages the one at index 3
        List<JsonNode> clubs = list(getJson("/api/clubs?tournamentId=" + id));
        assertEquals(32, clubs.size());
        long userClubId = clubs.stream().filter(c -> c.get("userManaged").asBoolean()).findFirst().orElseThrow().get("id").asLong();
        assertEquals(25, getJson("/api/clubs/" + userClubId + "/squad").size());

        // Round of 32: 16 matches, every club exactly once
        List<JsonNode> r32 = list(getJson("/api/tournaments/" + id + "/bracket"));
        assertEquals(16, r32.size());
        assertEquals(32, r32.stream().flatMap(m -> clubIds(m).stream()).distinct().count());

        // AI matches instantly, then the user's match
        postJson("/api/matches/simulate-remaining", Map.of("tournamentId", id, "round", "R32", "userClubId", userClubId));
        JsonNode userMatch = r32.stream().filter(m -> clubIds(m).contains(userClubId)).findFirst().orElseThrow();
        assertEquals("SCHEDULED", getJson("/api/matches/" + userMatch.get("id").asLong()).get("status").asText(),
                "simulate-remaining must skip the user's match");
        postJson("/api/matches/" + userMatch.get("id").asLong() + "/simulate", Map.of());

        // Every match completed with a winner and stored events
        List<JsonNode> played = list(getJson("/api/tournaments/" + id + "/bracket"));
        for (JsonNode m : played) {
            assertEquals("COMPLETED", m.get("status").asText());
            assertNotEquals(m.get("homeScore").asInt(), m.get("awayScore").asInt());
            assertFalse(getJson("/api/matches/" + m.get("id").asLong() + "/events").isEmpty());
        }

        // Advance: 8 R16 fixtures between the 16 winners
        JsonNode advanced = postJson("/api/tournaments/" + id + "/advance", Map.of());
        assertEquals("R16", advanced.get("currentRound").asText());

        Set<Long> winners = new HashSet<>();
        played.forEach(m -> winners.add(m.get("winnerId").asLong()));
        List<JsonNode> r16 = list(getJson("/api/tournaments/" + id + "/bracket")).stream()
                .filter(m -> m.get("round").asText().equals("R16")).toList();
        assertEquals(8, r16.size());
        Set<Long> r16Clubs = new HashSet<>();
        r16.forEach(m -> r16Clubs.addAll(clubIds(m)));
        assertEquals(winners, r16Clubs);
        assertTrue(r16.stream().allMatch(m -> m.get("status").asText().equals("SCHEDULED")));
    }

    @Test
    void cannotAdvanceBeforeTheRoundIsPlayed() throws Exception {
        long id = postJson("/api/tournaments", Map.of("name", "Early Cup")).get("id").asLong();
        mvc.perform(post("/api/tournaments/" + id + "/advance"))
                .andExpect(status().is4xxClientError());
    }

    // --- Helpers ------------------------------------------------------------------

    private JsonNode postJson(String url, Object body) throws Exception {
        String response = mvc.perform(post(url).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)))
                .andExpect(status().is2xxSuccessful())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(response);
    }

    private JsonNode getJson(String url) throws Exception {
        return json.readTree(mvc.perform(get(url)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }

    private static List<JsonNode> list(JsonNode array) {
        return StreamSupport.stream(array.spliterator(), false).toList();
    }

    private static List<Long> clubIds(JsonNode match) {
        return List.of(match.get("homeClubId").asLong(), match.get("awayClubId").asLong());
    }
}
