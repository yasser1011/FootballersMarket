package com.yasser.footballersmarket.player;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.yasser.footballersmarket.player.dto.PlayerDetailsResDto;
import com.yasser.footballersmarket.playerstats.PlayerLeagueStats;
import com.yasser.footballersmarket.scores365.ScoresService;
import com.yasser.footballersmarket.testcotainer.BaseIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.TestPropertySource;

import java.time.LocalDate;

import static org.assertj.core.api.AssertionsForClassTypes.assertThat;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;

//@SpringBootTest
//@TestPropertySource(
//        locations = "classpath:application-integrationtest.properties")
//@ExtendWith(MockitoExtension.class)
class PlayerServiceTest extends BaseIntegrationTest {

    @Autowired
    private PlayerService playerService;

    @MockBean
    private ScoresService scoresService;

    @BeforeEach
    void setUp() {
        playerService.deleteAll();
    }


    @Test
    void shouldReturnPlayerFromDbByPlayerId() {
        LocalDate dob = LocalDate.of(1998, 1, 8);
        Player player1 = new Player(1L, 10, "player1", dob, "club1", "club1", null);
        player1.setLeagueStats(new PlayerLeagueStats(0,0,1.0));

        playerService.savePlayer(player1);

        PlayerDetailsResDto player1Res = playerService.getPlayerDetailsByInternalId(player1.getId());

        assertThat(player1Res).isNotNull();
        assertThat(player1Res.getId()).isEqualTo(player1.getId());
        assertThat(player1Res.getExternalServicePlayerId()).isEqualTo(player1.getSofascoreId());
        assertThat(player1Res.getName()).isEqualTo(player1.getName());
    }

    // the season seed leaves a player with no rating until his league is seeded; postgres sorts NULLs
    // first in a descending sort, which put all those players at the top of the market table
    @Test
    void shouldListUnratedPlayersLastInTheMarketTable() {
        LocalDate dob = LocalDate.of(1998, 1, 8);
        Player unrated = new Player(1L, 10, "unrated", dob, "club1", "club1", "fixture");
        unrated.setLeagueStats(new PlayerLeagueStats(0, 0, (Double) null));
        Player best = new Player(2L, 11, "best", dob, "club1", "club1", "fixture");
        best.setLeagueStats(new PlayerLeagueStats(1, 0, 7.2));
        Player second = new Player(3L, 12, "second", dob, "club1", "club1", "fixture");
        second.setLeagueStats(new PlayerLeagueStats(0, 1, 6.4));
        for (Player player : java.util.List.of(unrated, best, second)) player.setTeamId(42L);
        playerService.savePlayersList(java.util.List.of(unrated, best, second));

        java.util.List<Long> order = playerService.getHomePagePlayerData(0, false, null).getContent().stream()
                .map(PlayerDetailsResDto::getId)
                .toList();

        org.assertj.core.api.Assertions.assertThat(order).containsExactly(2L, 3L, 1L);
    }

    // the market table lists the players our fixtures maintain at a club of ours, and nobody else
    @Test
    void shouldListOnlyFixturePlayersWithATeamInTheMarketTable() {
        LocalDate dob = LocalDate.of(1998, 1, 8);
        Player listed = new Player(1L, 10, "listed", dob, "club1", "club1", "fixture");
        listed.setTeamId(42L);
        Player noTeamYet = new Player(2L, 11, "no team yet", dob, "club1", "club1", "fixture");
        Player flagged = new Player(3L, 12, "flagged", dob, "club1", "club1", "fixture");
        flagged.setTeamId(42L);
        flagged.setMissedMatches(Player.MISSED_MATCHES_TO_FLAG);
        Player external = new Player(4L, 13, "external", dob, "club1", "club1", "sofascore");
        external.setTeamId(42L);
        Player unmaintained = new Player(5L, 14, "unmaintained", dob, "club1", "club1", null);
        java.util.List<Player> players = java.util.List.of(listed, noTeamYet, flagged, external, unmaintained);
        for (Player player : players) player.setLeagueStats(new PlayerLeagueStats(1, 0, 7.0));
        playerService.savePlayersList(players);

        java.util.List<Long> ids = playerService.getHomePagePlayerData(0, false, null).getContent().stream()
                .map(PlayerDetailsResDto::getId)
                .toList();

        org.assertj.core.api.Assertions.assertThat(ids).containsExactly(1L);
    }

