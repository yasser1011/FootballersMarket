package com.yasser.footballersmarket.rapidapi;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class RapidNamesTest {

    // the one rapid really sends (O'Shea, O'Riley, O'Nien in the premier league), which HtmlUtils
    // alone leaves as it is
    @Test
    void shouldUnescapeAnApostrophe() {
        assertThat(RapidNames.unescape("D. O&apos;Shea")).isEqualTo("D. O'Shea");
    }

    @Test
    void shouldUnescapeOtherEntities() {
        assertThat(RapidNames.unescape("O&#39;Riley")).isEqualTo("O'Riley");
        assertThat(RapidNames.unescape("Jos&eacute; S&aacute;")).isEqualTo("José Sá");
        assertThat(RapidNames.unescape("A &amp; B")).isEqualTo("A & B");
    }

    @Test
    void shouldLeaveAPlainNameAndNullAlone() {
        assertThat(RapidNames.unescape("C. Gakpo")).isEqualTo("C. Gakpo");
        assertThat(RapidNames.unescape(null)).isNull();
    }
}
