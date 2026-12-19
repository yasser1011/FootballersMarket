import React from "react";
import { CircularProgress } from "@mui/material";
import { useNavigate } from "react-router-dom";
import "./PredictionHistory.css";

export const SQUAD_FETCH = { LOADING: "loading", SUCCESS: "success", ERROR: "error" };

// +120 green with an up arrow, -40 red with a down arrow, 0 plain
export const Profit = ({ value, className = "squad-profit" }) => {
  if (value == null) return <span className={className}>—</span>;
  if (value === 0) return <span className={className}>0</span>;
  const up = value > 0;
  return (
    <span className={`${className} ${up ? "pred-points-up" : "pred-points-down"}`}>
      <span aria-hidden="true">{up ? "▲" : "▼"}</span>
      <span className="visually-hidden">{up ? "up " : "down "}</span>
      {up ? `+${value.toLocaleString()}` : value.toLocaleString()}
    </span>
  );
};

// a user's squad: each player's price now and how much the owner is up or down on him (what he
// paid stays private). a row opens the player's page. the profile fetches it, for its summary too
const UserSquad = ({ players, status }) => {
  const navigate = useNavigate();

  let body;
  if (status === SQUAD_FETCH.LOADING) {
    body = (
      <div className="pred-history-center">
        <CircularProgress />
      </div>
    );
  } else if (status === SQUAD_FETCH.ERROR) {
    body = (
      <div className="pred-history-empty">
        Couldn't load the squad. Select the user again to retry
      </div>
    );
  } else if (players.length === 0) {
    body = <div className="pred-history-empty">No players in this squad yet</div>;
  } else {
    body = (
      <div className="squad-list">
        <div className="squad-row squad-head">
          <span>Player</span>
          <span className="squad-num">Price</span>
          <span className="squad-num">Profit</span>
        </div>
        {players.map((player) => (
          <button
            type="button"
            key={player.playerId}
            className="squad-row squad-player"
            onClick={() => navigate(`/players/${player.externalId}`)}
          >
            <span className="squad-who">
              <img className="squad-photo" src={player.photoUrl} width={32} height={32} alt="" />
              <span className="squad-names">
                <span className="squad-name">{player.name}</span>
                <span className="squad-club">
                  {player.clubPhotoUrl && (
                    <img src={player.clubPhotoUrl} width={14} height={14} alt="" />
                  )}
                  {player.club}
                </span>
              </span>
            </span>
            <span className="squad-num squad-price">{player.price?.toLocaleString()}</span>
            <span className="squad-num">
              <Profit value={player.profit} />
            </span>
          </button>
        ))}
      </div>
    );
  }

  return (
    <section className="user-card" aria-labelledby="user-squad-title">
      <h3 className="user-card-title" id="user-squad-title">Squad</h3>
      {body}
    </section>
  );
};

export default UserSquad;
