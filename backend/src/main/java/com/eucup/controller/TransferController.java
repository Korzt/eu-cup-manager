package com.eucup.controller;

import com.eucup.model.Player;
import com.eucup.model.Transfer;
import com.eucup.service.TransferService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/transfers")
@RequiredArgsConstructor
public class TransferController {

    private final TransferService transferService;

    @GetMapping("/market")
    public List<Player> getMarket(@RequestParam Long tournamentId, @RequestParam Long excludeClubId) {
        return transferService.getMarket(tournamentId, excludeClubId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Transfer purchase(@RequestBody Map<String, Object> body) {
        Long playerId = ((Number) body.get("playerId")).longValue();
        Long buyerClubId = ((Number) body.get("buyerClubId")).longValue();
        return transferService.purchase(playerId, buyerClubId);
    }

    @GetMapping("/history")
    public List<Transfer> getHistory(@RequestParam Long tournamentId, @RequestParam Long clubId) {
        return transferService.getHistory(tournamentId, clubId);
    }
}
