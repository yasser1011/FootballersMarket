import React, { useContext, useEffect, useRef, useState } from "react";
import Box from "@mui/material/Box";
import Card from "@mui/material/Card";
import { CircularProgress } from "@mui/material";
import ChevronLeftRoundedIcon from "@mui/icons-material/ChevronLeftRounded";
import ChevronRightRoundedIcon from "@mui/icons-material/ChevronRightRounded";
import axios from "axios";
import { apiBaseUrl } from "../../config/Config";
import { UserContext } from "../../Context/UserContext";
import AuthModal from "../../auth/AuthModal";
import { signed } from "../../worldcup/predictionPoints";
import { leagueName } from "./leagues";
import ClubPredictionModal from "./ClubPredictionModal";
import "./ClubFixtures.css";

const authModalTypes = { SIGNIN: "SIGNIN", SIGNUP: "SIGNUP" };

// club mode header card: the predictable (important) league and CL fixtures one day at a time --
// yesterday's results to the left, tomorrow's matches to the right, switched with the arrows or a
// swipe -- each day's list laid out like a football app's: the two teams stacked, the time (or Live /
// FT) on the left with the league as a small tag, and a right-hand slot that always says what to do or
// what happened: Predict, your pick, or the points it paid. a busy day scrolls down
const FETCH_STATUS = { LOADING: "loading", SUCCESS: "success", ERROR: "error" };
const FINISHED_STATUSES = ["FT", "AET", "PEN"];
const cardStyle = { borderRadius: "10px", width: "25rem", height: "18rem" };
// the pages, by days from today: discovery stores today's and tomorrow's fixtures, and the api keeps
// yesterday's for their results
const DAYS = [-1, 0, 1];
const DAY_NAMES = { "-1": "Yesterday", 0: "Today", 1: "Tomorrow" };
// a horizontal drag this long (px) on a touch screen turns the page
const SWIPE_DISTANCE = 50;

const isFinished = (f) => FINISHED_STATUSES.includes(f.status);
const isUpcoming = (f) => !isFinished(f) && new Date(f.date).getTime() > Date.now();

const kickoffTime = (dateStr) =>
  new Date(dateStr).toLocaleTimeString([], { hour: "2-digit", minute: "2-digit", hour12: false });

// the calendar day `offset` days from today, in the viewer's time zone
const dayFromToday = (offset) => {
  const day = new Date();
  day.setDate(day.getDate() + offset);
  return day;
};
const sameDay = (dateStr, day) => new Date(dateStr).toDateString() === day.toDateString();

// what the user picked, short enough for the slot: the score when given, else Draw or the team
const pickText = (prediction, fixture) => {
  if (prediction.homeScore != null) return `${prediction.homeScore} – ${prediction.awayScore}`;
  if (prediction.winnerTeamId == null) return "Draw";
  return prediction.winnerTeamId === fixture.home?.id ? fixture.home?.name : fixture.away?.name;
};

