package com.yasser.footballersmarket.playerstats;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.yasser.footballersmarket.fixture.Fixture;
import com.yasser.footballersmarket.fixture.FixtureRepository;
import com.yasser.footballersmarket.fixture.dto.FixtureResponseDto;
import com.yasser.footballersmarket.player.Player;
import com.yasser.footballersmarket.player.PlayerRepository;
import com.yasser.footballersmarket.player.PlayerService;
import com.yasser.footballersmarket.playerusercurrentbought.PlayerUserCurrentBoughtService;
import com.yasser.footballersmarket.testcotainer.BaseIntegrationTest;
import com.yasser.footballersmarket.transaction.TransactionService;
import com.yasser.footballersmarket.user.UserService;
import com.yasser.footballersmarket.worldcup.WorldCupPredictionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

// a finished fixture's stats written to postgres. the case the mocked unit tests cannot catch: a
// player with no stats row yet plays (a CL debut -- production had no CL rows at all -- or a
// 365-maintained player's first league game). the row must be inserted, not merged: a merged @MapsId
// row failed with "null identifier" and rolled back every player of the match
class PlayerStatsUpdateIntegrationTest extends BaseIntegrationTest {
    private static final Long PLAYER_ID = 532L;
    private static final Long MAN_UTD = 33L;
    private static final Long OPPONENT = 50L;

    @Autowired
    private PlayerStatsUpdateService playerStatsUpdateService;
    @Autowired
    private FixtureRepository fixtureRepository;
    @Autowired
    private PlayerRepository playerRepository;
    @Autowired
    private PlayerService playerService;
    @Autowired
    private PlayerLeagueStatsRepository leagueStatsRepository;
    @Autowired
    private PlayerChampionsLeagueStatsRepository championsLeagueStatsRepository;
    @Autowired
    private PlayerMatchRatingRepository matchRatingRepository;
    @Autowired
    private PendingPlayerRepository pendingPlayerRepository;
    @Autowired
    private UserService userService;
    @Autowired
    private PlayerUserCurrentBoughtService playerUserCurrentBoughtService;
    @Autowired
    private TransactionService transactionService;
    @Autowired
    private WorldCupPredictionRepository worldCupPredictionRepository;
    @Autowired
    private PlatformTransactionManager transactionManager;

    private final ObjectMapper objectMapper = JsonMapper.builder()
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)
            .build();

    @BeforeEach
    void setUp() {
        playerUserCurrentBoughtService.deleteAll();
        transactionService.deleteAll();
        worldCupPredictionRepository.deleteAll();
        userService.deleteAll();
        pendingPlayerRepository.deleteAll();
        matchRatingRepository.deleteAll();
        championsLeagueStatsRepository.deleteAll();
        leagueStatsRepository.deleteAll();
        playerService.deleteAll();
        fixtureRepository.deleteAll();
    }

    @Test
    void shouldCreateTheLeagueRowOfAPlayerWhoHasNone() throws Exception {
        givenPlayerWithNoStats();
        Fixture fixture = givenFinishedFixture(1570410L, 39L);

        playerStatsUpdateService.onFixtureFinished(fixture, result(1570410L, 90, "7.2", 1));

        Player player = loaded(PLAYER_ID);
        assertThat(player.getLeagueStats()).isNotNull();
        assertThat(player.getLeagueStats().getTotalNumOfGames()).isEqualTo(1);
        assertThat(player.getLeagueStats().getGoals()).isEqualTo(1);
        assertThat(player.getLeagueStats().getRating()).isEqualTo(7.2);
        assertThat(fixtureRepository.findById(1570410L).orElseThrow().isStatsApplied()).isTrue();
    }

    @Test
    void shouldCreateTheChampionsLeagueRowOfAPlayerWhoHasNone() throws Exception {
        givenPlayerWithNoStats();
        Fixture fixture = givenFinishedFixture(1635696L, 2L);

        playerStatsUpdateService.onFixtureFinished(fixture, result(1635696L, 86, "6.9", 0));

        Player player = loaded(PLAYER_ID);
        assertThat(player.getChampionsLeagueStats()).isNotNull();
        assertThat(player.getChampionsLeagueStats().getTotalNumOfGames()).isEqualTo(1);
        assertThat(player.getChampionsLeagueStats().getRating()).isEqualTo(6.9);
        assertThat(player.getLeagueStats()).isNull();
        assertThat(fixtureRepository.findById(1635696L).orElseThrow().isStatsApplied()).isTrue();
    }

    // ---- helpers ----

    private void givenPlayerWithNoStats() {
        playerService.savePlayersList(List.of(new Player(PLAYER_ID, 45464, "Matthijs de Ligt",
                LocalDate.of(1999, 8, 12), "Manchester United", "Manchester United", "fixture")));
    }

    private Fixture givenFinishedFixture(Long id, Long leagueId) {
        return fixtureRepository.save(new Fixture(id, Instant.now().minusSeconds(3 * 3600), leagueId,
                "Regular Season - 15", "FT", MAN_UTD, OPPONENT, 2, 0, MAN_UTD));
    }

    private FixtureResponseDto.Response result(Long fixtureId, int minutes, String rating, int goals) throws Exception {
        String json = """
                {"errors": [], "response": [{
                  "fixture": {"id": %d, "status": {"short": "FT"}},
                  "players": [{"team": {"id": %d, "name": "Manchester United"},
                    "players": [{"player": {"id": %d, "name": "M. de Ligt"},
                      "statistics": [{"games": {"minutes": %d, "rating": "%s"},
                                      "goals": {"total": %d, "assists": 0}}]}]}]
                }]}
                """.formatted(fixtureId, MAN_UTD, PLAYER_ID, minutes, rating, goals);
        return objectMapper.readValue(json, FixtureResponseDto.class).response()[0];
    }

    // inside a transaction, so his stats relations load
    private Player loaded(Long id) {
        return new TransactionTemplate(transactionManager).execute(status -> {
            Player player = playerRepository.findById(id).orElseThrow();
            if (player.getLeagueStats() != null) player.getLeagueStats().getRating();
            if (player.getChampionsLeagueStats() != null) player.getChampionsLeagueStats().getRating();
            return player;
        });
    }
}
