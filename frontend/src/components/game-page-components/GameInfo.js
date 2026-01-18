import React, { useState, useRef, useEffect } from "react";
import { useNavigate } from "react-router-dom";
import {
  FaFire,
  FaRegHandshake,
  FaRobot,
  FaChessPawn,
  FaTimes
} from "react-icons/fa";
import "../component-styles/GameInfo.css";

const GAME_MODES = [
  { label: "Classic", value: "CLASSIC" },
  { label: "Rapid 10", value: "RAPID_10" },
  { label: "Blitz 3", value: "BLITZ_3" }
];

const GameInfo = ({ streak }) => {
  const navigate = useNavigate();

  const [selectedMode, setSelectedMode] = useState("CLASSIC");
  const [isSearching, setIsSearching] = useState(false);
  const [searchTime, setSearchTime] = useState(0);

  const pollingIntervalRef = useRef(null);
  const searchTimerRef = useRef(null);

  useEffect(() => {
    return () => {
      if (pollingIntervalRef.current) clearInterval(pollingIntervalRef.current);
      if (searchTimerRef.current) clearTimeout(searchTimerRef.current);
    };
  }, []);

  /* ================= CANCEL ================= */

  const cancelSearch = async () => {
    if (pollingIntervalRef.current) clearInterval(pollingIntervalRef.current);
    if (searchTimerRef.current) clearTimeout(searchTimerRef.current);

    pollingIntervalRef.current = null;
    searchTimerRef.current = null;

    try {
      await fetch(
        `http://localhost:8080/match/cancel?gameType=${selectedMode}`,
        {
          method: "POST",
          credentials: "include"
        }
      );
    } catch (e) {
      console.error("Cancel failed", e);
    }

    setIsSearching(false);
    setSearchTime(0);
  };

  /* ================= POLL ================= */

  const pollForMatch = () => {
    pollingIntervalRef.current = setInterval(async () => {
      setSearchTime(t => t + 1);

      try {
        const res = await fetch(
          `http://localhost:8080/match/check?gameType=${selectedMode}`,
          {
            method: "GET",
            credentials: "include"
          }
        );

        const result = await res.json();

        if (result > 0) {
          cancelSearch();
          navigate(`/game/${result}`);
        }
      } catch (e) {
        console.error("Polling error", e);
      }
    }, 1000);
  };

  /* ================= CREATE ================= */

  const createNewGame = async () => {
    if (isSearching) {
      cancelSearch();
      return;
    }

    setIsSearching(true);
    setSearchTime(0);

    try {
      const res = await fetch(
        `http://localhost:8080/match/create?gameType=${selectedMode}`,
        {
          method: "POST",
          credentials: "include"
        }
      );

      const matchId = await res.json();

      if (matchId === -1) {
        pollForMatch();
        searchTimerRef.current = setTimeout(() => {
          cancelSearch();
          alert("No opponent found. Try again.");
        }, 90000);
      } else if (matchId > 0) {
        setIsSearching(false);
        navigate(`/game/${matchId}`);
      } else {
        cancelSearch();
        alert("Failed to create match");
      }
    } catch (e) {
      console.error("Create match error", e);
      cancelSearch();
    }
  };

  /* ================= UI ================= */

  return (
    <div className="game-info">
      {/* STREAK */}
      <div className="streak">
        <FaFire size={30} />
        <div>
          <p>Streak</p>
          <h3>{streak} Days</h3>
        </div>
      </div>

      {/* MODE SELECTOR */}
      <div className="mode-selector">
        {GAME_MODES.map(mode => (
          <button
            key={mode.value}
            className={`mode-btn ${
              selectedMode === mode.value ? "active" : ""
            }`}
            onClick={() => setSelectedMode(mode.value)}
            disabled={isSearching}
          >
            {mode.label}
          </button>
        ))}
      </div>

      {/* ACTION BUTTONS */}
      <div className="buttons">
        <button className="button">
          <FaChessPawn size={20} />
          Play 1 | 1
        </button>

        <button
          className={`button ${isSearching ? "searching" : ""}`}
          onClick={createNewGame}
        >
          {isSearching ? (
            <>
              <FaTimes size={20} />
              Cancel ({searchTime}s)
            </>
          ) : (
            <>
              <FaChessPawn size={20} />
              New Game
            </>
          )}
        </button>

        <button className="button">
          <FaRobot size={20} />
          Play Bots
        </button>

        <button className="button">
          <FaRegHandshake size={20} />
          Play a Friend
        </button>
      </div>

      {/* SEARCHING */}
      {isSearching && (
        <div className="searching-indicator">
          <div className="spinner"></div>
          <p>
            Searching for opponent ({selectedMode})… {searchTime}s
          </p>
        </div>
      )}
    </div>
  );
};

export default GameInfo;
