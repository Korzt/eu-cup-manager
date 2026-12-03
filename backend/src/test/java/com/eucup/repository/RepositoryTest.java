package com.eucup.repository;

import com.eucup.model.Club;
import com.eucup.model.Player;
import com.eucup.model.Tournament;
import com.eucup.model.enums.PlayerStatus;
import com.eucup.model.enums.Position;
import com.eucup.model.enums.TournamentRound;
import com.eucup.model.enums.TournamentStatus;
import com.eucup.support.PostgresIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Repository queries against PostgreSQL, on the schema Flyway builds (Hibernate validates it).
 * Each test runs in a transaction that is rolled back.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class RepositoryTest extends PostgresIntegrationTest {

    @Autowired
    private TournamentRepository tournamentRepository;

    @Autowired
    private ClubRepository clubRepository;

    @Autowired
    private PlayerRepository playerRepository;

    private Tournament tournament;
    private Club userClub;
    private Club aiClub;

    @BeforeEach
    void setUp() {
        tournament = tournamentRepository.save(Tournament.builder()
                .name("Test Cup")
                .seed(1L)
                .currentRound(TournamentRound.R32)
                .status(TournamentStatus.IN_PROGRESS)
                .transferWindowOpen(true)
                .build());

        userClub = clubRepository.save(Club.builder()
                .name("User FC")
                .shortName("UFC")
                .badge("⚽")
                .budget(BigDecimal.valueOf(50_000_000))
                .formation("4-3-3")
                .reputation(4)
                .userManaged(true)
                .tournamentId(tournament.getId())
                .build());

        aiClub = clubRepository.save(Club.builder()
                .name("AI United")
                .shortName("AIU")
                .badge("🤖")
                .budget(BigDecimal.valueOf(30_000_000))
                .formation("4-4-2")
                .reputation(3)
                .userManaged(false)
                .tournamentId(tournament.getId())
                .build());
    }

    @Test
    void findByTournamentIdAndUserManagedTrue_returnsUserClub() {
        var result = clubRepository.findByTournamentIdAndUserManagedTrue(tournament.getId());
        assertTrue(result.isPresent());
        assertEquals("User FC", result.get().getName());
        assertTrue(result.get().isUserManaged());
    }

    @Test
    void findByTournamentIdAndUserManagedTrue_noUserClub_returnsEmpty() {
        // Create a tournament with no user club
        Tournament t2 = tournamentRepository.save(Tournament.builder()
                .name("No User Cup")
                .seed(2L)
                .currentRound(TournamentRound.R32)
                .status(TournamentStatus.IN_PROGRESS)
                .transferWindowOpen(false)
                .build());

        var result = clubRepository.findByTournamentIdAndUserManagedTrue(t2.getId());
        assertTrue(result.isEmpty());
    }

    @Test
    void findByClubIdAndStartingTrue_returnsStartingPlayers() {
        Player starter = playerRepository.save(createPlayer("Starter", userClub.getId(), true));
        Player bench = playerRepository.save(createPlayer("Bench", userClub.getId(), false));

        List<Player> starting = playerRepository.findByClubIdAndStartingTrue(userClub.getId());
        assertEquals(1, starting.size());
        assertEquals("Starter", starting.get(0).getLastName());
    }

    @Test
    void findByClubId_returnsAllClubPlayers() {
        playerRepository.save(createPlayer("Player1", userClub.getId(), false));
        playerRepository.save(createPlayer("Player2", userClub.getId(), false));
        playerRepository.save(createPlayer("Other", aiClub.getId(), false));

        List<Player> squad = playerRepository.findByClubId(userClub.getId());
        assertEquals(2, squad.size());
    }

    @Test
    void findTransferListed_excludesOwnClub() {
        Player listed = createPlayer("Listed", aiClub.getId(), false);
        listed.setStatus(PlayerStatus.TRANSFER_LISTED);
        playerRepository.save(listed);

        Player ownListed = createPlayer("OwnListed", userClub.getId(), false);
        ownListed.setStatus(PlayerStatus.TRANSFER_LISTED);
        playerRepository.save(ownListed);

        List<Player> market = ownPlayers(playerRepository.findTransferListed(PlayerStatus.TRANSFER_LISTED, userClub.getId()));
        assertEquals(1, market.size());
        assertEquals("Listed", market.get(0).getLastName());
    }

    @Test
    void searchPlayers_filtersByPosition() {
        playerRepository.save(createPlayerWithPosition("Striker", userClub.getId(), Position.ST));
        playerRepository.save(createPlayerWithPosition("Defender", userClub.getId(), Position.CB));

        List<Player> strikers = ownPlayers(playerRepository.searchPlayers(Position.ST, null, null, null, null));
        assertEquals(1, strikers.size());
        assertEquals("Striker", strikers.get(0).getLastName());
    }

    @Test
    void searchPlayers_filtersByMinRating() {
        Player high = createPlayer("High", userClub.getId(), false);
        high.setOverallRating(85);
        playerRepository.save(high);

        Player low = createPlayer("Low", userClub.getId(), false);
        low.setOverallRating(60);
        playerRepository.save(low);

        List<Player> result = ownPlayers(playerRepository.searchPlayers(null, 80, null, null, null));
        assertEquals(1, result.size());
        assertEquals("High", result.get(0).getLastName());
    }

    /**
     * Search queries span every club in the database, and the shared Postgres container also
     * holds data committed by other integration tests: keep this test's clubs only.
     */
    private List<Player> ownPlayers(List<Player> players) {
        return players.stream()
                .filter(p -> p.getClubId().equals(userClub.getId()) || p.getClubId().equals(aiClub.getId()))
                .toList();
    }

    private Player createPlayer(String lastName, Long clubId, boolean starting) {
        return Player.builder()
                .firstName("Test")
                .lastName(lastName)
                .age(25)
                .nationality("Testland")
                .position(Position.CM)
                .overallRating(75)
                .pace(70)
                .shooting(70)
                .passing(75)
                .dribbling(72)
                .defending(68)
                .physical(73)
                .marketValue(BigDecimal.valueOf(5_000_000))
                .weeklySalary(BigDecimal.valueOf(50_000))
                .status(PlayerStatus.AVAILABLE)
                .clubId(clubId)
                .starting(starting)
                .build();
    }

    private Player createPlayerWithPosition(String lastName, Long clubId, Position pos) {
        Player p = createPlayer(lastName, clubId, false);
        p.setPosition(pos);
        return playerRepository.save(p);
    }
}
