package com.yasser.footballersmarket.playerstats;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

// Jan 1 up to the configured end, both included
class TransferWindowTest {

    private final TransferWindow window = new TransferWindow("02-10");

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource({
            "2027-01-01, true",
            "2027-01-20, true",
            "2027-02-10, true",
            "2027-02-11, false",
            "2026-09-01, false",
            "2026-12-31, false"
    })
    void shouldBeInsideFromJanuaryFirstToTheConfiguredEnd(LocalDate date, boolean inside) {
        assertThat(window.isWinterWindow(date)).isEqualTo(inside);
    }
}
