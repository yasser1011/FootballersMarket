package com.yasser.footballersmarket.userprofile;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yasser.footballersmarket.fixture.Fixture;
import com.yasser.footballersmarket.fixture.FixtureRepository;
import com.yasser.footballersmarket.fixture.Team;
import com.yasser.footballersmarket.fixture.TeamRepository;
import com.yasser.footballersmarket.matchpredictions.MatchPrediction;
import com.yasser.footballersmarket.matchpredictions.PredictionRepository;
import com.yasser.footballersmarket.player.Player;
import com.yasser.footballersmarket.player.PlayerService;
import com.yasser.footballersmarket.playerstats.PlayerLeagueStats;
import com.yasser.footballersmarket.playerusercurrentbought.PlayerUserCurrentBought;
import com.yasser.footballersmarket.playerusercurrentbought.PlayerUserCurrentBoughtService;
import com.yasser.footballersmarket.testcotainer.BaseIntegrationTest;
import com.yasser.footballersmarket.transaction.TransactionService;
import com.yasser.footballersmarket.user.User;
import com.yasser.footballersmarket.user.UserService;
import com.yasser.footballersmarket.worldcup.WorldCupFixture;
import com.yasser.footballersmarket.worldcup.WorldCupFixtureRepository;
import com.yasser.footballersmarket.worldcup.WorldCupPrediction;
import com.yasser.footballersmarket.worldcup.WorldCupPredictionRepository;
import com.yasser.footballersmarket.worldcup.WorldCupTeam;
import com.yasser.footballersmarket.worldcup.WorldCupTeamRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// a user as anyone sees him from the rankings, end to end against postgres: his settled club and
// world cup picks merged and paged by kickoff, and his squad without what he paid. no login on any
// request: both are public
@AutoConfigureMockMvc
class UserProfileControllerTest extends BaseIntegrationTest {
    // ids of this class alone, so rows other classes leave behind never collide with ours
    private static final long BASE = 8_800_000L;
    private static final Long HOME = BASE + 1, AWAY = BASE + 2;
    private static final Long WC_HOME = BASE + 11, WC_AWAY = BASE + 12;
    private static final Long PLAYER_ID = BASE + 21;

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private FixtureRepository fixtureRepository;
    @Autowired
    private TeamRepository teamRepository;
    @Autowired
    private PredictionRepository predictionRepository;
    @Autowired
    private WorldCupFixtureRepository worldCupFixtureRepository;
    @Autowired
    private WorldCupTeamRepository worldCupTeamRepository;
    @Autowired
    private WorldCupPredictionRepository worldCupPredictionRepository;
    @Autowired
    private UserService userService;
    @Autowired
    private PlayerService playerService;
    @Autowired
    private PlayerUserCurrentBoughtService playerUserCurrentBoughtService;
    @Autowired
    private TransactionService transactionService;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
    private final List<Long> fixtureIds = new ArrayList<>();
    private final List<Long> worldCupFixtureIds = new ArrayList<>();
    private User user;
    private User other;

    @BeforeEach
    void setUp() {
        cleanUp();
        teamRepository.saveAll(List.of(new Team(HOME, "Arsenal", "ars.png"), new Team(AWAY, "Chelsea", "che.png")));
        worldCupTeamRepository.saveAll(List.of(new WorldCupTeam(WC_HOME, "Egypt", 30, "egy.png"),
                new WorldCupTeam(WC_AWAY, "Ghana", 60, "gha.png")));
        user = new User("profile-user", "pass", 1000);
        other = new User("profile-other", "pass", 1000);
        userService.saveUsersList(List.of(user, other));
    }

    // after each test too: users and players of ours must not block another class's deletes
    @AfterEach
    void cleanUp() {
        playerUserCurrentBoughtService.deleteAll();
        transactionService.deleteAll();
        predictionRepository.deleteAll();
        worldCupPredictionRepository.deleteAll();
        userService.deleteAll();
        fixtureRepository.deleteAll(fixtureRepository.findAllById(fixtureIds));
        worldCupFixtureRepository.deleteAll(worldCupFixtureRepository.findAllById(worldCupFixtureIds));
        teamRepository.deleteAll(teamRepository.findAllById(List.of(HOME, AWAY)));
        worldCupTeamRepository.deleteAll(worldCupTeamRepository.findAllById(List.of(WC_HOME, WC_AWAY)));
        playerService.deleteAll();
    }

    // ---- prediction history ----

    @Test
    void shouldMergeClubAndWorldCupPicksNewestKickoffFirstAPageAtATime() throws Exception {
        long clubYesterday = clubPick(user, 1, daysAgo(1), true);
        long worldCupLastSummer = worldCupPick(user, 2, daysAgo(160));
        long clubLastWeek = clubPick(user, 3, daysAgo(7), true);
        clubPick(user, 4, daysAgo(0), false);        // not settled yet: stays private
        clubPick(other, 5, daysAgo(2), true);        // someone else's

        JsonNode first = history(0, 2);
        assertThat(kindsAndFixtures(first)).containsExactly("club:" + clubYesterday, "club:" + clubLastWeek);
        assertThat(first.get("hasNext").asBoolean()).isTrue();

        JsonNode second = history(1, 2);
        assertThat(kindsAndFixtures(second)).containsExactly("worldCup:" + worldCupLastSummer);
        assertThat(second.get("page").asInt()).isEqualTo(1);
        assertThat(second.get("hasNext").asBoolean()).isFalse();
    }

