const GAME_MODES = [
  { label: "Classic", value: "CLASSIC" },
  { label: "Rapid (10 min)", value: "RAPID_10" },
  { label: "Blitz (3 min)", value: "BLITZ_3" }
];

export default function GameModeSelector({ onSelect }) {
  return (
    <div>
      {GAME_MODES.map(mode => (
        <button key={mode.value} onClick={() => onSelect(mode.value)}>
          {mode.label}
        </button>
      ))}
    </div>
  );
}
