package com.yasser.footballersmarket.playerstats;

import com.yasser.footballersmarket.player.Player;
import com.yasser.footballersmarket.player.PlayerRepository;
import com.yasser.footballersmarket.player.PlayerService;
import com.yasser.footballersmarket.playerusercurrentbought.PlayerUserCurrentBought;
import com.yasser.footballersmarket.playerusercurrentbought.PlayerUserCurrentBoughtService;
import com.yasser.footballersmarket.testcotainer.BaseIntegrationTest;
import com.yasser.footballersmarket.transaction.Transaction;
import com.yasser.footballersmarket.transaction.TransactionService;
import com.yasser.footballersmarket.user.User;
import com.yasser.footballersmarket.user.UserService;
import com.yasser.footballersmarket.worldcup.WorldCupPredictionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

// the pending player job's writes against postgres: a new player, a placeholder bought from search
// re-keyed onto his rapid id (everything pointing at it moves, nothing is lost), and a flagged one
class PendingPlayerWriterIntegrationTest extends BaseIntegrationTest {
    private static final Long RAPID_ID = 19760L;
    private static final Long PLACEHOLDER_ID = 4829105736L;
    private static final Integer EXTERNAL_ID = 41001;

    @Autowired
    private PendingPlayerWriter writer;
    @Autowired
    private PendingPlayerRepository pendingPlayerRepository;
    @Autowired
    private PlayerRepository playerRepository;
    @Autowired
    private PlayerService playerService;
    @Autowired
    private PlayerLeagueStatsRepository leagueStatsRepository;
    @Autowired
    private PlayerChampionsLeagueStatsRepository championsLeagueStatsRepository;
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

    private User user;

    @BeforeEach
    void setUp() {
        playerUserCurrentBoughtService.deleteAll();
        transactionService.deleteAll();
        worldCupPredictionRepository.deleteAll();
        userService.deleteAll();
        pendingPlayerRepository.deleteAll();
        championsLeagueStatsRepository.deleteAll();
        leagueStatsRepository.deleteAll();
        playerService.deleteAll();

        user = new User("user1", "pass1", 10000);
        userService.saveUsersList(List.of(user));
    }

    @Test
    void shouldCreateANewPlayerWithHisLeagueStats() {
        PendingPlayer pending = givenPending();

        writer.create(pending, newPlayer(7.1));

        Player created = loaded(RAPID_ID);
        assertThat(created.getUpdatedBy()).isEqualTo("fixture");
        assertThat(created.getLeagueStats().getRating()).isEqualTo(7.1);
        assertThat(pendingPlayerRepository.findById(RAPID_ID)).isEmpty();
    }

    @Test
    void shouldReKeyAPlaceholderAndMoveEverythingPointingAtIt() {
        PendingPlayer pending = givenPending();
        givenPlaceholderWithChampionsLeagueStats();
        givenUserOwns(PLACEHOLDER_ID);

        writer.createFromPlaceholder(pending, newPlayer(7.1), PLACEHOLDER_ID);

        assertThat(playerRepository.findById(PLACEHOLDER_ID)).isEmpty();
        Player rekeyed = loaded(RAPID_ID);
        // 365's current league numbers, not the placeholder's stale 6.0
        assertThat(rekeyed.getLeagueStats().getRating()).isEqualTo(7.1);
        // the CL row followed him
        assertThat(rekeyed.getChampionsLeagueStats().getRating()).isEqualTo(7.8);
        assertThat(leagueStatsRepository.findById(PLACEHOLDER_ID)).isEmpty();
        // what the user owns and has traded points at the real id now
        assertThat(playerUserCurrentBoughtService.getUserBasicCurrBoughtPlayers(user.getId()))
                .extracting(PlayerUserCurrentBought::getPlayerId).containsExactly(RAPID_ID);
        assertThat(transactionService.getTransactions(0).getContent())
                .extracting(Transaction::getPlayerId).containsExactly(RAPID_ID);
        assertThat(pendingPlayerRepository.findById(RAPID_ID)).isEmpty();
    }

    @Test
    void shouldFlagAPendingPlayerAndKeepTheReason() {
        PendingPlayer pending = givenPending();

        writer.markFailed(pending, "no 365 match at Leeds: no results");

        PendingPlayer stored = pendingPlayerRepository.findById(RAPID_ID).orElseThrow();
        assertThat(stored.getFailedAt()).isNotNull();
        assertThat(stored.getFailureReason()).isEqualTo("no 365 match at Leeds: no results");
        assertThat(pendingPlayerRepository.findByFailedAtIsNullOrderByFirstSeenAtAsc()).isEmpty();
    }

    // ---- helpers ----

    private PendingPlayer givenPending() {
        return pendingPlayerRepository.save(new PendingPlayer(RAPID_ID, "J. Justin", 63L, 1557432L, Instant.now(), 0, 0, 1, 6.5));
    }

    // bought from search before we knew him: random id, a stale league row, and a CL row
    private void givenPlaceholderWithChampionsLeagueStats() {
        Player placeholder = new Player(PLACEHOLDER_ID, EXTERNAL_ID, "James Justin", LocalDate.of(1998, 2, 23),
                "", "Leeds United", "sofascore_buy");
        placeholder.setLeagueStats(new PlayerLeagueStats(PLACEHOLDER_ID, 0, 0, 4, 6.0, placeholder));
        placeholder.setChampionsLeagueStats(new PlayerChampionsLeagueStats(PLACEHOLDER_ID, 2, 0, 0, 7.8, placeholder));
        playerService.savePlayersList(List.of(placeholder));
    }

    private void givenUserOwns(Long playerId) {
        PlayerUserCurrentBought holding = new PlayerUserCurrentBought(user.getId(), playerId, 800);
        holding.setBoughtAt(LocalDateTime.now());
        playerUserCurrentBoughtService.savePlayerUserCurrBoughtTransaction(holding);
        transactionService.saveTransactions(List.of(new Transaction(1, 800, LocalDateTime.now(), user.getId(), playerId)));
    }

    private Player newPlayer(double leagueRating) {
        Player player = new Player(RAPID_ID, EXTERNAL_ID, "James Justin", LocalDate.of(1998, 2, 23),
                "Leeds", "Leeds United", "fixture");
        player.setTeamId(63L);
        PlayerLeagueStats stats = new PlayerLeagueStats(1, 0, 9, leagueRating);
        stats.setPlayer(player);
        player.setLeagueStats(stats);
        return player;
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
