package com.yasser.footballersmarket.player;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

// the club check the pending player job validates a 365 search result with (and the details page's
// "club updated" flag). each league pair is api-football's name | 365scores' name for the same club,
// 365's taken from its 2026-27 standings. PL api-football names come from a recorded api-football
// response (src/test/resources/fixture); the other leagues' are api-football's usual names, unverified
// -- a wrong one only means a player is flagged for a manual look, never matched to the wrong club
class ClubNamesTest {

    @ParameterizedTest(name = "{0} = {1}")
    @CsvSource(delimiter = '|', value = {
            // premier league
            "Arsenal|Arsenal",
            "Brighton|Brighton",
            "Manchester City|Manchester City",
            "Liverpool|Liverpool",
            "Bournemouth|Bournemouth",
            "Brentford|Brentford",
            "Leeds|Leeds United",
            "Chelsea|Chelsea",
            "Everton|Everton",
            "Tottenham|Tottenham",
            "Hull City|Hull City",
            "Aston Villa|Aston Villa",
            "Newcastle|Newcastle United",
            "Nottingham Forest|Nottingham Forest",
            "Coventry|Coventry",
            "Fulham|Fulham",
            "Ipswich|Ipswich",
            "Sunderland|Sunderland",
            "Manchester United|Manchester United",
            "Crystal Palace|Crystal Palace",
            // la liga
            "Barcelona|FC Barcelona",
            "Real Madrid|Real Madrid",
            "Atletico Madrid|Atletico Madrid",
            "Real Betis|Real Betis",
            "Real Sociedad|Real Sociedad",
            "Racing Santander|Racing Santander",
            "Sevilla|Sevilla",
            "Athletic Club|Athletic Bilbao",
            "Alaves|Alaves",
            "Villarreal|Villarreal",
            "Espanyol|Espanyol",
            "Deportivo La Coruna|Deportivo A Coruña",
            "Rayo Vallecano|Rayo Vallecano",
            "Osasuna|Osasuna",
            "Celta Vigo|Celta Vigo",
            "Levante|Levante",
            "Valencia|Valencia",
            "Getafe|Getafe",
            "Elche|Elche",
            "Malaga|Malaga",
            // serie a
            "Lazio|Lazio",
            "AS Roma|AS Roma",
            "Inter|Inter Milan",
            "AC Milan|AC Milan",
            "Como|Como",
            "Juventus|Juventus",
            "Frosinone|Frosinone",
            "Bologna|Bologna",
            "Napoli|Napoli",
            "Genoa|Genoa",
            "Cagliari|Cagliari",
            "Atalanta|Atalanta",
            "Torino|Torino",
            "Lecce|Lecce",
            "Monza|Monza",
            "Fiorentina|Fiorentina",
            "Parma|Parma",
            "Sassuolo|Sassuolo",
            "Venezia|Venezia",
            "Udinese|Udinese",
            // bundesliga
            "Borussia Dortmund|Borussia Dortmund",
            "Bayern München|Bayern Munich",
            "SC Freiburg|Freiburg",
            "RB Leipzig|RB Leipzig",
            "Bayer Leverkusen|Bayer Leverkusen",
            "Werder Bremen|Werder Bremen",
            "Eintracht Frankfurt|Eintracht Frankfurt",
            "VfB Stuttgart|Stuttgart",
            "1. FC Köln|1. FC Köln",
            "SV Elversberg|SV 07 Elversberg",
            "SC Paderborn 07|SC Paderborn 07",
            "Hamburger SV|Hamburger SV",
            "FC Augsburg|FC Augsburg",
            "1899 Hoffenheim|Hoffenheim",
            "FSV Mainz 05|Mainz 05",
            "Union Berlin|Union Berlin",
            "FC Schalke 04|Schalke 04",
            "Borussia Mönchengladbach|Borussia Mönchengladbach",
            // ligue 1
            "Paris Saint Germain|PSG",
            "Paris FC|Paris FC",
            "Stade Brestois 29|Brest",
            "Lille|Lille",
            "Lyon|Lyon",
            "Marseille|Olympique de Marseille",
            "Nice|OGC Nice",
            "Monaco|Monaco",
            "Rennes|Rennes",
            "Lorient|Lorient",
            "Lens|Lens",
            "Toulouse|Toulouse",
            "Le Mans|Le Mans",
            "Troyes|Troyes",
            "Auxerre|Auxerre",
            "Strasbourg|Strasbourg",
            "Angers|Angers",
            "Le Havre|Le Havre",
            // spellings either service may use
            "Manchester City|Man City",
            "Bayern Munchen|Bayern Munich",
            "PSG|Paris Saint Germain",
            "Paris Saint-Germain|Paris Saint Germain",
            "Man Utd|Manchester United",
            "Real Madrid|Real Madrid U19",
            "AFC Bournemouth|Bournemouth",
            "West Ham|West Ham United"
    })
    void shouldMatchTheSameClubAcrossBothServices(String first, String second) {
        assertThat(ClubNames.sameClub(first, second)).isTrue();
        assertThat(ClubNames.sameClub(second, first)).isTrue();
    }

    @ParameterizedTest(name = "{0} != {1}")
    @CsvSource(delimiter = '|', value = {
            "Arsenal|Chelsea",
            "Real Madrid|Barcelona",
            // same city or same first word, different club
            "PSG|Paris FC",
            "Paris Saint Germain|Paris FC",
            "Manchester City|Manchester United",
            "Man City|Man Utd",
            "Inter|AC Milan",
            "Inter Milan|AC Milan",
            "Real Madrid|Real Betis",
            "Real Sociedad|Real Betis",
            "Atletico Madrid|Athletic Club",
            "Atletico Madrid|Real Madrid",
            "Borussia Dortmund|Borussia Mönchengladbach",
            "Le Havre|Le Mans",
            "AS Roma|Lazio",
            "Lyon|Olympique de Marseille",
            "Sheffield United|Sheffield Wednesday",
            // a namesake club elsewhere: what the old loose check let through
            "Inter|Inter Miami",
            "Liverpool|Livingston",
            "Wolves|Wolfsburg",
            "Arsenal|Arsenal Tula",
            "Newcastle|Newcastle Jets"
    })
    void shouldTellDifferentClubsApart(String first, String second) {
        assertThat(ClubNames.sameClub(first, second)).isFalse();
        assertThat(ClubNames.sameClub(second, first)).isFalse();
    }

    @ParameterizedTest(name = "{0} vs {1}")
    @CsvSource(value = {"'',Arsenal", "Arsenal,''"}, nullValues = "''")
    void shouldNotMatchAMissingName(String first, String second) {
        assertThat(ClubNames.sameClub(first, second)).isFalse();
    }
}
