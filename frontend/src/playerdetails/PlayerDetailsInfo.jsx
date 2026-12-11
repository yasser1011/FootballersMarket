import React, { useContext, useEffect, useState } from "react";
import "./PlayerDetails.css";
import {
  Box,
  Button,
  Card,
  Chip,
  CircularProgress,
  Tooltip,
  Typography,
} from "@mui/material";
import { useLocation, useParams } from "react-router-dom";
import axios from "axios";
import { useOnMountUnsafe } from "../customhooks/useOnMountUnsafe";
import { displayRating, getAge } from "../home/HomeTable";
import TransactionButton from "./TransactionButton";
import RemoveCircleOutlineIcon from "@mui/icons-material/RemoveCircleOutline";
import ArrowDropDownSharpIcon from "@mui/icons-material/ArrowDropDownSharp";
import ArrowDropUpSharpIcon from "@mui/icons-material/ArrowDropUpSharp";
import HorizontalRuleSharpIcon from "@mui/icons-material/HorizontalRuleSharp";
import { apiBaseUrl } from "../config/Config";
import { SelectedHomeTablePlayerContext } from "../Context/SelectedHomeTablePlayerContext";

export const PlayerDetailsInfo = ({
  setOuterTransactionConfirmNotificationOpen,
  setSelectedPlayerSofascoreId,
  FETCH_STATUS,
  fetchStatus,
  setFetchStatus,
  setPlayerLastRatings,
}) => {
  const { pathname } = useLocation();
  const { id } = useParams();
  const { selectedHomeTablePlayer } = useContext(
    SelectedHomeTablePlayerContext,
  );

  // the /worldcup url prefix is the single source of truth for WC mode. world cup stats are shown
  // only under /worldcup/players/:id; a plain /players/:id always renders the normal (club) view,
  // even for a world cup participant. survives refresh / shareable, unlike the old nav-state flag.
  const isWorldCupView = pathname.startsWith("/worldcup");

  const [playerDetails, setPlayerDetails] = useState();

  const transactionTypes = {
    buy: { name: "BUY", value: 1 },
    sell: { name: "SELL", value: 2, priceBought: 0 },
  };
  const [transactionType, setTransactionType] = useState(null);

  let ranOnce = false;

  const fetchPlayerDetails = async (playerExternalId) => {
    try {
      setFetchStatus(FETCH_STATUS.LOADING);
      const playerDetRes = await axios.get(
        `${apiBaseUrl}/ss/players?externalId=${playerExternalId}`,
      );
      if (playerDetRes && playerDetRes.data) {
        setPlayerDetails(playerDetRes.data);
        setPlayerLastRatings(playerDetRes.data.recentMatches);
        setFetchStatus(FETCH_STATUS.SUCCESS);
      }
    } catch (error) {
      setFetchStatus(FETCH_STATUS.ERROR);
      throw error;
    }
  };

  const fetchPlayerLastRatings = async (playerExternalId) => {
    try {
      setFetchStatus(FETCH_STATUS.LOADING);

      const playerDetRes = await axios.get(
        `${apiBaseUrl}/ss/players/last-ratings?externalId=${playerExternalId}`,
      );
      if (playerDetRes && playerDetRes.data) {
        setFetchStatus(FETCH_STATUS.SUCCESS);
        setPlayerLastRatings(playerDetRes.data);
      }
    } catch (error) {
      // last ratings are non-essential here: the info card is already rendered from the cached
      // row, so a 365 failure shows an empty ratings panel instead of erroring the whole page
      setPlayerLastRatings([]);
      setFetchStatus(FETCH_STATUS.SUCCESS);
    }
  };

  const getPlayerDetails = () => {
    // club view: always the details call. the backend decides there whether he is refreshed from
    // 365 (externally maintained or flagged) and where his last 5 come from, in one request; a
    // cached table row could be stale, and a buy at its price would then be rejected
    // ("price was updated"). for a fixture-maintained player the call is a db read only.
    //
    // world cup view: the cached row from the WC table already carries his WC stats, and the
    // last-ratings endpoint is null-safe (returns [] on a 365 miss) unlike the full details call,
    // which errored for some WC players. the last condition: a player searched from this page
    // must not be shown with the previous player's cached row
    if (
      isWorldCupView &&
      selectedHomeTablePlayer != null &&
      selectedHomeTablePlayer.worldCupStats &&
      String(selectedHomeTablePlayer.externalServicePlayerId) === String(id)
    ) {
      setPlayerDetails(selectedHomeTablePlayer);
      fetchPlayerLastRatings(id);
    } else {
      fetchPlayerDetails(id);
    }
  };

  useEffect(() => {
    console.log("player details use effect");

    if (!ranOnce) {
      console.log("player details use effect ran once");
      getPlayerDetails();
      ranOnce = true;
    }
  }, [id]);

  if (fetchStatus === FETCH_STATUS.LOADING) {
    return (
      <div>
        <Box>
          <Card className="player-details-state-card" variant="outlined">
            <CircularProgress />
          </Card>
        </Box>
      </div>
    );
  }

  if (fetchStatus === FETCH_STATUS.ERROR) {
    return (
      <div>
        <Box>
          <Card className="player-details-state-card" variant="outlined">
            Error Please Try again later
          </Card>
        </Box>
      </div>
    );
  }

  return (
    playerDetails && (
      <div>
        <Box>
          <div className="player-details-info-main-card" variant="outlined">
            <div className="player-details-header">
              <div className="player-details-header-content">
                <div className="player-details-header-content-name-wrapper">
                  <img
                    src={playerDetails.photoUrl}
                    alt=""
                    width={100}
                    height={100}
                    style={{ borderRadius: "50%" }}
                  />
                  <div className="player-details-header-content-name">
                    <Typography
                      variant="h4"
                      style={{
                        color: "white",
                      }}
                    >
                      {playerDetails.name}
                    </Typography>
                    <div className="player-details-header-content-club-wrapper">
                      {/* world cup players show their national team instead of their club */}
                      <img
                        src={
                          isWorldCupView && playerDetails.worldCupStats?.team
                            ? playerDetails.worldCupStats.team.logoUrl
                            : playerDetails.clubPhotoUrl
                        }
                        alt=""
                        width={30}
                        height={30}
                        style={{ borderRadius: "50%" }}
                      />
                      <Typography style={{ color: "white" }} variant="h6">
                        {isWorldCupView && playerDetails.worldCupStats?.team
                          ? playerDetails.worldCupStats.team.name
                          : playerDetails.externalServicePlayerClub}
                      </Typography>
                    </div>
                    {/* missing from his club's matchday squad 4 league games in a row (Player.MISSED_MATCHES_TO_FLAG):
                        likely moved to a club we don't cover, or out long-term */}
                    {!isWorldCupView && playerDetails.flagged && (
                      <Tooltip title="He hasn't been in his club's squad for the last 4 league matches. He may have moved or be out injured, so his stats now come from 365 instead of our match data.">
                        <Chip
                          size="small"
                          color="warning"
                          label="Not in recent squads"
                          style={{ marginTop: "6px", alignSelf: "flex-start" }}
                        />
                      </Tooltip>
                    )}
                  </div>
                </div>
                <div style={{ width: "7rem" }}>
                  <TransactionButton
                    player={playerDetails}
                    setPlayerDetails={setPlayerDetails}
                    setOuterTransactionConfirmNotificationOpen={
                      setOuterTransactionConfirmNotificationOpen
                    }
                    transactionTypes={transactionTypes}
                    transactionType={transactionType}
                    setTransactionType={setTransactionType}
                  />
                </div>
              </div>
            </div>

            <div className="player-details-content-wrapper">
              <div className="player-details-content-section-wrapper">
                <div className="player-details-league-stats-title">
                  General Info
                </div>
                <div className="player-details-content-grid-style">
                  <div>
                    <div className="player-details-header-title">Rating</div>
                    <div>
                      {isWorldCupView && playerDetails.worldCupStats
                        ? playerDetails.worldCupStats.rating?.toFixed(2)
                        : displayRating(playerDetails.avgRating)}
                    </div>
                  </div>
                  <div>
                    <div className="player-details-header-title">Price</div>
                    <div>{playerDetails.price}</div>
                  </div>
                  {transactionType &&
                    transactionType.name === transactionTypes.sell.name && (
                      <div>
                        <div className="player-details-header-title">
                          Bought Price
                        </div>
                        <div
                          style={{
                            display: "flex",
                            alignItems: "center",
                            justifyContent: "center",
                          }}
                        >
                          {transactionType.priceBought}
                          {transactionType.priceBought < playerDetails.price ? (
                            <ArrowDropUpSharpIcon style={{ color: "#1a7f37" }} />
                          ) : transactionType.priceBought >
                            playerDetails.price ? (
                            <ArrowDropDownSharpIcon
                              style={{ color: "#d32f2f" }}
                            />
                          ) : (
                            <HorizontalRuleSharpIcon />
                          )}
                        </div>
                      </div>
                    )}
                  <div>
                    <div className="player-details-header-title">Age</div>
                    <div>{getAge(playerDetails.dateOfBirth)}</div>
                  </div>
                  <div>
                    <div className="player-details-header-title">
                      Nationality
                    </div>
                    <div>
                      {isWorldCupView && playerDetails.worldCupStats?.team
                        ? playerDetails.worldCupStats.team.name
                        : playerDetails.nationality}
                    </div>
                  </div>
                  <div>
                    <div className="player-details-header-title">Position</div>
                    <div>{playerDetails.position}</div>
                  </div>
                  <div>
                    <div className="player-details-header-title">Injured</div>
                    <div>{playerDetails.currentlyInjured ? "Yes" : "No"}</div>
                  </div>
                </div>
              </div>
              <div className="vertical-line"></div>
              <div className="player-details-content-section-wrapper">
                <div className="player-details-league-stats-title">
                  Total League Stats
                </div>

                <div className="player-details-content-grid-style">
                  <div>
                    <div className="player-details-header-title">
                      Total Games
                    </div>
                    <div>
                      {playerDetails.leagueStats &&
                        playerDetails.leagueStats.totalNumOfGames}
                    </div>
                  </div>
                  <div>
                    <div className="player-details-header-title">
                      Total Goals
                    </div>
                    <div>
                      {playerDetails.leagueStats &&
                        playerDetails.leagueStats.goals}
                    </div>
                  </div>
                  <div>
                    <div className="player-details-header-title">
                      Total Assists
                    </div>
                    <div>
                      {playerDetails.leagueStats &&
                        playerDetails.leagueStats.assists}
                    </div>
                  </div>
                </div>
              </div>
              {isWorldCupView && playerDetails.worldCupStats && (
                <>
                  <div className="vertical-line"></div>
                  <div className="player-details-content-section-wrapper">
                    <div className="player-details-league-stats-title">
                      World Cup Stats
                    </div>
                    <div className="player-details-content-grid-style">
                      <div>
                        <div className="player-details-header-title">Games</div>
                        <div>
                          {playerDetails.worldCupStats.totalNumOfGames}
                        </div>
                      </div>
                      <div>
                        <div className="player-details-header-title">Goals</div>
                        <div>{playerDetails.worldCupStats.goals}</div>
                      </div>
                      <div>
                        <div className="player-details-header-title">
                          Assists
                        </div>
                        <div>{playerDetails.worldCupStats.assists}</div>
                      </div>
                    </div>
                  </div>
                </>
              )}
            </div>
          </div>
        </Box>
      </div>
    )
  );
};
