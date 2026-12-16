package com.yasser.footballersmarket.rapidapi;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;

@Configuration
// Spring does not allow injecting to static fields
// also class is singleton no need to have static fields
public class RapidApiConfig {
    @Value("${rapidApiUrl}")
    private String rapidApiUrl;

    @Value("${rapidFixturesEndpoint}")
    private String rapidApiFixturesEndpoint;

    @Value("${rapidLeagueStandingsEndpoint}")
    private String rapidApiLeagueStandingsEndpoint;

    @Value("${x-rapidapi-host}")
    private String rapidApiHost;

    @Value("${x-rapidapi-key}")
    private String rapidApiKey;

    @Value("${rapidapi-season}")
    private String rapidSearchSeason;

    public String getRapidApiUrl() {
        return rapidApiUrl;
    }

    public String getRapidApiFixturesEndpoint() {
        return rapidApiFixturesEndpoint;
    }

    public String getRapidApiLeagueStandingsEndpoint() {
        return rapidApiLeagueStandingsEndpoint;
    }

    public String getRapidApiHost() {
        return rapidApiHost;
    }

    public String getRapidApiKey() {
        return rapidApiKey;
    }

    public String getRapidApiSeason() {
        return rapidSearchSeason;
    }
}
