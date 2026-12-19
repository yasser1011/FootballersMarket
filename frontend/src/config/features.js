// switches for whole parts of the app. committed on purpose (Config.js, the api url, is not), and
// read at build time: the CI build has no env variables to carry them
//
// world cup mode: the navbar toggle and every /worldcup page. off since the tournament ended; the
// code stays for a later cleanup. users' world cup predictions stay visible in the rankings history
export const WORLD_CUP_ENABLED = false;
