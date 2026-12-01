package com.yasser.footballersmarket.playerstats;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.MonthDay;
import java.time.ZoneId;

// the winter transfer window: Jan 1 up to winter-transfer-market-end (MM-dd), both days included.
// a player new to us inside it may have played for another club this season already
@Component
public class TransferWindow {
    private static final ZoneId ZONE = ZoneId.of("Europe/Istanbul");

    private final MonthDay winterEnd;

    public TransferWindow(@Value("${winter-transfer-market-end}") String winterEnd) {
        this.winterEnd = MonthDay.parse("--" + winterEnd);
    }

    public boolean isWinterWindowNow() {
        return isWinterWindow(LocalDate.now(ZONE));
    }

    boolean isWinterWindow(LocalDate date) {
        // every day of the year is on or after Jan 1, so only the end needs checking
        return !MonthDay.from(date).isAfter(winterEnd);
    }
}
