package com.yasser.footballersmarket.matchpredictions;

import com.yasser.footballersmarket.fixture.Fixture;
import com.yasser.footballersmarket.fixture.FixtureRepository;
import com.yasser.footballersmarket.fixture.Team;
import com.yasser.footballersmarket.fixture.TeamRepository;
import com.yasser.footballersmarket.matchpredictions.dto.ClubFixtureResponse;
import com.yasser.footballersmarket.matchpredictions.dto.MatchPredictionResponse;
import com.yasser.footballersmarket.matchpredictions.dto.PredictionHistoryItem;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

// the read side of club predictions, for the prediction card and a user's history. the write side
// (validation, closing at kickoff) is PredictionService
@Service
public class PredictionQueryService {
    // the card has a page for yesterday's results: two days back covers ALL of yesterday in any
    // viewer's time zone (one day back from 21:00 dropped yesterday's 19:00 match); the card filters
    // by day. discovery stores today's and tomorrow's fixtures, so 3 days ahead covers all of them
    static final Duration SHOWN_BEFORE_NOW = Duration.ofDays(2);
    static final Duration SHOWN_AFTER_NOW = Duration.ofDays(3);

    private final FixtureRepository fixtureRepository;
    private final TeamRepository teamRepository;
    private final PredictionRepository predictionRepository;

    public PredictionQueryService(FixtureRepository fixtureRepository, TeamRepository teamRepository,
                                  PredictionRepository predictionRepository) {
        this.fixtureRepository = fixtureRepository;
        this.teamRepository = teamRepository;
        this.predictionRepository = predictionRepository;
    }

    // the predictable fixtures around now, earliest first. every league fixture is stored for player
    // stats, but only the important ones take predictions
    public List<ClubFixtureResponse> fixtures() {
        return fixtures(Instant.now());
    }

    List<ClubFixtureResponse> fixtures(Instant now) {
        List<Fixture> fixtures = fixtureRepository.findByDateGreaterThanEqualAndDateLessThanOrderByDateAsc(
                        now.minus(SHOWN_BEFORE_NOW), now.plus(SHOWN_AFTER_NOW))
                .stream()
                .filter(Fixture::isImportant)
                .toList();
        Map<Long, Team> teams = teamsOf(fixtures);
        return fixtures.stream().map(fixture -> toResponse(fixture, teams)).toList();
    }

    public List<MatchPredictionResponse> userPredictions(Long userId) {
        return predictionRepository.findByUserId(userId).stream()
                .map(prediction -> new MatchPredictionResponse(prediction.getFixtureId(),
                        prediction.getWinnerTeamId(), prediction.getHomeScore(), prediction.getAwayScore(),
                        prediction.getAwardedPoints(), prediction.isSettled()))
                .toList();
    }

    // settled picks only: an open pick stays private until its match is over. newest first
    public List<PredictionHistoryItem> userHistory(Long userId) {
        return historyItems(predictionRepository.findByUserIdAndSettledTrue(userId)).stream()
                .sorted(Comparator.comparing(PredictionHistoryItem::date, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
    }

    // these picks next to their matches' results, in the order given (a page of a user's history
    // keeps its own order); a pick whose fixture row is gone is left out
    public List<PredictionHistoryItem> historyItems(List<MatchPrediction> predictions) {
        Map<Long, Fixture> fixtures = fixtureRepository.findAllById(
                        predictions.stream().map(MatchPrediction::getFixtureId).toList())
                .stream()
                .collect(Collectors.toMap(Fixture::getId, Function.identity()));
        Map<Long, Team> teams = teamsOf(fixtures.values());

        return predictions.stream()
                .filter(prediction -> fixtures.containsKey(prediction.getFixtureId()))
                .map(prediction -> {
                    Fixture fixture = fixtures.get(prediction.getFixtureId());
                    return new PredictionHistoryItem(fixture.getId(), fixture.getLeagueId(), fixture.getRound(),
                            fixture.getDate(),
                            team(teams, fixture.getHomeTeamId(), fixture.getHomeTeamPosition()),
                            team(teams, fixture.getAwayTeamId(), fixture.getAwayTeamPosition()),
                            fixture.getHomeGoals(), fixture.getAwayGoals(), fixture.getWinnerTeamId(),
                            prediction.getWinnerTeamId(), prediction.getHomeScore(), prediction.getAwayScore(),
                            prediction.getAwardedPoints());
                })
                .toList();
    }

    private ClubFixtureResponse toResponse(Fixture fixture, Map<Long, Team> teams) {
        return new ClubFixtureResponse(fixture.getId(), fixture.getDate(), fixture.getLeagueId(),
                fixture.getRound(), fixture.getStatus(),
                team(teams, fixture.getHomeTeamId(), fixture.getHomeTeamPosition()),
                team(teams, fixture.getAwayTeamId(), fixture.getAwayTeamPosition()),
                fixture.getHomeGoals(), fixture.getAwayGoals(), fixture.getWinnerTeamId());
    }

    // discovery stores both teams of every fixture it saves; a missing row still shows the id
    private static ClubFixtureResponse.TeamInfo team(Map<Long, Team> teams, Long id, Integer position) {
        Team team = id == null ? null : teams.get(id);
        return new ClubFixtureResponse.TeamInfo(id, team == null ? null : team.getName(),
                team == null ? null : team.getLogoUrl(), position);
    }

    private Map<Long, Team> teamsOf(Collection<Fixture> fixtures) {
        List<Long> ids = fixtures.stream()
                .flatMap(fixture -> Stream.of(fixture.getHomeTeamId(), fixture.getAwayTeamId()))
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        return teamRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(Team::getId, Function.identity()));
    }
}
