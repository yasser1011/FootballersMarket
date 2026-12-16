import * as React from "react";
import "./Home.css";
import Table from "@mui/material/Table";
import TableBody from "@mui/material/TableBody";
import { styled, withStyles } from "@mui/material/styles";
import TableContainer from "@mui/material/TableContainer";
import TableHead from "@mui/material/TableHead";
import TableRow from "@mui/material/TableRow";
import MuiTableCell from "@mui/material/TableCell";
import Paper from "@mui/material/Paper";
import { Button, CircularProgress, TableCell } from "@mui/material";
import { useState } from "react";
import { StyledTableCell } from "./Home";
import { BorderBottom } from "@mui/icons-material";
import { useLocation, useNavigate } from "react-router-dom";
import axios from "axios";
import { useEffect } from "react";
import { useOnMountUnsafe } from "../customhooks/useOnMountUnsafe";
import { UserContext } from "../Context/UserContext";
import { SelectedHomeTablePlayerContext } from "../Context/SelectedHomeTablePlayerContext";
import { useContext } from "react";

const StyledTableRow = styled(TableRow)(({ theme }) => ({
  // "&:nth-of-type(odd)": {
  //   backgroundColor: theme.palette.action.hover,
  // },
  // hide last border
  "&:last-child td, &:last-child th": {
    border: 0,
  },
}));

export const getAge = (birthDate) =>
  Math.floor((new Date() - new Date(birthDate).getTime()) / 3.15576e10);

// no rating yet (no game this season, or his league not seeded yet) comes as 0 or null: shown as a
// dash, not 0 -- he is priced as an ordinary player meanwhile, not as one rated 0
export const displayRating = (rating) =>
  rating == null || rating <= 0 ? "–" : rating;