const ClubFixturesCard = () => {
  const { userData } = useContext(UserContext);

  const [fetchStatus, setFetchStatus] = useState(FETCH_STATUS.LOADING);
  const [fixtures, setFixtures] = useState([]);
  const [predictionsByFixture, setPredictionsByFixture] = useState({});
  const [modalFixture, setModalFixture] = useState(null);
  // the day shown, in days from today; null until the viewer turns a page (see shownDay below)
  const [chosenDay, setChosenDay] = useState(null);
  const touchStartX = useRef(null);

  const [authModalOpen, setAuthModalOpen] = useState(false);
  const [authModalType, setAuthModalType] = useState(null);
  const openSignin = () => {
    setAuthModalType(authModalTypes.SIGNIN);
    setAuthModalOpen(true);
  };

  const fetchFixtures = async () => {
    setFetchStatus(FETCH_STATUS.LOADING);
    try {
      const res = await axios.get(`${apiBaseUrl}/fixtures/upcoming`);
      setFixtures(res.data || []);
      setFetchStatus(FETCH_STATUS.SUCCESS);
    } catch (error) {
      setFetchStatus(FETCH_STATUS.ERROR);
    }
  };

  const fetchMyPredictions = async () => {
    if (!userData.user) {
      setPredictionsByFixture({});
      return;
    }
    try {
      const res = await axios.get(`${apiBaseUrl}/predictions/mine`, {
        headers: { Authorization: userData.token },
      });
      const map = {};
      (res.data || []).forEach((p) => {
        map[p.fixtureId] = p;
      });
      setPredictionsByFixture(map);
    } catch (error) {
      setPredictionsByFixture({});
    }
  };

  useEffect(() => {
    fetchFixtures();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  useEffect(() => {
    fetchMyPredictions();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [userData.token]);

  const openFixture = (fixture) => {
    if (!isUpcoming(fixture)) return; // predictions close at kickoff
    if (!userData.user) return openSignin();
    setModalFixture(fixture);
  };

  // each page's fixtures (the api sends them earliest first)
  const fixturesOn = (offset) => fixtures.filter((f) => sameDay(f.date, dayFromToday(offset)));
  // opens on today; on a day with no big matches today but some tomorrow, on tomorrow, so the card
  // does not start empty. once the viewer turns a page, their choice stays
  const shownDay =
    chosenDay != null
      ? chosenDay
      : fixturesOn(0).length === 0 && fixturesOn(1).length > 0
        ? 1
        : 0;
  const dayFixtures = fixturesOn(shownDay);
  const goTo = (offset) => {
    if (DAYS.includes(offset)) setChosenDay(offset);
  };
  const onTouchStart = (e) => {
    touchStartX.current = e.touches[0].clientX;
  };
  const onTouchEnd = (e) => {
    if (touchStartX.current == null) return;
    const dx = e.changedTouches[0].clientX - touchStartX.current;
    touchStartX.current = null;
    if (dx <= -SWIPE_DISTANCE) goTo(shownDay + 1); // swipe left: the next day
    else if (dx >= SWIPE_DISTANCE) goTo(shownDay - 1); // swipe right: the day before
  };

  const open = fixtures.filter(isUpcoming);
  const pickedCount = open.filter((f) => predictionsByFixture[f.id]).length;

  // left column: kickoff time, Live, or FT, with the league underneath
  const timeCell = (fixture) => {
    let when;
    if (isFinished(fixture)) when = <span className="club-fixture-ft">FT</span>;
    else if (!isUpcoming(fixture)) when = <span className="club-fixture-live">Live</span>;
    else when = <span className="club-fixture-time">{kickoffTime(fixture.date)}</span>;
    return (
      <div className="club-fixture-when">
        {when}
        <span className="club-fixture-league">{leagueName(fixture.leagueId)}</span>
      </div>
    );
  };

  // right slot: always what to do or what happened
  const slotCell = (fixture) => {
    const prediction = predictionsByFixture[fixture.id];
    if (isUpcoming(fixture)) {
      if (!prediction) {
        return (
          <button
            type="button"
            className="club-fixture-predict"
            onClick={(e) => {
              e.stopPropagation();
              openFixture(fixture);
            }}
          >
            Predict
          </button>
        );
      }
      return (
        <button
          type="button"
          className="club-fixture-pick"
          title="Change your pick"
          onClick={(e) => {
            e.stopPropagation();
            openFixture(fixture);
          }}
        >
          <span className="club-fixture-pick-value">{pickText(prediction, fixture)}</span>
          <span className="club-fixture-pick-label">your pick</span>
        </button>
      );
    }
    if (prediction?.settled && prediction.awardedPoints != null) {
      return (
        <span
          className={`club-fixture-points ${
            prediction.awardedPoints >= 0 ? "club-fixture-points-up" : "club-fixture-points-down"
          }`}
        >
          {signed(prediction.awardedPoints)}
        </span>
      );
    }
    if (prediction) {
      return (
        <span className="club-fixture-pick club-fixture-pick-locked">
          <span className="club-fixture-pick-value">{pickText(prediction, fixture)}</span>
          <span className="club-fixture-pick-label">
            {isFinished(fixture) ? "awaiting points" : "your pick"}
          </span>
        </span>
      );
    }
    return <span className="club-fixture-nopick">No pick</span>;
  };

  const teamLine = (team, goals, showGoals) => (
    <span className="club-fixture-team">
      <img src={team?.logoUrl} width={16} height={16} alt="" />
      <span className="club-fixture-name">{team?.name}</span>
      {showGoals && <span className="club-fixture-goals">{goals ?? "-"}</span>}
    </span>
  );

  let body;
  if (fetchStatus === FETCH_STATUS.LOADING) {
    body = (
      <div className="club-fixtures-center">
        <CircularProgress size="1.6rem" />
      </div>
    );
  } else if (fetchStatus === FETCH_STATUS.ERROR) {
    body = <div className="club-fixtures-center">Matches couldn't load. Refresh to try again.</div>;
  } else {
    const shownDate = dayFromToday(shownDay).toLocaleDateString([], {
      weekday: "short",
      day: "numeric",
      month: "short",
    });
    const dayBar = (
      <div className="club-fixtures-daybar">
        <button
          type="button"
          className="club-fixtures-arrow"
          aria-label="The day before"
          disabled={shownDay === DAYS[0]}
          onClick={() => goTo(shownDay - 1)}
        >
          <ChevronLeftRoundedIcon fontSize="small" />
        </button>
        <div className="club-fixtures-dayname" aria-live="polite">
          <span className="club-fixtures-dayname-main">{DAY_NAMES[shownDay]}</span>
          <span className="club-fixtures-dayname-date">{shownDate}</span>
          <span className="club-fixtures-dots" aria-hidden="true">
            {DAYS.map((d) => (
              <span key={d} className={`club-fixtures-dot${d === shownDay ? " club-fixtures-dot-on" : ""}`}></span>
            ))}
          </span>
        </div>
        <button
          type="button"
          className="club-fixtures-arrow"
          aria-label="The next day"
          disabled={shownDay === DAYS[DAYS.length - 1]}
          onClick={() => goTo(shownDay + 1)}
        >
          <ChevronRightRoundedIcon fontSize="small" />
        </button>
      </div>
    );

    let list;
    if (dayFixtures.length === 0) {
      list = (
        <div className="club-fixtures-center club-fixtures-empty">
          <span>No big matches {DAY_NAMES[shownDay].toLowerCase()}.</span>
        </div>
      );
    } else {
      list = (
        <>
          <div className="club-fixtures-list">
            {dayFixtures.map((fixture) => {
              // finished only: a live match has no score of ours yet (the poll fetches it after
              // the match), and dashes would read as a broken score
              const showGoals = isFinished(fixture);
              return (
                <div
                  key={fixture.id}
                  className={`club-fixture-row${isUpcoming(fixture) ? " club-fixture-row-open" : ""}`}
                  onClick={() => openFixture(fixture)}
                >
                  {timeCell(fixture)}
                  <div className="club-fixture-teams">
                    {teamLine(fixture.home, fixture.homeGoals, showGoals)}
                    {teamLine(fixture.away, fixture.awayGoals, showGoals)}
                  </div>
                  <div className="club-fixture-slot">{slotCell(fixture)}</div>
                </div>
              );
            })}
          </div>
          {/* there may be more below */}
          <div className="club-fixtures-fade" aria-hidden="true"></div>
        </>
      );
    }

    body = (
      <div className="club-fixtures-pages" onTouchStart={onTouchStart} onTouchEnd={onTouchEnd}>
        {dayBar}
        {list}
      </div>
    );
  }

  return (
    <Box sx={{ minWidth: 275 }}>
      <Card style={{ ...cardStyle, position: "relative" }} variant="outlined">
        <div className="title-style club-fixtures-title">
          <span>Predict Matches</span>
          {userData.user && open.length > 0 && (
            <span className="club-fixtures-progress">
              {pickedCount} of {open.length} picked
            </span>
          )}
        </div>
        {body}
      </Card>

      {modalFixture && (
        <ClubPredictionModal
          fixture={modalFixture}
          existingPrediction={predictionsByFixture[modalFixture.id]}
          onClose={() => setModalFixture(null)}
          onSaved={() => {
            setModalFixture(null);
            fetchMyPredictions();
          }}
        />
      )}
      {authModalOpen && (
        <AuthModal
          authModalOpen={authModalOpen}
          setAuthModalOpen={setAuthModalOpen}
          authModalTypes={authModalTypes}
          authModalType={authModalType}
          setAuthModalType={setAuthModalType}
        />
      )}
    </Box>
  );
};

export default ClubFixturesCard;
