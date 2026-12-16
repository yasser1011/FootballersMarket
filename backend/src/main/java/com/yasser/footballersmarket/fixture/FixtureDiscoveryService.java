package com.yasser.footballersmarket.fixture;

import com.yasser.footballersmarket.fixture.client.FixtureDiscoveryClient;
import com.yasser.footballersmarket.fixture.client.LeagueStandingsClient;
import com.yasser.footballersmarket.fixture.dto.FixtureResponseDto;
import com.yasser.footballersmarket.fixture.tournament.LeagueTeam;
import com.yasser.footballersmarket.fixture.tournament.Tournament;
import com.yasser.footballersmarket.fixture.tournament.TournamentCatalog;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class FixtureDiscoveryService {

    private final FixtureDiscoveryClient fixtureDiscoveryClient;
    private final LeagueStandingsClient leagueStandingsClient;
    private final TournamentCatalog tournamentCatalog;
    private final FixtureSavingService fixtureSavingService;
    private final Logger logger = LoggerFactory.getLogger(FixtureDiscoveryService.class);

    // must match the @Scheduled zone below: at 01:00 Istanbul the UTC date is still the previous
    // day, so taking the window in UTC would fetch yesterday's and today's fixtures
    private static final String ZONE_STR =  "Europe/Istanbul";
    private static final ZoneId ZONE = ZoneId.of(ZONE_STR);

    // pause before every rapid request after the first, the standings call included: the plan allows
    // 10 requests a minute, and the 11 of a run (fixtures for 6 tournaments, standings for 5) with
    // pauses only between tournaments went over it -- the CL, last, came back rate-limited. 10s
    // keeps it at 6 a minute, ~100s per run. matches WorldCupConstants.RESULTS_RATE_LIMIT_MS
    static final long DISCOVERY_RATE_LIMIT_MS = 10_000L;
    private final long pauseMs;

    @Autowired
    public FixtureDiscoveryService(FixtureDiscoveryClient fixtureDiscoveryClient, TournamentCatalog tournamentCatalog,
                                   LeagueStandingsClient leagueStandingsClient,
                                   FixtureSavingService fixtureSavingService){
        this(fixtureDiscoveryClient, tournamentCatalog, leagueStandingsClient, fixtureSavingService,
                DISCOVERY_RATE_LIMIT_MS);
    }

    // tests: no real pauses
    FixtureDiscoveryService(FixtureDiscoveryClient fixtureDiscoveryClient, TournamentCatalog tournamentCatalog,
                            LeagueStandingsClient leagueStandingsClient,
                            FixtureSavingService fixtureSavingService, long pauseMs){
        this.fixtureDiscoveryClient = fixtureDiscoveryClient;
        this.tournamentCatalog = tournamentCatalog;
        this.leagueStandingsClient = leagueStandingsClient;
        this.fixtureSavingService = fixtureSavingService;
        this.pauseMs = pauseMs;
    }

    // find fixtures of today and next day for selected leagues
    // try to find also the top 4 ranked teams of each league
    // English, Spanish, Italian, German, French, Champions League
    @Scheduled(cron = "0 0 1 * * *", zone = ZONE_STR)
    public void discoverNewFixtures() throws InterruptedException {
        LocalDate today = LocalDate.now(ZONE);
        LocalDate tomorrow = today.plusDays(1);

        // everything fetched is stored (player stats need every league fixture); the filtered list
        // below says which of them are predictable
        List<FixtureResponseDto> allFixtures = new ArrayList<>();
        List<FixtureResponseDto> importantFixtures = new ArrayList<>();
        // team id -> league position, captured from the standings call we already make. frozen onto
        // each fixture row so settlement scores against the table as it stood at discovery
        Map<Long, Integer> positionByTeamId = new HashMap<>();
        List<Tournament> tournaments = tournamentCatalog.activeTournaments();

        for(int i = 0; i < tournaments.size(); i++){
            // rate-limit between rapid api calls. kept outside the try so an interrupt is not
            // swallowed, and skipped on the first pass so no time is wasted before any work
            if (i > 0) Thread.sleep(pauseMs);

            Tournament tournament = tournaments.get(i);
            // best-effort per tournament: one failing league must not abort the remaining ones
            try {
                FixtureResponseDto fixtureResponseDto =
                        fixtureDiscoveryClient.fetchFixtures(tournament.getId(), today, tomorrow);

                LeagueTeam.Team[] leagueTopTeams = new LeagueTeam.Team[0];
                if (tournament.isStanding()) {
                    // a rapid request of its own: paced like the fixtures calls
                    Thread.sleep(pauseMs);
                    List<Long> orderedTeamIds = leagueStandingsClient.fetchOrderedTeamIds(tournament.getId());
                    for (int position = 0; position < orderedTeamIds.size(); position++) {
                        positionByTeamId.put(orderedTeamIds.get(position), position + 1);
                    }
                    leagueTopTeams = orderedTeamIds.stream()
                            .map(LeagueTeam.Team::new)
                            .toArray(LeagueTeam.Team[]::new);
                }

                FixtureResponseDto important = tournament.filterImportantFixtures(fixtureResponseDto, leagueTopTeams);
                // both added only after the filter succeeded: were the filter to throw, the fixtures
                // must not be stored as "not important", because that flag is frozen on insert
                allFixtures.add(fixtureResponseDto);
                importantFixtures.add(important);
            } catch (InterruptedException e) {
                // shutting down: not one tournament's failure
                throw e;
            } catch (Exception e) {
                logger.error("fixture discovery failed for tournament {}: {}",
                        tournament.getId(), e.getMessage());
            }
        }

        // saved as one batch after the loop: a save failure loses nothing permanently, since the
        // window overlaps the next run and inserting is skipped for fixtures already stored
        try {
            fixtureSavingService.saveNewFixtures(allFixtures, positionByTeamId, idsOf(importantFixtures));
        } catch (Exception e) {
            logger.error("fixture discovery: saving failed: {}", e.getMessage());
        }
    }

    private Set<Long> idsOf(List<FixtureResponseDto> responses) {
        Set<Long> ids = new HashSet<>();
        for (FixtureResponseDto dto : responses) {
            if (dto == null || dto.response() == null) continue;
            for (FixtureResponseDto.Response fixture : dto.response()) {
                if (fixture != null && fixture.fixture() != null && fixture.fixture().id() != null) {
                    ids.add(fixture.fixture().id());
                }
            }
        }
        return ids;
    }
}
