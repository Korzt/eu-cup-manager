package com.eucup.repository;

import com.eucup.model.Player;
import com.eucup.model.enums.PlayerStatus;
import com.eucup.model.enums.Position;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;

public interface PlayerRepository extends JpaRepository<Player, Long> {

    List<Player> findByClubId(Long clubId);

    List<Player> findByClubIdAndStartingTrue(Long clubId);

    List<Player> findByClubIdAndStartingFalse(Long clubId);

    List<Player> findByStatus(PlayerStatus status);

    @Query("SELECT p FROM Player p WHERE p.status = :status AND p.clubId <> :excludeClubId")
    List<Player> findTransferListed(@Param("status") PlayerStatus status,
                                    @Param("excludeClubId") Long excludeClubId);

    @Query("SELECT p FROM Player p WHERE " +
           "(:position IS NULL OR p.position = :position) AND " +
           "(:minRating IS NULL OR p.overallRating >= :minRating) AND " +
           "(:maxPrice IS NULL OR p.marketValue <= :maxPrice) AND " +
           "(:status IS NULL OR p.status = :status) AND " +
           "(:excludeClubId IS NULL OR p.clubId <> :excludeClubId)")
    List<Player> searchPlayers(@Param("position") Position position,
                               @Param("minRating") Integer minRating,
                               @Param("maxPrice") BigDecimal maxPrice,
                               @Param("status") PlayerStatus status,
                               @Param("excludeClubId") Long excludeClubId);
}
