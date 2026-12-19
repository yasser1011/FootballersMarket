import React, { useCallback, useEffect, useRef, useState } from "react";
import axios from "axios";
import { CircularProgress } from "@mui/material";
import { apiBaseUrl } from "../config/Config";
import { pointsBreakdown, signed } from "../worldcup/predictionPoints";
import { leagueName } from "../cardssection/ClubFixtures/leagues";
import "./PredictionHistory.css";

const PAGE_SIZE = 10;
const FETCH = { IDLE: "idle", LOADING: "loading", SUCCESS: "success", ERROR: "error" };

// which side the user picked, by team name (or Draw)
const pickLabel = (item) => {
  if (item.predictedWinnerTeamId == null) return "Draw";
  return item.predictedWinnerTeamId === item.home?.id
    ? item.home?.name
    : item.away?.name;
};

// one history entry in the shape the rows render (the world cup item's): a club item's score fields
// are named differently, and every round says its competition, since both kinds share one list
const toRow = (entry) => {
  if (entry.kind === "club") {
    const item = entry.club;
    return {
      ...item,
      key: `club-${item.fixtureId}`,
      round: [leagueName(item.leagueId), item.round].filter(Boolean).join(" · "),
      predictedHomeGoals: item.predictedHomeScore,
      predictedAwayGoals: item.predictedAwayScore,
    };
  }
  const item = entry.worldCup;
  return {
    ...item,
    key: `worldCup-${item.fixtureId}`,
    round: ["World Cup", item.round].filter(Boolean).join(" · "),
  };
};

// a user's settled predictions, club and world cup together, newest match first, in their own
// card. the card grows with the page: the first 10, then the next 10 each time its end comes into
// view
const UserPredictionHistory = ({ userId }) => {
  const [status, setStatus] = useState(FETCH.IDLE);
  const [rows, setRows] = useState([]);
  const [nextPage, setNextPage] = useState(0);
  const [hasNext, setHasNext] = useState(false);
  const [loadingMore, setLoadingMore] = useState(false);
  const [moreFailed, setMoreFailed] = useState(false);

  const sentinelRef = useRef(null);
  // the user a response belongs to: an answer for someone selected earlier is dropped
  const requestedFor = useRef(null);

  const fetchPage = useCallback(
    (page) =>
      axios.get(`${apiBaseUrl}/users/${userId}/prediction-history`, {
        params: { page, size: PAGE_SIZE },
      }),
    [userId],
  );

  // a new user: start again from his first page
  useEffect(() => {
    requestedFor.current = userId;
    setRows([]);
    setNextPage(0);
    setHasNext(false);
    setMoreFailed(false);
    setLoadingMore(false);
    if (!userId) {
      setStatus(FETCH.IDLE);
      return;
    }
    setStatus(FETCH.LOADING);
    fetchPage(0)
      .then((res) => {
        if (requestedFor.current !== userId) return;
        setRows((res.data.items || []).map(toRow));
        setHasNext(Boolean(res.data.hasNext));
        setNextPage(1);
        setStatus(FETCH.SUCCESS);
      })
      .catch(() => requestedFor.current === userId && setStatus(FETCH.ERROR));
  }, [userId, fetchPage]);

  const loadMore = useCallback(() => {
    if (loadingMore || !hasNext || status !== FETCH.SUCCESS) return;
    const forUser = userId;
    setLoadingMore(true);
    setMoreFailed(false);
    fetchPage(nextPage)
      .then((res) => {
        if (requestedFor.current !== forUser) return;
        setRows((current) => current.concat((res.data.items || []).map(toRow)));
        setHasNext(Boolean(res.data.hasNext));
        setNextPage((page) => page + 1);
      })
      .catch(() => requestedFor.current === forUser && setMoreFailed(true))
      .finally(() => requestedFor.current === forUser && setLoadingMore(false));
  }, [loadingMore, hasNext, status, userId, nextPage, fetchPage]);

  // the end of the list near the bottom of the window: the next page
  useEffect(() => {
    const sentinel = sentinelRef.current;
    if (!sentinel || !hasNext || moreFailed) return undefined;
    const observer = new IntersectionObserver(
      (entries) => entries[0].isIntersecting && loadMore(),
      { rootMargin: "200px" },
    );
    observer.observe(sentinel);
    return () => observer.disconnect();
  }, [hasNext, moreFailed, loadMore, rows.length]);

  let body;
  if (status === FETCH.LOADING || status === FETCH.IDLE) {
    body = (
      <div className="pred-history-center">
        <CircularProgress />
      </div>
    );
  } else if (status === FETCH.ERROR) {
    body = (
      <div className="pred-history-empty">
        Couldn't load predictions. Select the user again to retry
      </div>
    );
  } else if (rows.length === 0) {
    body = <div className="pred-history-empty">No finished-game predictions yet</div>;
  } else {
    body = (
      <div className="pred-history-list">
        {rows.map((item) => (
          <HistoryRow key={item.key} item={item} />
        ))}
        {hasNext && <div ref={sentinelRef} className="pred-history-sentinel" />}
        {loadingMore && (
          <div className="pred-history-more">
            <CircularProgress size={22} />
          </div>
        )}
        {moreFailed && (
          <div className="pred-history-more">
            <button type="button" className="pred-history-retry" onClick={loadMore}>
              Couldn't load more. Try again
            </button>
          </div>
        )}
      </div>
    );
  }

  return (
    <section className="user-card" aria-labelledby="user-predictions-title">
      <h3 className="user-card-title" id="user-predictions-title">Predictions</h3>
      {body}
    </section>
  );
};

