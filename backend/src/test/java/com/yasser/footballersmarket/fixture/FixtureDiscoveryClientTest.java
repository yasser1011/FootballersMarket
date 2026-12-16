package com.yasser.footballersmarket.fixture;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.yasser.footballersmarket.fixture.client.FixtureDiscoveryClient;
import com.yasser.footballersmarket.fixture.dto.FixtureResponseDto;
import com.yasser.footballersmarket.fixture.dto.FixtureResponseDto.Response;
import com.yasser.footballersmarket.rapidapi.RapidApiConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestTemplate;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FixtureDiscoveryClientTest {
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 9);

    @Mock
    private RestTemplate restTemplate;
    @Mock
    private RapidApiConfig rapidApiConfig;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private FixtureDiscoveryClient client;

    @BeforeEach
    void setUp() {
        lenient().when(rapidApiConfig.getRapidApiUrl()).thenReturn("https://api.test");
        lenient().when(rapidApiConfig.getRapidApiFixturesEndpoint()).thenReturn("/fixtures");
        client = new FixtureDiscoveryClient(restTemplate, rapidApiConfig);
    }

    @Test
    void shouldReturnTheFixtures() {
        givenBody(new FixtureResponseDto(new Response[]{fixture(1635610L)}));

        assertThat(client.fetchFixtures(2L, TODAY, TODAY.plusDays(1)).response()).hasSize(1);
    }

    // the api answers a rate-limited request with 200, an empty response and the reason in errors:
    // a failure, not "no fixtures" (the CL, last in the run, was silently lost this way)
    @Test
    void shouldFailWhenTheApiAnswers200WithErrors() throws Exception {
        givenBody(new FixtureResponseDto(objectMapper.readTree(
                "{\"rateLimit\": \"Too many requests. Your rate limit is 10 requests per minute.\"}"),
                new Response[0]));

        assertThatThrownBy(() -> client.fetchFixtures(2L, TODAY, TODAY.plusDays(1)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("rateLimit");
    }

    // no errors is sent as an empty array
    @Test
    void shouldTreatAnEmptyErrorsArrayAsNoErrors() throws Exception {
        givenBody(new FixtureResponseDto(objectMapper.readTree("[]"), new Response[0]));

        assertThat(client.fetchFixtures(2L, TODAY, TODAY.plusDays(1)).response()).isEmpty();
    }

    private void givenBody(FixtureResponseDto body) {
        when(restTemplate.exchange(any(String.class), eq(HttpMethod.GET), any(HttpEntity.class),
                eq(FixtureResponseDto.class))).thenReturn(ResponseEntity.ok(body));
    }

    private Response fixture(Long id) {
        return new Response(new Response.Fixture(id, null, null, null), null, null, null, null);
    }
}
