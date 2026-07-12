package com.eucup.service;

import com.eucup.model.Club;
import com.eucup.model.Player;
import com.eucup.model.Transfer;
import com.eucup.model.Tournament;
import com.eucup.model.enums.PlayerStatus;
import com.eucup.repository.ClubRepository;
import com.eucup.repository.PlayerRepository;
import com.eucup.repository.TransferRepository;
import com.eucup.repository.TournamentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.NoSuchElementException;

@Service
@RequiredArgsConstructor
public class TransferService {

    private final PlayerRepository playerRepository;
    private final ClubRepository clubRepository;
    private final TransferRepository transferRepository;
    private final TournamentRepository tournamentRepository;

    @Transactional
    public Transfer purchase(Long playerId, Long buyerClubId) {
        Player player = playerRepository.findById(playerId)
                .orElseThrow(() -> new NoSuchElementException("Player not found: " + playerId));
        Club buyer = clubRepository.findById(buyerClubId)
                .orElseThrow(() -> new NoSuchElementException("Club not found: " + buyerClubId));
        Club seller = clubRepository.findById(player.getClubId())
                .orElseThrow(() -> new NoSuchElementException("Seller club not found"));
        Tournament tournament = tournamentRepository.findById(buyer.getTournamentId())
                .orElseThrow(() -> new NoSuchElementException("Tournament not found"));

        // Validations
        if (!tournament.isTransferWindowOpen()) {
            throw new IllegalStateException("Transfer window is closed");
        }
        if (player.getStatus() == PlayerStatus.INJURED || player.getStatus() == PlayerStatus.SUSPENDED) {
            throw new IllegalStateException("Player is injured or suspended");
        }
        if (player.getClubId().equals(buyerClubId)) {
            throw new IllegalStateException("Cannot buy your own player");
        }

        BigDecimal fee = player.getMarketValue();
        if (buyer.getBudget().compareTo(fee) < 0) {
            throw new IllegalStateException("Insufficient funds. Need " + fee + " but have " + buyer.getBudget());
        }

        // Execute transfer
        buyer.setBudget(buyer.getBudget().subtract(fee));
        seller.setBudget(seller.getBudget().add(fee));
        player.setClubId(buyerClubId);
        player.setStatus(PlayerStatus.AVAILABLE);
        player.setStarting(false);
        player.setStartingPosition(null);

        clubRepository.save(buyer);
        clubRepository.save(seller);
        playerRepository.save(player);

        // Record transfer
        Transfer transfer = Transfer.builder()
                .playerId(playerId)
                .fromClubId(seller.getId())
                .toClubId(buyerClubId)
                .fee(fee)
                .round(tournament.getCurrentRound())
                .tournamentId(tournament.getId())
                .build();

        return transferRepository.save(transfer);
    }

    public List<Player> getMarket(Long tournamentId, Long excludeClubId) {
        // All players from other clubs are available for purchase (except injured/suspended)
        List<Club> clubs = clubRepository.findByTournamentId(tournamentId);
        List<Player> available = new ArrayList<>();
        for (Club club : clubs) {
            if (club.getId().equals(excludeClubId)) continue;
            List<Player> players = playerRepository.findByClubId(club.getId());
            players.stream()
                    .filter(p -> p.getStatus() == PlayerStatus.AVAILABLE || p.getStatus() == PlayerStatus.TRANSFER_LISTED)
                    .forEach(available::add);
        }
        return available;
    }

    @Transactional
    public Player listForSale(Long playerId, BigDecimal askingPrice) {
        Player player = playerRepository.findById(playerId)
                .orElseThrow(() -> new NoSuchElementException("Player not found: " + playerId));

        player.setStatus(PlayerStatus.TRANSFER_LISTED);
        if (askingPrice != null) {
            player.setMarketValue(askingPrice);
        }
        return playerRepository.save(player);
    }

    @Transactional
    public Player unlist(Long playerId) {
        Player player = playerRepository.findById(playerId)
                .orElseThrow(() -> new NoSuchElementException("Player not found: " + playerId));

        player.setStatus(PlayerStatus.AVAILABLE);
        return playerRepository.save(player);
    }

    public List<Transfer> getHistory(Long tournamentId, Long clubId) {
        return transferRepository.findByClubId(tournamentId, clubId);
    }
}