    @Test
    void updatePlayerLeagueStatsInsertsRowWhenPlayerHasNone() {
        // mimics a world-cup-seeded player: exists in db but has NO league_stats row.
        // regression: PlayerLeagueStats derives its @Id from the @MapsId player relationship, so an
        // insert with only playerId set (player null) used to fail. the search/details + my squad
        // refresh paths hit this -> 500.
        LocalDate dob = LocalDate.of(1998, 1, 8);
        Player player = new Player(1L, 10, "wc player", dob, "club1", "club1", "sofascore");
        playerService.savePlayer(player); // intentionally no leagueStats

        playerService.updatePlayerLeagueStatsDetails(player.getId(),
                new PlayerLeagueStats(3, 1, 10, 7.4)); // goals, assists, games, rating

        PlayerDetailsResDto res = playerService.getPlayerDetailsByInternalId(player.getId());
        assertThat(res.getLeagueStats()).isNotNull();
        assertThat(res.getLeagueStats().getRating()).isEqualTo(7.4);
        assertThat(res.getLeagueStats().getGoals()).isEqualTo(3);
    }

    @Test
    void shouldReturnPlayerFromDbByExternalServicePlayerId() {
        LocalDate dob = LocalDate.of(1998, 1, 8);
        Player player1 = new Player(1L, 10, "player1", dob, "club1", "club1", null);
        player1.setLeagueStats(new PlayerLeagueStats(0,0,1.0));

        playerService.savePlayer(player1);

        PlayerDetailsResDto player1Res = playerService.getPlayerDetailsByExternalId(player1.getSofascoreId());

        assertThat(player1Res).isNotNull();
        assertThat(player1Res.getId()).isEqualTo(player1.getId());
        assertThat(player1Res.getExternalServicePlayerId()).isEqualTo(player1.getSofascoreId());
        assertThat(player1Res.getName()).isEqualTo(player1.getName());
    }

//    @Test
//    void shouldReturnPlayerFromExternalServiceByDbExternalServicePlayerId() {
//        LocalDate dob = LocalDate.of(1998, 1, 8);
//        Player player1 = new Player(1L, 10, "player1", dob, "club1", "DifferentClub2", "sofascore");
//        player1.setLeagueStats(new PlayerLeagueStats(0,0,1.0));
//
//        playerService.savePlayer(player1);
//
//        Player player1Mocked = new Player(1L, 10, "player1", dob, "club1", "club1", "sofascore");
//        player1Mocked.setLeagueStats(new PlayerLeagueStats(1,1,7.0));
//        PlayerDetailsResDto mockedPlayerDetails = playerService.convertPlayerEntityToPlayerDto(player1Mocked);
//        Mockito
//                .when(scoresService.getPlayerEntityFromExternalService(any()))
//                .thenReturn(mockedPlayerDetails);
//
//        PlayerDetailsResDto player1Res = playerService.getPlayerDetailsById(0L, player1.getSofascoreId());
//
//        assertThat(player1Res).isNotNull();
//        assertThat(player1Res.getId()).isEqualTo(player1.getId());
//        assertThat(player1Res.getExternalServicePlayerId()).isEqualTo(player1.getSofascoreId());
//        assertThat(player1Res.getName()).isEqualTo(player1.getName());
//
//        assertThat(player1Res.getLeagueStats().getGoals()).isEqualTo(player1Mocked.getLeagueStats().getGoals());
//        assertThat(player1Res.getLeagueStats().getAssists()).isEqualTo(player1Mocked.getLeagueStats().getAssists());
//        assertThat(player1Res.getLeagueStats().getRating()).isEqualTo(player1Mocked.getLeagueStats().getRating());
//
//        PlayerDetailsResDto updatedPlayerDb = playerService.getPlayerByIdAndSofascoreId(player1.getId(), player1.getSofascoreId());
//        assertThat(updatedPlayerDb.getLeagueStats().getGoals()).isEqualTo(player1Mocked.getLeagueStats().getGoals());
//        assertThat(updatedPlayerDb.getLeagueStats().getAssists()).isEqualTo(player1Mocked.getLeagueStats().getAssists());
//        assertThat(updatedPlayerDb.getLeagueStats().getRating()).isEqualTo(player1Mocked.getLeagueStats().getRating());
//    }

//    @Test
//    void shouldReturnPlayerFromExternalServiceByDbPlayerId() {
//        LocalDate dob = LocalDate.of(1998, 1, 8);
//        Player player1 = new Player(1L, 10, "player1", dob, "club1", "DifferentClub2", "sofascore");
//        player1.setLeagueStats(new PlayerLeagueStats(0,0,1.0));
//
//        playerService.savePlayer(player1);
//
//        Player player1Mocked = new Player(1L, 10, "player1", dob, "club1", "club1", "sofascore");
//        player1Mocked.setLeagueStats(new PlayerLeagueStats(1,1,7.0));
//        PlayerDetailsResDto mockedPlayerDetails = playerService.convertPlayerEntityToPlayerDto(player1Mocked);
//        Mockito
//                .when(scoresService.getPlayerEntityFromExternalService(any()))
//                .thenReturn(mockedPlayerDetails);
//
//        PlayerDetailsResDto player1Res = playerService.getPlayerDetailsById(player1.getId(), 0);
//
//        assertThat(player1Res).isNotNull();
//        assertThat(player1Res.getId()).isEqualTo(player1.getId());
//        assertThat(player1Res.getExternalServicePlayerId()).isEqualTo(player1.getSofascoreId());
//        assertThat(player1Res.getName()).isEqualTo(player1.getName());
//
//        assertThat(player1Res.getLeagueStats().getGoals()).isEqualTo(player1Mocked.getLeagueStats().getGoals());
//        assertThat(player1Res.getLeagueStats().getAssists()).isEqualTo(player1Mocked.getLeagueStats().getAssists());
//        assertThat(player1Res.getLeagueStats().getRating()).isEqualTo(player1Mocked.getLeagueStats().getRating());
//
//        PlayerDetailsResDto updatedPlayerDb = playerService.getPlayerByIdAndSofascoreId(player1.getId(), player1.getSofascoreId());
//        assertThat(updatedPlayerDb.getLeagueStats().getGoals()).isEqualTo(player1Mocked.getLeagueStats().getGoals());
//        assertThat(updatedPlayerDb.getLeagueStats().getAssists()).isEqualTo(player1Mocked.getLeagueStats().getAssists());
//        assertThat(updatedPlayerDb.getLeagueStats().getRating()).isEqualTo(player1Mocked.getLeagueStats().getRating());
//    }

//    @Test
//    void shouldReturnPlayerFromExternalService() {
//        LocalDate dob = LocalDate.of(1998, 1, 8);
//        Player player1 = new Player(1L, 10, "player1", dob, "club1", "DifferentClub2", "sofascore");
//        player1.setLeagueStats(new PlayerLeagueStats(0,0,1.0));
//
//        playerService.savePlayer(player1);
//
//        Player player1Mocked = new Player(1L, 10, "player1", dob, "club1", "club1", "sofascore");
//        player1Mocked.setLeagueStats(new PlayerLeagueStats(1,1,7.0));
//        PlayerDetailsResDto mockedPlayerDetails = playerService.convertPlayerEntityToPlayerDto(player1Mocked);
//        Mockito
//                .when(scoresService.getPlayerEntityFromExternalService(any()))
//                .thenReturn(mockedPlayerDetails);
//
//        PlayerDetailsResDto player1Res = playerService.getPlayerDetailsById(player1.getId(), player1.getSofascoreId());
//
//        assertThat(player1Res).isNotNull();
//        assertThat(player1Res.getId()).isEqualTo(player1.getId());
//        assertThat(player1Res.getExternalServicePlayerId()).isEqualTo(player1.getSofascoreId());
//        assertThat(player1Res.getName()).isEqualTo(player1.getName());
//
//        assertThat(player1Res.getLeagueStats().getGoals()).isEqualTo(player1Mocked.getLeagueStats().getGoals());
//        assertThat(player1Res.getLeagueStats().getAssists()).isEqualTo(player1Mocked.getLeagueStats().getAssists());
//        assertThat(player1Res.getLeagueStats().getRating()).isEqualTo(player1Mocked.getLeagueStats().getRating());
//
//        PlayerDetailsResDto updatedPlayerDb = playerService.getPlayerByIdAndSofascoreId(player1.getId(), player1.getSofascoreId());
//        assertThat(updatedPlayerDb.getLeagueStats().getGoals()).isEqualTo(player1Mocked.getLeagueStats().getGoals());
//        assertThat(updatedPlayerDb.getLeagueStats().getAssists()).isEqualTo(player1Mocked.getLeagueStats().getAssists());
//        assertThat(updatedPlayerDb.getLeagueStats().getRating()).isEqualTo(player1Mocked.getLeagueStats().getRating());
//    }
}