package com.eucup.controller;

import com.eucup.model.Match;
import com.eucup.model.MatchEvent;
import com.eucup.model.enums.MatchStatus;
import com.eucup.model.enums.TournamentRound;
import com.eucup.service.MatchService;
import com.eucup.stream.MatchStreamService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/matches")
@RequiredArgsConstructor
public class MatchController {

    private final MatchService matchService;
    private final MatchStreamService matchStreamService;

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

    /** Play the match (once). Idempotent: a played match returns its stored result. */
    @PostMapping("/{id}/kickoff")
    public Match kickoff(@PathVariable Long id) {
        return matchService.kickoff(id);
    }

    /**
     * Watch a played match: its stored events over SSE, timed from kick-off. Never simulates
     * or writes anything, so reconnects (and other pods) resume the same match.
     */
    @GetMapping(value = "/{id}/live", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter streamMatch(@PathVariable Long id,
                                  @RequestHeader(value = "Last-Event-ID", required = false) Long lastEventId) {
        Match match = matchService.getMatch(id);
        if (match.getStatus() != MatchStatus.COMPLETED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Match " + id + " hasn't kicked off: POST /api/matches/" + id + "/kickoff first");
        }
        return matchStreamService.stream(match, matchService.getMatchEvents(id), lastEventId != null ? lastEventId : -1);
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
