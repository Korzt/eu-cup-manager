import { createContext, useContext, useState, useEffect, ReactNode } from 'react';
import { Tournament, Club } from '@/types';

interface GameState {
  tournament: Tournament | null;
  userClub: Club | null;
  setTournament: (t: Tournament | null) => void;
  setUserClub: (c: Club | null) => void;
  reset: () => void;
}

const STORAGE_KEY = 'eucup_game_state';

function loadFromStorage(): { tournament: Tournament | null; userClub: Club | null } {
  try {
    const raw = localStorage.getItem(STORAGE_KEY);
    if (!raw) return { tournament: null, userClub: null };
    return JSON.parse(raw);
  } catch {
    return { tournament: null, userClub: null };
  }
}

function saveToStorage(tournament: Tournament | null, userClub: Club | null) {
  if (tournament && userClub) {
    localStorage.setItem(STORAGE_KEY, JSON.stringify({ tournament, userClub }));
  } else {
    localStorage.removeItem(STORAGE_KEY);
  }
}

const GameContext = createContext<GameState | undefined>(undefined);

export function GameProvider({ children }: { children: ReactNode }) {
  const stored = loadFromStorage();
  const [tournament, setTournamentState] = useState<Tournament | null>(stored.tournament);
  const [userClub, setUserClubState] = useState<Club | null>(stored.userClub);

  const setTournament = (t: Tournament | null) => {
    setTournamentState(t);
    saveToStorage(t, userClub);
  };

  const setUserClub = (c: Club | null) => {
    setUserClubState(c);
    saveToStorage(tournament, c);
  };

  // Keep storage in sync when both change
  useEffect(() => {
    saveToStorage(tournament, userClub);
  }, [tournament, userClub]);

  const reset = () => {
    setTournamentState(null);
    setUserClubState(null);
    localStorage.removeItem(STORAGE_KEY);
  };

  return (
    <GameContext.Provider value={{ tournament, userClub, setTournament, setUserClub, reset }}>
      {children}
    </GameContext.Provider>
  );
}

export function useGame() {
  const context = useContext(GameContext);
  if (!context) throw new Error('useGame must be used within GameProvider');
  return context;
}
