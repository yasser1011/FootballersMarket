package com.yasser.footballersmarket.matchpredictions;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.yasser.footballersmarket.fixture.Fixture;
import com.yasser.footballersmarket.fixture.FixtureRepository;
import com.yasser.footballersmarket.fixture.Team;
import com.yasser.footballersmarket.fixture.TeamRepository;
import com.yasser.footballersmarket.matchpredictions.dto.ClubFixtureResponse;
import com.yasser.footballersmarket.matchpredictions.dto.MatchPredictionResponse;
import com.yasser.footballersmarket.matchpredictions.dto.PredictionHistoryItem;
import com.yasser.footballersmarket.matchpredictions.dto.PredictionReqDto;
import com.yasser.footballersmarket.playerusercurrentbought.PlayerUserCurrentBoughtService;
import com.yasser.footballersmarket.testcotainer.BaseIntegrationTest;
import com.yasser.footballersmarket.transaction.TransactionService;
import com.yasser.footballersmarket.user.User;
import com.yasser.footballersmarket.user.UserService;
import com.yasser.footballersmarket.worldcup.WorldCupPredictionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// the club prediction endpoints end to end: the public fixture card, making a pick, reading your own
// picks, and a user's settled history
@AutoConfigureMockMvc
class PredictionControllerTest extends BaseIntegrationTest {
    private static final Long ARSENAL = 42L;
    private static final Long MAN_CITY = 50L;
    private static final Long BRENTFORD = 55L;

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private FixtureRepository fixtureRepository;
    @Autowired
    private TeamRepository teamRepository;
    @Autowired
    private PredictionRepository predictionRepository;
    @Autowired
    private UserService userService;
    @Autowired
    private PlayerUserCurrentBoughtService playerUserCurrentBoughtService;
    @Autowired
    private TransactionService transactionService;
    @Autowired
    private WorldCupPredictionRepository worldCupPredictionRepository;

