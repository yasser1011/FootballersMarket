package com.yasser.footballersmarket.transaction;

import com.yasser.footballersmarket.matchpredictions.PredictionRepository;
import com.yasser.footballersmarket.player.Player;
import com.yasser.footballersmarket.player.PlayerService;
import com.yasser.footballersmarket.player.dto.PlayerDetailsResDto;
import com.yasser.footballersmarket.playerstats.PlayerLeagueStats;
import com.yasser.footballersmarket.playerusercurrentbought.PlayerUserCurrentBought;
import com.yasser.footballersmarket.playerusercurrentbought.PlayerUserCurrentBoughtService;
import com.yasser.footballersmarket.testcotainer.BaseIntegrationTest;
import com.yasser.footballersmarket.transaction.dto.TransactionException;
import com.yasser.footballersmarket.transaction.dto.TransactionRequest;
import com.yasser.footballersmarket.user.User;
import com.yasser.footballersmarket.user.UserService;
import com.yasser.footballersmarket.worldcup.WorldCupPredictionRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.DefaultTransactionDefinition;

import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

// the row lock on the user (findByIdForUpdate) is all that stops two trades of one user from both
// reading the same points and squad: the holdings table has no unique (user, player). so two
// requests at once, against the real postgres: a race repeated until it must have overlapped, and
// a run where the test itself holds the lock, so the overlap is certain
class TransactionLockIntegrationTest extends BaseIntegrationTest {
    // ids of this class alone, so rows other classes leave behind never collide with ours
    private static final Long PLAYER_ID = 9_900_001L;
    private static final int BUY = 1;
    private static final int SELL = 2;
    private static final int START_POINTS = 10000;
    private static final String OK = "ok";

    @Autowired
    private TransactionService transactionService;
    @Autowired
    private PlayerService playerService;
    @Autowired
    private UserService userService;
    @Autowired
    private PlayerUserCurrentBoughtService playerUserCurrentBoughtService;
    @Autowired
    private PredictionRepository predictionRepository;
    @Autowired
    private WorldCupPredictionRepository worldCupPredictionRepository;
    @Autowired
    private PlatformTransactionManager transactionManager;

    private final ExecutorService threads = Executors.newFixedThreadPool(2);
    private int price;

    @BeforeEach
    void setUp() {
        cleanUp();
        // a fixture player with no team: priced from the db, no 365 call, never in a live match
        Player player = new Player(PLAYER_ID, 9_900_001, "Lock Player", LocalDate.of(2000, 1, 1), "Arsenal",
                "Arsenal", "fixture");
        player.setLeagueStats(new PlayerLeagueStats(10, 2, 7.5));
        playerService.savePlayer(player);
        price = playerService.resolveForTransaction(PLAYER_ID, null).getPrice();
    }

    // after each test too: users and holdings of ours must not block another class's deletes
    @AfterEach
    void cleanUp() {
        playerUserCurrentBoughtService.deleteAll();
        transactionService.deleteAll();
        predictionRepository.deleteAll();
        worldCupPredictionRepository.deleteAll();
        userService.deleteAll();
        playerService.deleteAll();
    }

    @AfterEach
    void stopThreads() {
        threads.shutdownNow();
    }

    // both requests start at the same instant, a hundred times over: without the lock at least one
    // round sees both read "not owned" and buy him twice. with it no round can fail, whoever wins
    @RepeatedTest(value = 100, name = "round {currentRepetition} of {totalRepetitions}")
    void shouldBuyAPlayerOnceWhenTheSameUserBuysHimTwiceAtOnce() throws Exception {
        User user = newUser("racer");
        CyclicBarrier bothReady = new CyclicBarrier(2);

        Future<String> first = threads.submit(() -> tradeWhenBothReady(bothReady, user.getId(), BUY));
        Future<String> second = threads.submit(() -> tradeWhenBothReady(bothReady, user.getId(), BUY));
        List<String> outcomes = List.of(first.get(15, TimeUnit.SECONDS), second.get(15, TimeUnit.SECONDS));

        assertThat(outcomes).containsExactlyInAnyOrder(OK, "ALREADY_OWNED");
        assertThat(holdings(user)).isEqualTo(1);
        assertThat(points(user)).isEqualTo(START_POINTS - price);
    }

    // the test takes the user's lock itself, so the second sell must wait for it. the first sell
    // runs inside the test's transaction; once it commits, the waiting sell reads that he is gone
    @Test
    void shouldMakeASecondSellWaitForTheLockAndThenFindThePlayerSold() throws Exception {
        User user = newUser("seller");
        playerUserCurrentBoughtService.savePlayerUserCurrBoughtTransaction(
                new PlayerUserCurrentBought(user.getId(), PLAYER_ID, 500));

        TransactionStatus held = transactionManager.getTransaction(new DefaultTransactionDefinition());
        Future<String> waiting;
        try {
            userService.findByIdForUpdate(user.getId());                  // the test now holds the row

            waiting = threads.submit(() -> trade(user.getId(), SELL));
            Thread.sleep(500);
            assertThat(waiting.isDone()).as("the second sell should be waiting on the lock").isFalse();

            // the first sell, in the transaction that holds the lock
            PlayerDetailsResDto player = playerService.resolveForTransaction(PLAYER_ID, null);
            transactionService.applyBuyOrSell(user.getId(), request(SELL), player);
        } catch (Throwable e) {
            transactionManager.rollback(held);
            throw e;
        }
        transactionManager.commit(held);

        assertThat(waiting.get(15, TimeUnit.SECONDS)).isEqualTo("NOT_OWNED");
        assertThat(holdings(user)).isZero();
        assertThat(points(user)).as("credited once").isEqualTo(START_POINTS + price);
    }

    // ---- helpers ----

    private String tradeWhenBothReady(CyclicBarrier bothReady, Long userId, int type) throws Exception {
        bothReady.await(5, TimeUnit.SECONDS);
        return trade(userId, type);
    }

    // "ok", or the failure's name
    private String trade(Long userId, int type) {
        try {
            transactionService.makeTransaction(userId, request(type));
            return OK;
        } catch (TransactionException e) {
            return e.getTransactionFailure().name();
        }
    }

    private TransactionRequest request(int type) {
        return new TransactionRequest(PLAYER_ID, null, type, price);
    }

    private User newUser(String name) {
        User user = new User(name, "pass", START_POINTS);
        userService.saveUsersList(List.of(user));
        return user;
    }

    private int holdings(User user) {
        return playerUserCurrentBoughtService.getUserBasicCurrBoughtPlayers(user.getId()).size();
    }

    private int points(User user) {
        return userService.findUserById(user.getId()).getPoints();
    }
}
