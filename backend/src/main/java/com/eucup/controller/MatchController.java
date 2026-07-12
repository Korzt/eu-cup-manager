package com.eucup.controller;

import com.eucup.model.Match;
import com.eucup.model.MatchEvent;
import com.eucup.model.enums.TournamentRound;
import com.eucup.service.MatchService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/matches")
@RequiredArgsConstructor
public class MatchController {

    private final MatchService matchService;

    @GetMapping("/{id}")
    public Match getMatch(@PathVariable Long id) {
        return matchService.getMatch(id);
    }

    @GetMapping("/{id}/events")
    public List<MatchEvent> getMatchEvents(@PathVariable Long id) {
        return matchService.getMatchEvents(id);
    }

    @GetMapping
    public List<Match> getMatchesByRound(@RequestParam Long tournamentId, @RequestParam TournamentRound round) {
        return matchService.getMatchesByRound(tournamentId, round);
    }

    @PostMapping("/{id}/simulate")
    public Match simulateInstant(@PathVariable Long id) {
        return matchService.simulateInstant(id);
    }

    @GetMapping(value = "/{id}/live", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter streamMatch(@PathVariable Long id) {
        return matchService.simulateAndStream(id);
    }

    @PostMapping("/simulate-remaining")
    public Map<String, String> simulateRemaining(@RequestBody Map<String, Object> body) {
        Long tournamentId = ((Number) body.get("tournamentId")).longValue();
        TournamentRound round = TournamentRound.valueOf((String) body.get("round"));
        Long userClubId = ((Number) body.get("userClubId")).longValue();
        matchService.simulateRemainingMatches(tournamentId, round, userClubId);
        return Map.of("status", "completed");
    }
}
