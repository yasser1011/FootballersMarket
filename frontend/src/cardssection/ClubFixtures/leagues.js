// the competitions fixture discovery tracks (backend TournamentCatalog), by api-football league id
export const LEAGUE_NAMES = {
  39: "Premier League",
  140: "La Liga",
  135: "Serie A",
  78: "Bundesliga",
  61: "Ligue 1",
  2: "Champions League",
};

export const leagueName = (leagueId) => LEAGUE_NAMES[leagueId] || "";
