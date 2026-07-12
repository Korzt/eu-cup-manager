package com.eucup.controller;

import com.eucup.model.Player;
import com.eucup.model.enums.PlayerStatus;
import com.eucup.model.enums.Position;
import com.eucup.service.PlayerService;
import com.eucup.service.PlayerService.StartingPlayer;
import com.eucup.service.TransferService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class PlayerController {

    private final PlayerService playerService;
    private final TransferService transferService;

    @GetMapping("/players/{id}")
    public Player getPlayer(@PathVariable Long id) {
        return playerService.getPlayer(id);
    }

    @GetMapping("/players")
    public List<Player> searchPlayers(
            @RequestParam(required = false) Position position,
            @RequestParam(required = false) Integer minRating,
            @RequestParam(required = false) BigDecimal maxPrice,
            @RequestParam(required = false) PlayerStatus status,
            @RequestParam(required = false) Long excludeClubId) {
        return playerService.search(position, minRating, maxPrice, status, excludeClubId);
    }

    @GetMapping("/clubs/{clubId}/starting-xi")
    public List<Player> getStartingXI(@PathVariable Long clubId) {
        return playerService.getStartingXI(clubId);
    }

    @PutMapping("/clubs/{clubId}/starting-xi")
    public List<Player> setStartingXI(@PathVariable Long clubId, @RequestBody List<Map<String, Object>> body) {
        List<StartingPlayer> startingXI = body.stream()
                .map(m -> new StartingPlayer(
                        ((Number) m.get("playerId")).longValue(),
                        (String) m.get("position")))
                .toList();
        return playerService.setStartingXI(clubId, startingXI);
    }

    @PutMapping("/players/{id}/list")
    public Player listForSale(@PathVariable Long id, @RequestBody(required = false) Map<String, Object> body) {
        BigDecimal askingPrice = null;
        if (body != null && body.containsKey("askingPrice")) {
            askingPrice = new BigDecimal(body.get("askingPrice").toString());
        }
        return transferService.listForSale(id, askingPrice);
    }

    @DeleteMapping("/players/{id}/list")
    public Player unlist(@PathVariable Long id) {
        return transferService.unlist(id);
    }
}
