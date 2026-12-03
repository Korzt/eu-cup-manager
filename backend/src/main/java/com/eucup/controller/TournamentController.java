package com.eucup.controller;

import com.eucup.model.Match;
import com.eucup.model.Tournament;
import com.eucup.service.TournamentService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/tournaments")
@RequiredArgsConstructor
public class TournamentController {

    private final TournamentService tournamentService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Tournament createTournament(@RequestBody Map<String, Object> body) {
        String name = (String) body.getOrDefault("name", "EU Cup 2026");
        Long userClubIndex = body.containsKey("userClubIndex") ?
                ((Number) body.get("userClubIndex")).longValue() : 0L;
        // Optional: replay a tournament from its recorded seed
        Long seed = body.get("seed") instanceof Number n ? n.longValue() : null;
        return tournamentService.createTournament(name, userClubIndex, seed);
    }

    @GetMapping("/{id}")
    public Tournament getTournament(@PathVariable Long id) {
        return tournamentService.getTournament(id);
    }

    @GetMapping("/{id}/bracket")
    public List<Match> getBracket(@PathVariable Long id) {
        return tournamentService.getBracket(id);
    }

    @PostMapping("/{id}/advance")
    public Tournament advanceRound(@PathVariable Long id) {
        tournamentService.advanceRound(id);
        return tournamentService.getTournament(id);
    }
}