    @Test
    void shouldCarryEachKindInItsOwnShape() throws Exception {
        clubPick(user, 1, daysAgo(1), true);
        worldCupPick(user, 2, daysAgo(160));

        JsonNode items = history(0, 10).get("items");

        JsonNode club = items.get(0);
        assertThat(club.get("worldCup").isNull()).isTrue();
        assertThat(club.get("club").get("home").get("name").asText()).isEqualTo("Arsenal");
        assertThat(club.get("club").get("predictedHomeScore").asInt()).isEqualTo(2);
        assertThat(club.get("club").get("awardedPoints").asInt()).isEqualTo(40);

        JsonNode worldCup = items.get(1);
        assertThat(worldCup.get("club").isNull()).isTrue();
        assertThat(worldCup.get("worldCup").get("home").get("name").asText()).isEqualTo("Egypt");
        assertThat(worldCup.get("worldCup").get("predictedHomeGoals").asInt()).isEqualTo(1);
        assertThat(worldCup.get("worldCup").get("awardedPoints").asInt()).isEqualTo(30);
    }

    @Test
    void shouldGiveAtLeastOnePickForANonsenseSize() throws Exception {
        clubPick(user, 1, daysAgo(1), true);
        clubPick(user, 2, daysAgo(2), true);

        JsonNode page = history(0, 0);

        assertThat(page.get("items")).hasSize(1);
        assertThat(page.get("hasNext").asBoolean()).isTrue();
    }

    @Test
    void shouldGiveAnEmptyPageToAUserWithNoSettledPicks() throws Exception {
        JsonNode page = history(0, 10);

        assertThat(page.get("items")).isEmpty();
        assertThat(page.get("hasNext").asBoolean()).isFalse();
    }

    // ---- squad ----

    @Test
    void shouldShowASquadsPricesAndProfitButNotWhatWasPaid() throws Exception {
        Player player = new Player(PLAYER_ID, 9001, "Squad Player", LocalDate.of(2000, 1, 1), "Arsenal", "Arsenal", "fixture");
        player.setLeagueStats(new PlayerLeagueStats(3, 2, 7.2));
        playerService.savePlayersList(List.of(player));
        playerUserCurrentBoughtService.savePlayerUserCurrBoughtTransaction(new PlayerUserCurrentBought(user.getId(), PLAYER_ID, 100));

        String body = mockMvc.perform(get("/api/users/" + user.getId() + "/squad"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        JsonNode squad = objectMapper.readTree(body);
        assertThat(squad).hasSize(1);
        JsonNode row = squad.get(0);
        assertThat(row.get("name").asText()).isEqualTo("Squad Player");
        assertThat(row.get("externalId").asInt()).isEqualTo(9001);
        int price = row.get("price").asInt();
        assertThat(row.get("profit").asInt()).isEqualTo(price - 100);
        assertThat(body).doesNotContain("buyPrice");
    }

    @Test
    void shouldGiveAnEmptySquadToAUserWhoOwnsNobody() throws Exception {
        String body = mockMvc.perform(get("/api/users/" + other.getId() + "/squad"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        assertThat(objectMapper.readTree(body)).isEmpty();
    }

    // ---- helpers ----

    private JsonNode history(int page, int size) throws Exception {
        String body = mockMvc.perform(get("/api/users/" + user.getId() + "/prediction-history")
                        .param("page", String.valueOf(page)).param("size", String.valueOf(size)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body);
    }

    private static List<String> kindsAndFixtures(JsonNode page) {
        List<String> out = new ArrayList<>();
        for (JsonNode entry : page.get("items")) {
            String kind = entry.get("kind").asText();
            out.add(kind + ":" + entry.get(kind).get("fixtureId").asLong());
        }
        return out;
    }

    private Instant daysAgo(int days) {
        return now.minus(days, ChronoUnit.DAYS);
    }

    // a club pick of 2-1 for the home side, 40 points once settled; returns the fixture id
    private long clubPick(User owner, int n, Instant kickoff, boolean settled) {
        long fixtureId = BASE + 100 + n;
        fixtureRepository.save(new Fixture(fixtureId, kickoff, 39L, "Regular Season - " + n, "FT",
                HOME, AWAY, 2, 1, HOME));
        fixtureIds.add(fixtureId);
        MatchPrediction pick = new MatchPrediction(fixtureId, owner.getId(), 2, 1, HOME);
        pick.setSettled(settled);
        if (settled) pick.setAwardedPoints(40);
        predictionRepository.save(pick);
        return fixtureId;
    }

    // a settled world cup pick of 1-0, 30 points; returns the fixture id
    private long worldCupPick(User owner, int n, Instant kickoff) {
        long fixtureId = BASE + 200 + n;
        WorldCupFixture fixture = new WorldCupFixture(fixtureId, kickoff, "Group A - " + n, WC_HOME, WC_AWAY, "FT");
        fixture.setHomeGoals(1);
        fixture.setAwayGoals(0);
        fixture.setWinnerTeamId(WC_HOME);
        worldCupFixtureRepository.save(fixture);
        worldCupFixtureIds.add(fixtureId);
        WorldCupPrediction pick = new WorldCupPrediction(owner.getId(), fixtureId, WC_HOME, 1, 0);
        pick.setSettled(true);
        pick.setAwardedPoints(30);
        worldCupPredictionRepository.save(pick);
        return fixtureId;
    }
}
