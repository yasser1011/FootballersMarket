package com.yasser.footballersmarket.userprofile;

import com.yasser.footballersmarket.matchpredictions.MatchPrediction;
import com.yasser.footballersmarket.matchpredictions.PredictionQueryService;
import com.yasser.footballersmarket.matchpredictions.PredictionRepository;
import com.yasser.footballersmarket.matchpredictions.dto.PredictionHistoryItem;
import com.yasser.footballersmarket.playerusercurrentbought.PlayerUserCurrentBoughtDto;
import com.yasser.footballersmarket.playerusercurrentbought.PlayerUserCurrentBoughtService;
import com.yasser.footballersmarket.worldcup.WorldCupPrediction;
import com.yasser.footballersmarket.worldcup.WorldCupPredictionRepository;
import com.yasser.footballersmarket.worldcup.WorldCupPredictionService;
import com.yasser.footballersmarket.worldcup.dto.UserPredictionHistoryItem;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

// what anyone may see of another user: his settled predictions, club and world cup together, and
// his squad
@Service
public class UserProfileService {
    public static final int DEFAULT_PAGE_SIZE = 10;
    public static final int MAX_PAGE_SIZE = 50;

    // both kinds of settled pick by their match's kickoff, newest first, one page of them. the
    // picks store no time of their own; a pick is made before kickoff and settled after it, so the
    // kickoff orders them. ties (one kickoff, both kinds) are broken so a page never repeats or
    // skips a pick. one row past the page says whether another page follows
    private static final String HISTORY_PAGE = """
            select kind, id from (
                select 'club' as kind, mp.id as id, f.date as kickoff
                from match_prediction mp join fixture f on f.id = mp.fixture_id
                where mp.user_id = :userId and mp.settled
                union all
                select 'worldCup' as kind, wp.id as id, wf.date as kickoff
                from world_cup_prediction wp join world_cup_fixture wf on wf.id = wp.fixture_id
                where wp.user_id = :userId and wp.settled
            ) picks
            order by kickoff desc, kind, id desc
            limit :limit offset :offset
            """;

    @PersistenceContext
    private EntityManager entityManager;
    private final PredictionRepository predictionRepository;
    private final PredictionQueryService predictionQueryService;
    private final WorldCupPredictionRepository worldCupPredictionRepository;
    private final WorldCupPredictionService worldCupPredictionService;
    private final PlayerUserCurrentBoughtService playerUserCurrentBoughtService;

    public UserProfileService(PredictionRepository predictionRepository,
                              PredictionQueryService predictionQueryService,
                              WorldCupPredictionRepository worldCupPredictionRepository,
                              WorldCupPredictionService worldCupPredictionService,
                              PlayerUserCurrentBoughtService playerUserCurrentBoughtService) {
        this.predictionRepository = predictionRepository;
        this.predictionQueryService = predictionQueryService;
        this.worldCupPredictionRepository = worldCupPredictionRepository;
        this.worldCupPredictionService = worldCupPredictionService;
        this.playerUserCurrentBoughtService = playerUserCurrentBoughtService;
    }

    // page from 0; size clamped to 1..MAX_PAGE_SIZE so nobody can ask for a whole history at once
    @Transactional(readOnly = true)
    public PredictionHistoryPage predictionHistory(Long userId, int page, int size) {
        int pageNumber = Math.max(page, 0);
        int pageSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);

        @SuppressWarnings("unchecked")
        List<Object[]> rows = entityManager.createNativeQuery(HISTORY_PAGE)
                .setParameter("userId", userId)
                .setParameter("limit", pageSize + 1)
                .setParameter("offset", (long) pageNumber * pageSize)
                .getResultList();
        boolean hasNext = rows.size() > pageSize;
        if (hasNext) rows = rows.subList(0, pageSize);

        List<Long> clubIds = new ArrayList<>();
        List<Long> worldCupIds = new ArrayList<>();
        for (Object[] row : rows) {
            Long id = ((Number) row[1]).longValue();
            if (PredictionHistoryEntry.CLUB.equals(row[0])) clubIds.add(id);
            else worldCupIds.add(id);
        }

        Map<Long, PredictionHistoryItem> club = clubItems(clubIds);
        Map<Long, UserPredictionHistoryItem> worldCup = worldCupItems(worldCupIds);

        // back in the query's order
        List<PredictionHistoryEntry> entries = new ArrayList<>();
        for (Object[] row : rows) {
            Long id = ((Number) row[1]).longValue();
            if (PredictionHistoryEntry.CLUB.equals(row[0])) {
                PredictionHistoryItem item = club.get(id);
                if (item != null) entries.add(PredictionHistoryEntry.club(item));
            } else {
                UserPredictionHistoryItem item = worldCup.get(id);
                if (item != null) entries.add(PredictionHistoryEntry.worldCup(item));
            }
        }
        return new PredictionHistoryPage(entries, pageNumber, hasNext);
    }

    // keyed by prediction id. the items carry the fixture id, not the prediction's, so the two are
    // paired up through the predictions themselves (one pick per user per fixture)
    private Map<Long, PredictionHistoryItem> clubItems(List<Long> ids) {
        if (ids.isEmpty()) return Map.of();
        List<MatchPrediction> predictions = predictionRepository.findAllById(ids);
        Map<Long, Long> predictionByFixture = predictions.stream()
                .collect(Collectors.toMap(MatchPrediction::getFixtureId, MatchPrediction::getId));
        Map<Long, PredictionHistoryItem> items = new HashMap<>();
        for (PredictionHistoryItem item : predictionQueryService.historyItems(predictions)) {
            items.put(predictionByFixture.get(item.fixtureId()), item);
        }
        return items;
    }

    private Map<Long, UserPredictionHistoryItem> worldCupItems(List<Long> ids) {
        if (ids.isEmpty()) return Map.of();
        List<WorldCupPrediction> predictions = worldCupPredictionRepository.findAllById(ids);
        Map<Long, Long> predictionByFixture = predictions.stream()
                .collect(Collectors.toMap(WorldCupPrediction::getFixtureId, WorldCupPrediction::getId));
        Map<Long, UserPredictionHistoryItem> items = new HashMap<>();
        for (UserPredictionHistoryItem item : worldCupPredictionService.historyItems(predictions)) {
            items.put(predictionByFixture.get(item.fixtureId()), item);
        }
        return items;
    }

    // priced exactly like his own My Team page (externally maintained players refreshed). no
    // transaction here: that refresh may call 365, see getUserBoughtPlayers
    public List<UserSquadPlayer> squad(Long userId) {
        List<PlayerUserCurrentBoughtDto> players = playerUserCurrentBoughtService.getUserBoughtPlayers(userId);
        return players.stream()
                .map(player -> new UserSquadPlayer(player.getId(), player.getExternalServicePlayerId(),
                        player.getName(), player.getPhotoUrl(), player.getExternalServicePlayerClub(),
                        player.getClubPhotoUrl(), player.getPosition(), player.getPrice(),
                        profit(player.getPrice(), player.getBuyPrice())))
                .toList();
    }

    private static Integer profit(Integer price, Integer buyPrice) {
        return price == null || buyPrice == null ? null : price - buyPrice;
    }
}
