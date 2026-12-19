import React, { useState } from "react";
import "../App.css";
import "./PredictionHistory.css";
import {
  Paper,
  Table,
  TableContainer,
  TableHead,
  TableRow,
} from "@mui/material";
import { useSearchParams } from "react-router-dom";
import { StyledTableCell } from "../home/Home";
import UserRankingTableBody from "./UserRankingTableBody";
import UserProfile from "./UserProfile";

const AllUserRankings = () => {
  const [searchParams, setSearchParams] = useSearchParams();
  // selection can arrive via ?userId= (e.g. clicking a user in the Top Users home card)
  // score and rank fill in once the rankings have loaded
  const [selected, setSelected] = useState({
    userId: searchParams.get("userId") || "",
    username: "",
    points: null,
    rank: null,
  });

  const onSelectUser = (user) => {
    setSelected({
      userId: String(user.userId),
      username: user.username,
      points: user.points,
      rank: user.rank,
    });
    setSearchParams({ userId: String(user.userId) }); // shareable + survives refresh
  };

  return (
    <div className="rankings-page">
      <div className="rankings-list">
        <TableContainer style={{ minHeight: "10rem" }} component={Paper}>
          <Table>
            <colgroup>
              <col style={{ width: "10%" }} />
              <col />
              <col />
            </colgroup>
            <TableHead>
              <TableRow>
                <StyledTableCell># </StyledTableCell>
                <StyledTableCell>User</StyledTableCell>
                <StyledTableCell>Score</StyledTableCell>
              </TableRow>
            </TableHead>
            <UserRankingTableBody
              selectedUserId={selected.userId}
              onSelectUser={onSelectUser}
            />
          </Table>
        </TableContainer>
      </div>

      {/* the selected user: who he is, his squad, then his predictions down the page */}
      <div className="rankings-side">
        <UserProfile user={selected} />
      </div>
    </div>
  );
};

export default AllUserRankings;
