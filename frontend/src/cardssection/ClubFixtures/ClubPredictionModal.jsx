import React, { useContext, useState } from "react";
import {
  Box,
  Button,
  CircularProgress,
  Modal,
  TextField,
  ToggleButton,
  ToggleButtonGroup,
  Typography,
} from "@mui/material";
import axios from "axios";
import { apiBaseUrl } from "../../config/Config";
import { UserContext } from "../../Context/UserContext";
import { leagueName } from "./leagues";

// the pick for one club fixture: home / draw / away, and an optional exact score. POSTs to
// /api/predictions (the club version of worldcup/PredictionModal). a full score decides the pick,
// so the two can never disagree -- the backend would reject a mismatch
const STATUS = { IDLE: "idle", LOADING: "loading", ERROR: "error" };

const modalStyle = {
  position: "absolute",
  top: "50%",
  left: "50%",
  transform: "translate(-50%, -50%)",
  width: 440,
  maxWidth: "92vw",
  bgcolor: "background.paper",
  borderRadius: "10px",
  boxShadow: 24,
  p: 3,
};

const choiceOf = (prediction, fixture) => {
  if (!prediction) return null;
  if (prediction.winnerTeamId == null) return "draw";
  return prediction.winnerTeamId === fixture.home?.id ? "home" : "away";
};

const ClubPredictionModal = ({ fixture, existingPrediction, onClose, onSaved }) => {
  const { userData } = useContext(UserContext);

  const [choice, setChoice] = useState(choiceOf(existingPrediction, fixture));
  const [homeGoals, setHomeGoals] = useState(existingPrediction?.homeScore ?? "");
  const [awayGoals, setAwayGoals] = useState(existingPrediction?.awayScore ?? "");
  const [status, setStatus] = useState(STATUS.IDLE);
  const [errorMsg, setErrorMsg] = useState("");

  const fail = (msg) => {
    setStatus(STATUS.ERROR);
    setErrorMsg(msg);
  };

  const choiceFromScore = () => {
    if (homeGoals === "" || awayGoals === "") return null;
    const h = parseInt(homeGoals, 10);
    const a = parseInt(awayGoals, 10);
    if (isNaN(h) || isNaN(a)) return null;
    return h > a ? "home" : a > h ? "away" : "draw";
  };

  // typing a full score moves the pick with it
  const scoreChoice = choiceFromScore();
  const shownChoice = scoreChoice || choice;

  const submit = async () => {
    if (!userData.user) return fail("Please sign in to predict.");
    if ((homeGoals === "") !== (awayGoals === "")) {
      return fail("Enter both scores, or neither.");
    }
    if (!shownChoice) return fail("Pick a result or enter a score.");

    const body = {
      fixtureId: fixture.id,
      winnerTeamId:
        shownChoice === "draw"
          ? null
          : shownChoice === "home"
            ? fixture.home?.id
            : fixture.away?.id,
      homeScore: homeGoals === "" ? null : Number(homeGoals),
      awayScore: awayGoals === "" ? null : Number(awayGoals),
    };

    setStatus(STATUS.LOADING);
    setErrorMsg("");
    try {
      await axios.post(`${apiBaseUrl}/predictions`, body, {
        headers: { Authorization: userData.token },
      });
      onSaved();
    } catch (error) {
      const code = error.response && error.response.status;
      const serverMsg =
        error.response && typeof error.response.data === "string"
          ? error.response.data
          : null;
      if (code === 409) fail("This match has already started — predictions are closed.");
      else if (code === 400) fail(serverMsg || "Invalid prediction.");
      else if (code === 401 || code === 403) fail("Please sign in to predict.");
      else fail("Something went wrong, please try again.");
    }
  };

  return (
    <Modal open onClose={onClose}>
      <Box sx={modalStyle}>
        <Typography variant="h6">Predict result</Typography>
        <Typography style={{ fontSize: "0.9rem", margin: "4px 0 2px" }}>
          {fixture.home?.name} vs {fixture.away?.name}
        </Typography>
        <Typography style={{ fontSize: "0.78rem", color: "#5a667e", marginBottom: 14 }}>
          {leagueName(fixture.leagueId)} ·{" "}
          {new Date(fixture.date).toLocaleString([], {
            weekday: "short",
            day: "numeric",
            month: "short",
            hour: "2-digit",
            minute: "2-digit",
          })}
        </Typography>

        <ToggleButtonGroup
          exclusive
          fullWidth
          size="small"
          value={shownChoice}
          // a full score already decides the pick
          disabled={scoreChoice != null}
          onChange={(e, value) => value && setChoice(value)}
        >
          <ToggleButton value="home" sx={{ textTransform: "none" }}>
            {fixture.home?.name}
          </ToggleButton>
          <ToggleButton value="draw" sx={{ textTransform: "none" }}>
            Draw
          </ToggleButton>
          <ToggleButton value="away" sx={{ textTransform: "none" }}>
            {fixture.away?.name}
          </ToggleButton>
        </ToggleButtonGroup>

        <div style={{ display: "flex", gap: 10, marginTop: 16, alignItems: "center" }}>
          <TextField
            type="number"
            label={`${fixture.home?.name || "Home"} goals`}
            size="small"
            style={{ flex: 1 }}
            value={homeGoals}
            onChange={(e) => setHomeGoals(e.target.value)}
            inputProps={{ min: 0, max: 20 }}
          />
          <span>-</span>
          <TextField
            type="number"
            label={`${fixture.away?.name || "Away"} goals`}
            size="small"
            style={{ flex: 1 }}
            value={awayGoals}
            onChange={(e) => setAwayGoals(e.target.value)}
            inputProps={{ min: 0, max: 20 }}
          />
        </div>
        <Typography style={{ fontSize: "0.75rem", color: "#5a667e", marginTop: 8 }}>
          The score is optional — enter both or neither. A right pick earns points, a wrong one
          costs points, and an exact score earns a bonus.
        </Typography>

        {status === STATUS.ERROR && (
          <Typography style={{ color: "#d32f2f", fontSize: "0.82rem", marginTop: 10 }}>
            {errorMsg}
          </Typography>
        )}

        <div style={{ display: "flex", justifyContent: "flex-end", gap: 10, marginTop: 20 }}>
          <Button
            size="small"
            color="inherit"
            variant="outlined"
            onClick={onClose}
            disabled={status === STATUS.LOADING}
          >
            Cancel
          </Button>
          <Button
            size="small"
            variant="contained"
            onClick={submit}
            disabled={status === STATUS.LOADING}
          >
            {status === STATUS.LOADING ? (
              <CircularProgress size="1.2rem" />
            ) : existingPrediction ? (
              "Update"
            ) : (
              "Save"
            )}
          </Button>
        </div>
      </Box>
    </Modal>
  );
};

export default ClubPredictionModal;
