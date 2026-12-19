import React, { useEffect, useRef, useState } from "react";
import axios from "axios";
import { apiBaseUrl } from "../config/Config";
import UserSquad, { Profit, SQUAD_FETCH } from "./UserSquad";
import UserPredictionHistory from "./UserPredictionHistory";
import "./PredictionHistory.css";

// a user as the rankings show him, in three cards: his score and what it is made of, his squad,
// his predictions. user: { userId, username, points (the ranking score), rank }
const UserProfile = ({ user }) => {
  const userId = user?.userId;
  const [squad, setSquad] = useState([]);
  const [squadStatus, setSquadStatus] = useState(SQUAD_FETCH.LOADING);
  const requestedFor = useRef(null);

  useEffect(() => {
    requestedFor.current = userId;
    setSquad([]);
    if (!userId) return;
    setSquadStatus(SQUAD_FETCH.LOADING);
    axios
      .get(`${apiBaseUrl}/users/${userId}/squad`)
      .then((res) => {
        if (requestedFor.current !== userId) return;
        setSquad(res.data || []);
        setSquadStatus(SQUAD_FETCH.SUCCESS);
      })
      .catch(() => requestedFor.current === userId && setSquadStatus(SQUAD_FETCH.ERROR));
  }, [userId]);

  if (!userId) {
    return (
      <div className="user-card">
        <div className="pred-history-empty">
          Select a user to see their squad and predictions
        </div>
      </div>
    );
  }

  // the ranking score is points held + the squad at today's prices (the prices the squad shows),
  // so the points held are the rest
  const squadLoaded = squadStatus === SQUAD_FETCH.SUCCESS;
  const squadValue = squad.reduce((sum, player) => sum + (player.price || 0), 0);
  const squadProfit = squad.reduce((sum, player) => sum + (player.profit || 0), 0);
  const score = user.points;
  const held = score != null && squadLoaded ? score - squadValue : null;

  return (
    <>
      <header className="user-header" aria-label={`${user.username || "User"}'s summary`}>
        <div className="user-header-top">
          <h2 className="user-header-name">{user.username || "User"}</h2>
          {score != null && (
            <div className="user-header-score">
              {user.rank && <span className="user-header-rank">#{user.rank}</span>}
              <span className="user-header-total">{score.toLocaleString()}</span>
            </div>
          )}
        </div>
        <div className="user-header-bottom">
          {held != null ? (
            <span>
              <strong>{held.toLocaleString()}</strong> points + <strong>{squadValue.toLocaleString()}</strong> squad
            </span>
          ) : (
            <span />
          )}
          {squadLoaded && squad.length > 0 && (
            <span className="user-header-profit">
              Squad <Profit value={squadProfit} className="user-header-profit-value" />
            </span>
          )}
        </div>
      </header>

      <UserSquad players={squad} status={squadStatus} />
      <UserPredictionHistory userId={userId} />
    </>
  );
};

export default UserProfile;
