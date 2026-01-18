import React, { useState } from "react";

const GAME_MODES = [
  { label: "Classic", value: "CLASSIC" },
  { label: "Rapid (10 min)", value: "RAPID_10" },
  { label: "Blitz (3 min)", value: "BLITZ_3" }
];

const NewGame = () => {
  const [selectedMode, setSelectedMode] = useState("CLASSIC");
  const [loading, setLoading] = useState(false);

  const startNewGame = async () => {
    try {
      setLoading(true);

      const res = await fetch(
        `/api/match/create?gameType=${selectedMode}`,
        {
          method: "POST",
          credentials: "include"
        }
      );

      const matchId = await res.json();

      if (matchId === -1) {
        alert("Waiting for opponent...");
      } else {
        window.location.href = `/game/${matchId}`;
      }
    } catch (err) {
      console.error(err);
      alert("Failed to start game");
    } finally {
      setLoading(false);
    }
  };

  return (
    <div style={{ padding: "20px" }}>
      <h2>New Game</h2>

      {/* GAME MODE SELECTION */}
      <div style={{ marginBottom: "15px" }}>
        <h4>Select Game Mode</h4>
        {GAME_MODES.map(mode => (
          <button
            key={mode.value}
            onClick={() => setSelectedMode(mode.value)}
            style={{
              marginRight: "10px",
              padding: "8px 12px",
              backgroundColor:
                selectedMode === mode.value ? "#2563eb" : "#e5e7eb",
              color:
                selectedMode === mode.value ? "#fff" : "#000",
              border: "none",
              borderRadius: "6px",
              cursor: "pointer"
            }}
          >
            {mode.label}
          </button>
        ))}
      </div>

      {/* ACTION BUTTONS */}
      <div>
        <button onClick={startNewGame} disabled={loading}>
          {loading ? "Starting..." : "Start New Game"}
        </button>

        <button disabled>Play a Friend</button>
        <button disabled>Custom Challenge</button>
        <button disabled>Tournaments</button>
      </div>
    </div>
  );
};

export default NewGame;