    private final ObjectMapper objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());
    private User user;

    @BeforeEach
    void setUp() {
        predictionRepository.deleteAll();
        playerUserCurrentBoughtService.deleteAll();
        transactionService.deleteAll();
        worldCupPredictionRepository.deleteAll();
        userService.deleteAll();
        fixtureRepository.deleteAll();
        teamRepository.deleteAll();

        teamRepository.saveAll(List.of(new Team(ARSENAL, "Arsenal", "arsenal.png"),
                new Team(MAN_CITY, "Manchester City", "city.png"), new Team(BRENTFORD, "Brentford", "bre.png")));
        user = new User("user1", "pass1", 1000);
        userService.saveUsersList(List.of(user));
    }

    // ---- the fixture card ----

    @Test
    void shouldListOnlyTheImportantFixturesAroundNowWithTheirTeams() throws Exception {
        Fixture bigGame = fixture(1L, Instant.now().plus(5, ChronoUnit.HOURS), ARSENAL, MAN_CITY, true);
        fixture(2L, Instant.now().plus(6, ChronoUnit.HOURS), ARSENAL, BRENTFORD, false);   // stored for player stats only
        fixture(3L, Instant.now().plus(10, ChronoUnit.DAYS), MAN_CITY, ARSENAL, true);     // too far ahead

        MvcResult result = mockMvc.perform(get("/api/fixtures/upcoming")).andExpect(status().isOk()).andReturn();

        List<ClubFixtureResponse> fixtures = read(result, new TypeReference<>() {});
        assertThat(fixtures).extracting(ClubFixtureResponse::id).containsExactly(bigGame.getId());
        ClubFixtureResponse shown = fixtures.get(0);
        assertThat(shown.home().name()).isEqualTo("Arsenal");
        assertThat(shown.home().logoUrl()).isEqualTo("arsenal.png");
        assertThat(shown.home().position()).isEqualTo(2);
        assertThat(shown.away().name()).isEqualTo("Manchester City");
        assertThat(shown.leagueId()).isEqualTo(39L);
    }

    // the card's Yesterday page shows all of yesterday: at 21:00 a 19:00 match from the day before is
    // 26 hours old, and a one-day window dropped it
    @Test
    void shouldStillListYesterdaysEarlyMatch() throws Exception {
        Fixture earlyYesterday = fixture(5L, Instant.now().minus(26, ChronoUnit.HOURS), ARSENAL, MAN_CITY, true);

        MvcResult result = mockMvc.perform(get("/api/fixtures/upcoming")).andExpect(status().isOk()).andReturn();

        List<ClubFixtureResponse> fixtures = read(result, new TypeReference<>() {});
        assertThat(fixtures).extracting(ClubFixtureResponse::id).contains(earlyYesterday.getId());
    }

    // ---- making a pick ----

    @Test
    void shouldSaveAPickAndShowItInMine() throws Exception {
        fixture(1L, Instant.now().plus(5, ChronoUnit.HOURS), ARSENAL, MAN_CITY, true);

        mockMvc.perform(post("/api/predictions").with(user(user))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new PredictionReqDto(1L, 2, 1, ARSENAL))))
                .andExpect(status().isOk());

        MvcResult result = mockMvc.perform(get("/api/predictions/mine").with(user(user)))
                .andExpect(status().isOk()).andReturn();
        List<MatchPredictionResponse> mine = read(result, new TypeReference<>() {});
        assertThat(mine).hasSize(1);
        assertThat(mine.get(0).winnerTeamId()).isEqualTo(ARSENAL);
        assertThat(mine.get(0).homeScore()).isEqualTo(2);
        assertThat(mine.get(0).settled()).isFalse();
    }

    @Test
    void shouldRejectAPickAfterKickoff() throws Exception {
        fixture(1L, Instant.now().minus(10, ChronoUnit.MINUTES), ARSENAL, MAN_CITY, true);

        mockMvc.perform(post("/api/predictions").with(user(user))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new PredictionReqDto(1L, null, null, ARSENAL))))
                .andExpect(status().isConflict());
    }

    @Test
    void shouldRejectAPickOnAFixtureThatTakesNone() throws Exception {
        fixture(2L, Instant.now().plus(5, ChronoUnit.HOURS), ARSENAL, BRENTFORD, false);

        mockMvc.perform(post("/api/predictions").with(user(user))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new PredictionReqDto(2L, null, null, ARSENAL))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void shouldNeedALoginToPick() throws Exception {
        fixture(1L, Instant.now().plus(5, ChronoUnit.HOURS), ARSENAL, MAN_CITY, true);

        mockMvc.perform(post("/api/predictions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new PredictionReqDto(1L, null, null, ARSENAL))))
                .andExpect(result -> assertThat(result.getResponse().getStatus()).isIn(401, 403));
    }

    // ---- history ----

    // public, settled picks only, with the real result next to the pick
    @Test
    void shouldShowAUsersSettledPicksWithTheResult() throws Exception {
        Fixture finished = fixture(1L, Instant.now().minus(1, ChronoUnit.DAYS), ARSENAL, MAN_CITY, true);
        finished.setStatus("FT");
        finished.setHomeGoals(2);
        finished.setAwayGoals(0);
        finished.setWinnerTeamId(ARSENAL);
        fixtureRepository.save(finished);
        fixture(4L, Instant.now().plus(5, ChronoUnit.HOURS), MAN_CITY, BRENTFORD, true);
        MatchPrediction settled = new MatchPrediction(1L, user.getId(), 2, 0, ARSENAL);
        settled.setAwardedPoints(170);
        settled.setSettled(true);
        predictionRepository.saveAll(List.of(settled, new MatchPrediction(4L, user.getId(), null, null, MAN_CITY)));

        MvcResult result = mockMvc.perform(get("/api/predictions/user/" + user.getId()))
                .andExpect(status().isOk()).andReturn();

        List<PredictionHistoryItem> history = read(result, new TypeReference<>() {});
        assertThat(history).extracting(PredictionHistoryItem::fixtureId).containsExactly(1L);
        PredictionHistoryItem item = history.get(0);
        assertThat(item.homeGoals()).isEqualTo(2);
        assertThat(item.winnerTeamId()).isEqualTo(ARSENAL);
        assertThat(item.predictedWinnerTeamId()).isEqualTo(ARSENAL);
        assertThat(item.awardedPoints()).isEqualTo(170);
        assertThat(item.home().name()).isEqualTo("Arsenal");
    }

    // ---- helpers ----

    private Fixture fixture(Long id, Instant date, Long home, Long away, boolean important) {
        Fixture fixture = new Fixture(id, date, 39L, "Regular Season - 16", "NS", home, away, null, null, null);
        fixture.setHomeTeamPosition(2);
        fixture.setAwayTeamPosition(5);
        fixture.setImportant(important);
        return fixtureRepository.save(fixture);
    }

    private <T> T read(MvcResult result, TypeReference<T> type) throws Exception {
        return objectMapper.readValue(result.getResponse().getContentAsString(), type);
    }
}