const HistoryRow = ({ item }) => {
  const bd = pointsBreakdown(item);
  const up = bd != null && bd.total >= 0;
  return (
    <div className="pred-history-row">
      <div className="pred-history-round">{item.round}</div>

      {/* actual fixture result */}
      <div className="pred-history-match">
        <span className="pred-history-team">
          <img src={item.home?.logoUrl} width={20} height={20} alt="" />
          {item.home?.name}
        </span>
        <span className="pred-history-score">
          {item.homeGoals} - {item.awayGoals}
        </span>
        <span className="pred-history-team pred-history-team-right">
          {item.away?.name}
          <img src={item.away?.logoUrl} width={20} height={20} alt="" />
        </span>
      </div>

      {/* the user's prediction + points */}
      <div className="pred-history-bottom">
        <span className="pred-history-pick">
          Pick: <b>{pickLabel(item)}</b>
          {item.predictedHomeGoals != null &&
            ` (${item.predictedHomeGoals}-${item.predictedAwayGoals})`}
        </span>
        <span className="pred-history-points">
          {bd == null ? (
            <span className="pred-points-pending">—</span>
          ) : bd.hasParts ? (
            <>
              <span className="pred-part">
                <span className="pred-part-label">Result</span>
                <span className={bd.result >= 0 ? "pred-points-up" : "pred-points-down"}>
                  {signed(bd.result)}
                </span>
              </span>
              {bd.exact > 0 && (
                <span className="pred-part">
                  <span className="pred-part-label">Exact</span>
                  <span className="pred-points-up">{signed(bd.exact)}</span>
                </span>
              )}
              {bd.bonus > 0 && (
                <span className="pred-part">
                  <span className="pred-part-label">Bonus</span>
                  <span className="pred-points-up">{signed(bd.bonus)}</span>
                </span>
              )}
              <span className="pred-part pred-part-total">
                <span className="pred-part-label">Total</span>
                <span className={up ? "pred-points-up" : "pred-points-down"}>
                  {signed(bd.total)}
                </span>
              </span>
            </>
          ) : (
            <span className={up ? "pred-points-up" : "pred-points-down"}>
              {signed(bd.total)}
            </span>
          )}
        </span>
      </div>
    </div>
  );
};

export default UserPredictionHistory;
