package com.eucup;

import com.eucup.model.Match;
import com.eucup.model.MatchEvent;
import com.eucup.repository.MatchEventRepository;
import com.eucup.repository.MatchRepository;
import com.eucup.service.TournamentService;
import com.eucup.support.PostgresIntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.TestPropertySource;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.*;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The live match over real HTTP: kick off once, watch any number of times. GET /live only
 * reads stored events, so watching twice, or reconnecting mid-match, never changes the match.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestPropertySource(properties = {
        "eucup.stream.match-duration=2s",
        "eucup.stream.max-concurrent=2"
})
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class LiveMatchTest extends PostgresIntegrationTest {

    @LocalServerPort
    int port;

    @Autowired
    TournamentService tournamentService;

    @Autowired
    MatchRepository matchRepository;

    @Autowired
    MatchEventRepository matchEventRepository;

    @Autowired
    ObjectMapper json;

    final HttpClient http = HttpClient.newHttpClient();
    final Deque<Long> unplayed = new ArrayDeque<>();

    @BeforeAll
    void tournament() {
        long id = tournamentService.createTournament("Live Cup", 0L, 77L).getId();
        tournamentService.getBracket(id).forEach(m -> unplayed.add(m.getId()));
    }

    /** One SSE event as received. */
    record Sse(String id, String name, JsonNode data) {}

    // --- Kickoff ----------------------------------------------------------------

    @Test
    void liveBeforeKickoff_is409() throws Exception {
        assertEquals(409, get("/api/matches/" + unplayed.peek() + "/live").statusCode());
    }

    @Test
    void kickoffIsIdempotent() throws Exception {
        long id = unplayed.pop();
        JsonNode first = post("/api/matches/" + id + "/kickoff");
        int events = matchEventRepository.findByMatchIdOrderByIdAsc(id).size();

        JsonNode second = post("/api/matches/" + id + "/kickoff");

        assertEquals("COMPLETED", second.get("status").asText());
        assertEquals(first.get("homeScore"), second.get("homeScore"));
        assertEquals(first.get("awayScore"), second.get("awayScore"));
        assertEquals(first.get("kickedOffAt"), second.get("kickedOffAt"));
        assertEquals(events, matchEventRepository.findByMatchIdOrderByIdAsc(id).size(), "second kickoff stored more events");
    }

    // --- Watching -----------------------------------------------------------------

    @Test
    void watchingTwice_givesTheSameMatch_andWritesNothing() throws Exception {
        long id = unplayed.pop();
        post("/api/matches/" + id + "/kickoff");
        Match before = matchRepository.findById(id).orElseThrow();
        List<MatchEvent> stored = matchEventRepository.findByMatchIdOrderByIdAsc(id);

        List<Sse> first = watch(id, null, Integer.MAX_VALUE);
        List<Sse> second = watch(id, null, Integer.MAX_VALUE);

        assertEquals(descriptions(first), descriptions(second));
        assertEquals(stored.stream().map(MatchEvent::getDescription).toList(), descriptions(first));

        Sse end = first.get(first.size() - 1);
        assertEquals("match-end", end.name());
        assertEquals(before.getHomeScore(), end.data().get("homeScore").asInt());
        assertEquals(before.getAwayScore(), end.data().get("awayScore").asInt());

        Match after = matchRepository.findById(id).orElseThrow();
        assertEquals(before.getHomeScore(), after.getHomeScore());
        assertEquals(before.getAwayScore(), after.getAwayScore());
        assertEquals(stored.size(), matchEventRepository.findByMatchIdOrderByIdAsc(id).size(), "GET /live wrote events");
    }

    @Test
    void reconnectWithLastEventId_resumesWithoutDuplicates() throws Exception {
        long id = unplayed.pop();
        post("/api/matches/" + id + "/kickoff");
        int total = matchEventRepository.findByMatchIdOrderByIdAsc(id).size();

        List<Sse> beforeDrop = watch(id, null, 3); // connection drops after three events
        String lastId = beforeDrop.get(beforeDrop.size() - 1).id();
        List<Sse> afterReconnect = watch(id, lastId, Integer.MAX_VALUE);

        List<String> ids = Stream.concat(beforeDrop.stream(), afterReconnect.stream())
                .filter(e -> e.name().equals("match-event"))
                .map(Sse::id).toList();
        List<String> expected = IntStream.range(0, total).mapToObj(String::valueOf).toList();
        assertEquals(expected, ids, "every event exactly once, in order");
        assertEquals("match-end", afterReconnect.get(afterReconnect.size() - 1).name());
    }

    @Test
    void eventsArriveOverTheMatchDuration() throws Exception {
        long id = unplayed.pop();
        post("/api/matches/" + id + "/kickoff");

        long start = System.nanoTime();
        List<Sse> events = watch(id, null, Integer.MAX_VALUE);
        Duration took = Duration.ofNanos(System.nanoTime() - start);

        assertEquals("KICK_OFF", events.get(0).data().get("eventType").asText());
        // 2 s match: full-time can't arrive early; generous upper bound for slow machines
        assertTrue(took.toMillis() >= 1_500, "stream finished too early: " + took);
        assertTrue(took.toMillis() < 10_000, "stream took too long: " + took);
    }

    @Test
    void streamsAreCapped_extraConnectionsGet503() throws Exception {
        long id = unplayed.pop();
        post("/api/matches/" + id + "/kickoff");

        // Two open streams fill the cap (max-concurrent=2)
        HttpResponse<Stream<String>> a = http.send(sse(id, null), HttpResponse.BodyHandlers.ofLines());
        HttpResponse<Stream<String>> b = http.send(sse(id, null), HttpResponse.BodyHandlers.ofLines());
        try {
            assertEquals(200, a.statusCode());
            assertEquals(200, b.statusCode());
            assertEquals(503, http.send(sse(id, null), HttpResponse.BodyHandlers.discarding()).statusCode());
        } finally {
            a.body().close();
            b.body().close();
        }
    }

    // --- Probes -------------------------------------------------------------------

    @Test
    void livenessAndReadinessProbesAreUp() throws Exception {
        for (String probe : List.of("liveness", "readiness")) {
            HttpResponse<String> r = get("/actuator/health/" + probe);
            assertEquals(200, r.statusCode(), probe);
            assertEquals("UP", json.readTree(r.body()).get("status").asText(), probe);
        }
    }

    @Test
    void onlyHealthIsExposed() throws Exception {
        for (String endpoint : List.of("env", "beans", "configprops", "metrics")) {
            assertEquals(404, get("/actuator/" + endpoint).statusCode(), endpoint);
        }
    }

    // --- Helpers ------------------------------------------------------------------

    private HttpRequest sse(long matchId, String lastEventId) {
        HttpRequest.Builder b = HttpRequest.newBuilder(uri("/api/matches/" + matchId + "/live"))
                .header("Accept", "text/event-stream")
                .timeout(Duration.ofSeconds(30));
        if (lastEventId != null) b.header("Last-Event-ID", lastEventId);
        return b.build();
    }

    /** Read SSE events until match-end or {@code limit} match events, then drop the connection. */
    private List<Sse> watch(long matchId, String lastEventId, int limit) throws Exception {
        HttpResponse<Stream<String>> response = http.send(sse(matchId, lastEventId), HttpResponse.BodyHandlers.ofLines());
        assertEquals(200, response.statusCode());

        List<Sse> events = new ArrayList<>();
        String id = null, name = null;
        StringBuilder data = new StringBuilder();
        try (Stream<String> lines = response.body()) {
            Iterator<String> it = lines.iterator();
            while (it.hasNext()) {
                String line = it.next();
                if (line.startsWith("id:")) id = line.substring(3).trim();
                else if (line.startsWith("event:")) name = line.substring(6).trim();
                else if (line.startsWith("data:")) data.append(line.substring(5));
                else if (line.isEmpty() && name != null) {
                    events.add(new Sse(id, name, json.readTree(data.toString())));
                    if (name.equals("match-end")) break;
                    if (events.size() >= limit) break;
                    id = null; name = null; data.setLength(0);
                }
            }
        }
        return events;
    }

    private static List<String> descriptions(List<Sse> events) {
        return events.stream().filter(e -> e.name().equals("match-event"))
                .map(e -> e.data().get("description").asText()).toList();
    }

    private JsonNode post(String path) throws IOException, InterruptedException {
        HttpResponse<String> r = http.send(HttpRequest.newBuilder(uri(path)).POST(HttpRequest.BodyPublishers.noBody()).build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, r.statusCode(), r.body());
        return json.readTree(r.body());
    }

    private HttpResponse<String> get(String path) throws IOException, InterruptedException {
        return http.send(HttpRequest.newBuilder(uri(path)).build(), HttpResponse.BodyHandlers.ofString());
    }

    private URI uri(String path) {
        return URI.create("http://localhost:" + port + path);
    }
}
