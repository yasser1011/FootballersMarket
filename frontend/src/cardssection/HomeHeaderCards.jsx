import React from "react";
import "./CardsSection.css";
import FeaturedPlayers from "./FeaturedPlayers/FeaturedPlayers";
import UsersRanking from "./UsersRanking/UsersRanking";
import MySquad from "./MySquad/MySquad";
import WorldCupFixturesCard from "../worldcup/WorldCupFixturesCard";
import ClubFixturesCard from "./ClubFixtures/ClubFixturesCard";

const HomeHeaderCards = ({ worldCup = false }) => {
  return (
    <div className="cards-container-wrapper">
      <div className="cards-container">
        {/* the predictable matches of each mode: world cup fixtures, or the big league and CL
            fixtures. (club mode used to show 365's featured game here -- FeaturedGame, kept) */}
        {worldCup ? <WorldCupFixturesCard /> : <ClubFixturesCard />}
        <FeaturedPlayers worldCup={worldCup} />
        <MySquad />
        <UsersRanking worldCup={worldCup} />
      </div>
    </div>
  );
};

export default HomeHeaderCards;
