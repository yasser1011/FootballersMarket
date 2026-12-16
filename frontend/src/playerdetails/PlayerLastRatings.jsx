import React from "react";
import "./PlayerLastRatings.css";
import { Box, Card, CircularProgress } from "@mui/material";

// the last 5 ratings come with the player's details (PlayerDetailsInfo fetches them)
const PlayerLastRatings = ({ FETCH_STATUS, fetchStatus, playerLastRatings }) => {
  // 365 can send a match with no opponent name, or a rating it could not read
  const shortTeamName = (name) => (name ? name.split(" ")[0].substring(0, 3) : "");
  const rated = (playerLastRatings || []).filter((match) => match.rating != null);

  if (fetchStatus === FETCH_STATUS.LOADING) {
    return (
      <div>
        <Box>
          <Card
            style={{ width: "25rem", height: "25rem", borderRadius: "17px" }}
            variant="outlined"
          >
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
          <Card
            style={{ width: "25rem", height: "25rem", borderRadius: "17px" }}
            variant="outlined"
          >
            Error Please Try again later
          </Card>
        </Box>
      </div>
    );
  }

  return (
    playerLastRatings && (
      <Box>
        <Card
          style={{ width: "25rem", height: "25rem", borderRadius: "17px" }}
          variant="outlined"
        >
          <div className="title-style">Latest Ratings</div>
          <div style={{ marginTop: "24px", padding: "0 6px" }}>
            <div className="player-latest-avg-rating-wrapper">
              <div className="player-latest-avg-rating-title">
                Average Rating
              </div>
              <div className="rating-item-number-style">
                {rated.length > 0 &&
                  (
                    rated.reduce((a, b) => a + b.rating, 0) / rated.length
                  ).toFixed(2)}
              </div>
            </div>
            <div className="vertical-line-horizontal-wrapper">
              <div className="vertical-line-horizontal"></div>
              <div className="ratings-container">
                {playerLastRatings.map((rating, idx) => {
                  return (
                    <div key={idx} className="ratings-item">
                      <div className="rating-item-number-style">
                        {rating.rating ?? "–"}
                      </div>
                      <img
                        src={rating.opponentTeamPhotoUrl}
                        width={30}
                        height={30}
                        style={{ borderRadius: "50%" }}
                        alt=""
                      />
                      <div>{shortTeamName(rating.opponentTeamName)}</div>
                      <div className="rating-item-date-style">
                        {new Date(rating.startDate).toLocaleString("en-us", {
                          day: "numeric",
                          month: "short",
                        })}
                      </div>
                    </div>
                  );
                })}
              </div>
            </div>
          </div>
        </Card>
      </Box>
    )
  );
};

export default PlayerLastRatings;
