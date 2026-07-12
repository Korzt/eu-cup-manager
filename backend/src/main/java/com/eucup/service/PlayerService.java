package com.eucup.service;

import com.eucup.model.Player;
import com.eucup.model.enums.PlayerStatus;
import com.eucup.model.enums.Position;
import com.eucup.repository.PlayerRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.NoSuchElementException;

@Service
@RequiredArgsConstructor
public class PlayerService {

    private final PlayerRepository playerRepository;

    public Player getPlayer(Long id) {
        return playerRepository.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Player not found: " + id));
    }

    public List<Player> search(Position position, Integer minRating, BigDecimal maxPrice,
                               PlayerStatus status, Long excludeClubId) {
        return playerRepository.searchPlayers(position, minRating, maxPrice, status, excludeClubId);
    }

    @Transactional
    public List<Player> setStartingXI(Long clubId, List<StartingPlayer> startingXI) {
        // Clear existing starting XI
        List<Player> currentSquad = playerRepository.findByClubId(clubId);
        for (Player p : currentSquad) {
            p.setStarting(false);
            p.setStartingPosition(null);
        }

        // Validate
        if (startingXI.size() != 11) {
            throw new IllegalArgumentException("Starting XI must contain exactly 11 players");
        }

        for (StartingPlayer sp : startingXI) {
            Player player = playerRepository.findById(sp.playerId())
                    .orElseThrow(() -> new NoSuchElementException("Player not found: " + sp.playerId()));

            if (!player.getClubId().equals(clubId)) {
                throw new IllegalArgumentException("Player " + player.getFullName() + " does not belong to this club");
            }
            if (player.getStatus() == PlayerStatus.INJURED) {
                throw new IllegalArgumentException("Player " + player.getFullName() + " is injured");
            }
            if (player.getStatus() == PlayerStatus.SUSPENDED) {
                throw new IllegalArgumentException("Player " + player.getFullName() + " is suspended");
            }

            player.setStarting(true);
            player.setStartingPosition(sp.position());
        }

        playerRepository.saveAll(currentSquad);
        return playerRepository.findByClubIdAndStartingTrue(clubId);
    }

    public List<Player> getStartingXI(Long clubId) {
        return playerRepository.findByClubIdAndStartingTrue(clubId);
    }

    public record StartingPlayer(Long playerId, String position) {}
}
