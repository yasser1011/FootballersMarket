package com.yasser.footballersmarket.scores365;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

// the name sent to 365's search, from the lineup names api-football really sends (both shapes appear
// in one match: "B. Mbeumo" next to "Bruno Fernandes"). each of these was checked against 365's search
class ScoresServiceSearchNameTest {

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource(delimiter = '|', value = {
            "B. Mbeumo|Mbeumo",
            "J. Justin|Justin",
            "D. Calvert-Lewin|Calvert-Lewin",
            // accents go: 365 finds "Muharemovic"
            "T. Muharemović|Muharemovic",
            // a surname of two words keeps its space: "deLigt" finds nobody
            "M. de Ligt|de Ligt",
            "K. De Bruyne|De Bruyne",
            // a full name is sent as it is
            "Bruno Fernandes|Bruno Fernandes",
            "Lisandro Martínez|Lisandro Martinez"
    })
    void shouldSearchBySurnameAfterAnInitialAndByTheFullNameOtherwise(String lineupName, String query) {
        assertThat(ScoresService.simplifyPlayerNameForSearchRequest(lineupName)).isEqualTo(query);
    }
}