export default function HomeTable({
  fetchPlayersUrl,
  worldCup = false,
  setPaginationOptions,
  paginationOptions,
}) {
  const { userData } = useContext(UserContext);
  const { setSelectedHomeTablePlayer } = useContext(
    SelectedHomeTablePlayerContext,
  );

  let ranOnce = false;

  const FETCH_STATUS = {
    ERROR: "error",
    SUCCESS: "success",
    LOADING: "loading",
  };

  const [players, setPlayers] = useState([]);
  const [fetchStatus, setFetchStatus] = useState(FETCH_STATUS.LOADING);

  const navigate = useNavigate();
  const { pathname } = useLocation();

  const fetchPlayers = async () => {
    setFetchStatus(FETCH_STATUS.LOADING);
    // add token if the url includes /myteam
    let playersRes;
    try {
      if (fetchPlayersUrl.includes("myteam")) {
        if (!userData.user) return;
        playersRes = await axios.get(fetchPlayersUrl, {
          headers: { Authorization: userData.token },
        });
      } else {
        playersRes = await axios.get(fetchPlayersUrl);
      }

      if (playersRes && playersRes.data) {
        if (fetchPlayersUrl.includes("myteam")) {
          setPlayers(playersRes.data);
        } else {
          setPlayers(playersRes.data.content);
          setPaginationOptions((currOptions) => {
            return {
              ...currOptions,
              disabled: false,
              rowsPerPage: 50,
              totalCount: playersRes.data.totalElements,
            };
          });
        }
        setFetchStatus(FETCH_STATUS.SUCCESS);
      }
    } catch (error) {
      setFetchStatus(FETCH_STATUS.ERROR);
    }
  };

  const navigatePlayerDetails = (player) => {
    setSelectedHomeTablePlayer(player);
    // keep WC mode based on the CURRENT route (covers the WC home table AND /worldcup/myteam),
    // not just the worldCup prop — so opening a player from the squad page in WC mode stays WC
    const prefix = pathname.startsWith("/worldcup") ? "/worldcup" : "";
    return navigate(`${prefix}/players/${player.externalServicePlayerId}`);
  };

  useEffect(() => {
    if (!ranOnce) {
      fetchPlayers();
      ranOnce = true;
    }
  }, [fetchPlayersUrl]);

  if (fetchStatus === FETCH_STATUS.LOADING) {
    return (
      <>
        <TableBody>
          <StyledTableRow>
            <TableCell align="center" colSpan={10}>
              <CircularProgress />
            </TableCell>
          </StyledTableRow>
        </TableBody>
      </>
    );
  }

  if (fetchStatus === FETCH_STATUS.ERROR) {
    return (
      <>
        <TableBody>
          <StyledTableRow>
            <TableCell align="center" colSpan={10}>
              Error Please Try Again Later
            </TableCell>
          </StyledTableRow>
        </TableBody>
      </>
    );
  }
  return (
    players && (
      <TableBody className="main-table-body">
        {players.map((player, idx) => {
          return (
            <StyledTableRow
              onClick={() => navigatePlayerDetails(player)}
              style={{ cursor: "pointer" }}
              key={player.id}
            >
              <StyledTableCell component="th" scope="row">
                <div className="table-player-col-style">
                  <span className="table-player-col-number-style">
                    {paginationOptions.rowsPerPage *
                      paginationOptions.currentPage +
                      (idx + 1)}{" "}
                  </span>
                  <img
                    src={player.photoUrl}
                    width={40}
                    height={40}
                    style={{ borderRadius: "50%" }}
                    alt=""
                  />
                  <span className="table-player-col-name-style">
                    {player.name}
                  </span>
                </div>
              </StyledTableCell>
              {/* club column is hidden in world cup mode */}
              {!worldCup && (
                <StyledTableCell>
                  <div className="table-player-col-style">
                    <img
                      src={player.clubPhotoUrl}
                      width={40}
                      height={40}
                      style={{ borderRadius: "30%" }}
                      alt=""
                    />
                    <span className="table-player-col-name-style">
                      {player.externalServicePlayerClub}
                    </span>
                  </div>
                </StyledTableCell>
              )}
              <StyledTableCell
                className="table-player-col-name-style"
                align="center"
              >
                {worldCup && player.worldCupStats?.team ? (
                  <div className="table-player-col-style">
                    <img
                      src={player.worldCupStats.team.logoUrl}
                      width={40}
                      height={40}
                      style={{ borderRadius: "30%" }}
                      alt=""
                    />
                    <span className="table-player-col-name-style">
                      {player.worldCupStats.team.name}
                    </span>
                  </div>
                ) : (
                  player.nationality
                )}
              </StyledTableCell>
              <StyledTableCell
                className="table-player-col-name-style"
                align="center"
              >
                {getAge(player.dateOfBirth)}
              </StyledTableCell>
              <StyledTableCell
                className="table-player-col-name-style"
                align="center"
              >
                {player.position}
              </StyledTableCell>
              <StyledTableCell
                className="table-player-col-name-style"
                align="center"
              >
                {worldCup
                  ? player.worldCupStats?.rating?.toFixed(2)
                  : displayRating(player.avgRating)}
              </StyledTableCell>
              <StyledTableCell
                className="table-player-col-name-style"
                align="center"
              >
                {worldCup ? player.worldCupStats?.goals : player.totalGoals}
              </StyledTableCell>
              <StyledTableCell
                className="table-player-col-name-style"
                align="center"
              >
                {worldCup ? player.worldCupStats?.assists : player.totalAssists}
              </StyledTableCell>
              {fetchPlayersUrl.includes("myteam") && (
                <StyledTableCell
                  className="table-player-col-name-style"
                  align="center"
                >
                  {player.buyPrice}
                </StyledTableCell>
              )}
              <StyledTableCell
                className="table-player-col-name-style"
                align="center"
              >
                {player.price}
              </StyledTableCell>
              <StyledTableCell
                className="table-player-col-name-style"
                align="center"
              >
                <Button size="small" variant="contained">
                  Details
                </Button>
              </StyledTableCell>
            </StyledTableRow>
          );
        })}
      </TableBody>
    )
  );
}
