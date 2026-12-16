package com.yasser.footballersmarket.rapidapi;

import com.yasser.footballersmarket.rapidapi.dto.PlayerResponse;
import com.yasser.footballersmarket.rapidapi.dto.PlayerStats;
import com.yasser.footballersmarket.rapidapi.dto.PlayersApiResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.util.List;

// rapid's /players for this season: one player's season (the pending job, in the winter window), or
// a league's players a page at a time (the season seed). one request per call
@Service
public class RapidPlayersClient {
    private final Logger logger = LoggerFactory.getLogger(RapidPlayersClient.class);
    private final RestTemplate restTemplate;
    private final RapidApiConfig rapidApiConfig;

    public RapidPlayersClient(RestTemplate restTemplate, RapidApiConfig rapidApiConfig) {
        this.restTemplate = restTemplate;
        this.rapidApiConfig = rapidApiConfig;
    }

    // an entry per club and competition he played in. empty when the api has nothing for him this
    // season; null when the call failed
    public List<PlayerStats> fetchSeasonEntries(Long rapidPlayerId) {
        PlayersApiResponse body = get("/players?id=" + rapidPlayerId + "&season=" + rapidApiConfig.getRapidApiSeason());
        if (body == null) return null;
        if (body.getResponse() == null || body.getResponse().isEmpty()) return List.of();

        PlayerResponse player = body.getResponse().get(0);
        return player.getStatistics() == null ? List.of() : player.getStatistics();
    }

    // one page (20 players) of a league's players this season, with paging.total for how many pages
    // there are. null when the call failed
    public PlayersApiResponse fetchLeaguePage(Long leagueId, int page) {
        return get("/players?league=" + leagueId + "&season=" + rapidApiConfig.getRapidApiSeason() + "&page=" + page);
    }

    private PlayersApiResponse get(String path) {
        String fullUrl = rapidApiConfig.getRapidApiUrl() + path;
        logger.info("fetching players url: {}", fullUrl);

        HttpHeaders headers = new HttpHeaders();
        headers.set("x-rapidapi-host", rapidApiConfig.getRapidApiHost());
        headers.set("x-rapidapi-key", rapidApiConfig.getRapidApiKey());

        try {
            ResponseEntity<PlayersApiResponse> res = restTemplate.exchange(
                    fullUrl, HttpMethod.GET, new HttpEntity<Void>(headers), PlayersApiResponse.class);

            PlayersApiResponse body = res.getBody();
            if (body == null) {
                logger.error("players: empty body for {}", path);
                return null;
            }
            // the api answers 200 even when it rejects the request
            if (body.hasErrors()) {
                logger.error("players: api reported errors for {}: {}", path, body.getErrors());
                return null;
            }
            return body;
        } catch (RestClientException e) {
            logger.error("players: fetch failed for {}: {}", path, e.getMessage());
            return null;
        }
    }
}
