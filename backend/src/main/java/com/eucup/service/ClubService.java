package com.eucup.service;

import com.eucup.model.Club;
import com.eucup.model.Player;
import com.eucup.repository.ClubRepository;
import com.eucup.repository.PlayerRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.NoSuchElementException;

@Service
@RequiredArgsConstructor
public class ClubService {

    private final ClubRepository clubRepository;
    private final PlayerRepository playerRepository;

    public Club getClub(Long id) {
        return clubRepository.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Club not found: " + id));
    }

    public List<Club> getAllClubs(Long tournamentId) {
        return clubRepository.findByTournamentId(tournamentId);
    }

    public Club getUserClub(Long tournamentId) {
        return clubRepository.findByTournamentIdAndUserManagedTrue(tournamentId)
                .orElseThrow(() -> new NoSuchElementException("No user-managed club found"));
    }

    public Club updateFormation(Long clubId, String formation) {
        Club club = getClub(clubId);
        // Validate formation
        com.eucup.model.enums.Formation.fromString(formation); // throws if invalid
        club.setFormation(formation);
        return clubRepository.save(club);
    }

    public List<Player> getSquad(Long clubId) {
        return playerRepository.findByClubId(clubId);
    }

    public double getAverageRating(Long clubId) {
        List<Player> players = playerRepository.findByClubId(clubId);
        return players.stream()
                .mapToInt(Player::getOverallRating)
                .average()
                .orElse(0.0);
    }
}
