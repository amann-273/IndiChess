import React, { useState, useEffect, useRef } from "react";
import BoardLayout from "./BoardLayout";
import GamePlayControlContainer from "./GamePlayControlContainer";

const GameContainer = ({
  matchId,
  stompClient,
  isConnected,
  playerColor,
  initialGameData
}) => {
  const [moves, setMoves] = useState([]);
  const [isMyTurn, setIsMyTurn] = useState(playerColor === "white");
  const [gameStatus, setGameStatus] = useState(
    initialGameData?.status || "Game started"
  );

  // ⏱ CLOCKS
  const [whiteTimeMs, setWhiteTimeMs] = useState(
    initialGameData?.whiteTimeMs ?? 0
  );
  const [blackTimeMs, setBlackTimeMs] = useState(
    initialGameData?.blackTimeMs ?? 0
  );

  const [opponentMove, setOpponentMove] = useState(null);
  const moveSubscriptionRef = useRef(null);
  const stateSubscriptionRef = useRef(null);

  /* ===================== SOCKET LISTENERS ===================== */

  useEffect(() => {
    if (!stompClient || !isConnected) return;

    // MOVES
    moveSubscriptionRef.current = stompClient.subscribe(
      `/topic/moves/${matchId}`,
      message => {
        try {
          const moveData = JSON.parse(message.body);
          console.log("♟ Move received:", moveData);

          // ⏱ update clocks from server (SOURCE OF TRUTH)
          if (typeof moveData.whiteTimeMs === "number") {
            setWhiteTimeMs(moveData.whiteTimeMs);
          }
          if (typeof moveData.blackTimeMs === "number") {
            setBlackTimeMs(moveData.blackTimeMs);
          }

          // OPPONENT MOVE ONLY
          if (moveData.playerColor !== playerColor) {
            setOpponentMove(moveData);
            setIsMyTurn(true);
            setGameStatus("Your turn!");

            if (moveData.move) {
              addMove(moveData.move);
            }
          }
        } catch (err) {
          console.error("Move parse error:", err);
        }
      }
    );

    // GAME STATE
    stateSubscriptionRef.current = stompClient.subscribe(
      `/topic/game-state/${matchId}`,
      message => {
        try {
          const state = JSON.parse(message.body);

          if (state.isWhiteTurn !== undefined) {
            const myTurn =
              playerColor === "white"
                ? state.isWhiteTurn
                : !state.isWhiteTurn;
            setIsMyTurn(myTurn);
          }

          if (state.status) setGameStatus(state.status);
        } catch (err) {
          console.error("State parse error:", err);
        }
      }
    );

    return () => {
      moveSubscriptionRef.current?.unsubscribe();
      stateSubscriptionRef.current?.unsubscribe();
    };
  }, [stompClient, isConnected, matchId, playerColor]);

  /* ===================== MOVE HISTORY ===================== */

  const addMove = move => {
    if (move.piece !== move.piece.toLowerCase()) {
      setMoves(m => [
        ...m,
        {
          moveToWhite: move.moveTo,
          fen: move.fen
        }
      ]);
    } else {
      setMoves(prev => {
        if (!prev.length) return prev;
        const updated = [...prev];
        updated[updated.length - 1] = {
          ...updated[updated.length - 1],
          moveToBlack: move.moveTo,
          fen: move.fen
        };
        return updated;
      });
    }
  };

  /* ===================== SEND MOVE ===================== */

  const sendMove = moveData => {
    if (!stompClient || !isConnected) return false;
    if (!isMyTurn) return false;

    stompClient.publish({
      destination: `/app/game/${matchId}/move`,
      body: JSON.stringify({
        ...moveData,
        playerColor,
        matchId,
        timestamp: new Date().toISOString()
      })
    });

    setIsMyTurn(false);
    setGameStatus("Waiting for opponent…");
    return true;
  };

  /* ===================== ACTIONS ===================== */

  const handleGameAction = action => {
    stompClient.publish({
      destination: `/app/game/${matchId}/${action}`,
      body: JSON.stringify({
        playerColor,
        matchId,
        timestamp: new Date().toISOString()
      })
    });
  };

  /* ===================== UI ===================== */

  return (
    <div className="game-container">
      {/* STATUS BAR */}
      <div className="game-status-bar">
        <span>{isConnected ? "🟢 Connected" : "🔴 Disconnected"}</span>
        <span>Playing as: {playerColor}</span>
        <span>{gameStatus}</span>
        <span>{isMyTurn ? "✓ Your turn" : "⏳ Opponent's turn"}</span>
      </div>

      {/* CLOCKS (READY FOR UI) */}
      <div className="clock-bar">
        <span>White: {Math.ceil(whiteTimeMs / 1000)}s</span>
        <span>Black: {Math.ceil(blackTimeMs / 1000)}s</span>
      </div>

      <BoardLayout
        addMove={addMove}
        sendMove={sendMove}
        opponentMove={opponentMove}
        playerColor={playerColor}
        isMyTurn={isMyTurn}
        matchId={matchId}
        isConnected={isConnected}
      />

      <GamePlayControlContainer
        moves={moves}
        matchId={matchId}
        stompClient={stompClient}
        isConnected={isConnected}
        playerColor={playerColor}
      />
    </div>
  );
};

export default GameContainer;
