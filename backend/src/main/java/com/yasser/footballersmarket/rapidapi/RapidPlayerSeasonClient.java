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

// one player's season so far: an entry per club and competition he played in. one request
@Service
public class RapidPlayerSeasonClient {
    private final Logger logger = LoggerFactory.getLogger(RapidPlayerSeasonClient.class);
    private final RestTemplate restTemplate;
    private final RapidApiConfig rapidApiConfig;

    public RapidPlayerSeasonClient(RestTemplate restTemplate, RapidApiConfig rapidApiConfig) {
        this.restTemplate = restTemplate;
        this.rapidApiConfig = rapidApiConfig;
    }

    // empty when the api has nothing for him this season; null when the call failed
    public List<PlayerStats> fetchSeasonEntries(Long rapidPlayerId) {
        String fullUrl = rapidApiConfig.getRapidApiUrl() + "/players?id=" + rapidPlayerId
                + "&season=" + rapidApiConfig.getRapidApiSeason();
        logger.info("fetching player season url: {}", fullUrl);

        HttpHeaders headers = new HttpHeaders();
        headers.set("x-rapidapi-host", rapidApiConfig.getRapidApiHost());
        headers.set("x-rapidapi-key", rapidApiConfig.getRapidApiKey());

        try {
            ResponseEntity<PlayersApiResponse> res = restTemplate.exchange(
                    fullUrl, HttpMethod.GET, new HttpEntity<Void>(headers), PlayersApiResponse.class);

            PlayersApiResponse body = res.getBody();
            if (body == null) {
                logger.error("player season: empty body for player {}", rapidPlayerId);
                return null;
            }
            // the api answers 200 even when it rejects the request
            if (body.hasErrors()) {
                logger.error("player season: api reported errors for player {}: {}", rapidPlayerId, body.getErrors());
                return null;
            }
            if (body.getResponse() == null || body.getResponse().isEmpty()) return List.of();

            PlayerResponse player = body.getResponse().get(0);
            return player.getStatistics() == null ? List.of() : player.getStatistics();
        } catch (RestClientException e) {
            logger.error("player season: fetch failed for player {}: {}", rapidPlayerId, e.getMessage());
            return null;
        }
    }
}
