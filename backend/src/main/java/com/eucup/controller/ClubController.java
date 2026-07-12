package com.eucup.controller;

import com.eucup.model.Club;
import com.eucup.model.Player;
import com.eucup.service.ClubService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/clubs")
@RequiredArgsConstructor
public class ClubController {

    private final ClubService clubService;

    @GetMapping
    public List<Club> getAllClubs(@RequestParam Long tournamentId) {
        return clubService.getAllClubs(tournamentId);
    }

    @GetMapping("/{id}")
    public Map<String, Object> getClub(@PathVariable Long id) {
        Club club = clubService.getClub(id);
        double avgRating = clubService.getAverageRating(id);
        int squadSize = clubService.getSquad(id).size();

        return Map.of(
                "club", club,
                "averageRating", Math.round(avgRating * 10.0) / 10.0,
                "squadSize", squadSize
        );
    }

    @GetMapping("/{id}/squad")
    public List<Player> getSquad(@PathVariable Long id) {
        return clubService.getSquad(id);
    }

    @PutMapping("/{id}/formation")
    public Club updateFormation(@PathVariable Long id, @RequestBody Map<String, String> body) {
        String formation = body.get("formation");
        return clubService.updateFormation(id, formation);
    }
}
