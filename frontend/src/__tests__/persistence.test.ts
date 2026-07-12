import { describe, it, expect, beforeEach } from 'vitest';

// Extracted from GameContext - test localStorage persistence logic
const STORAGE_KEY = 'eucup_game_state';

interface Tournament {
  id: number;
  name: string;
  currentRound: string;
  status: string;
  transferWindowOpen: boolean;
}

interface Club {
  id: number;
  name: string;
  shortName: string;
  budget: number;
  userManaged: boolean;
}

function saveToStorage(tournament: Tournament | null, userClub: Club | null) {
  if (tournament && userClub) {
    localStorage.setItem(STORAGE_KEY, JSON.stringify({ tournament, userClub }));
  } else {
    localStorage.removeItem(STORAGE_KEY);
  }
}

function loadFromStorage(): { tournament: Tournament | null; userClub: Club | null } {
  try {
    const raw = localStorage.getItem(STORAGE_KEY);
    if (!raw) return { tournament: null, userClub: null };
    return JSON.parse(raw);
  } catch {
    return { tournament: null, userClub: null };
  }
}

// Mock localStorage
const localStorageMock = (() => {
  let store: Record<string, string> = {};
  return {
    getItem: (key: string) => store[key] ?? null,
    setItem: (key: string, value: string) => { store[key] = value; },
    removeItem: (key: string) => { delete store[key]; },
    clear: () => { store = {}; },
  };
})();
Object.defineProperty(globalThis, 'localStorage', { value: localStorageMock });

describe('Game state persistence', () => {
  beforeEach(() => {
    localStorage.clear();
  });

  it('saves tournament and club to localStorage', () => {
    const tournament: Tournament = { id: 1, name: 'EU Cup', currentRound: 'R32', status: 'IN_PROGRESS', transferWindowOpen: true };
    const club: Club = { id: 5, name: 'FC Test', shortName: 'TST', budget: 50000000, userManaged: true };

    saveToStorage(tournament, club);

    const loaded = loadFromStorage();
    expect(loaded.tournament).toEqual(tournament);
    expect(loaded.userClub).toEqual(club);
  });

  it('returns null when nothing stored', () => {
    const loaded = loadFromStorage();
    expect(loaded.tournament).toBeNull();
    expect(loaded.userClub).toBeNull();
  });

  it('removes data when reset (null values)', () => {
    const tournament: Tournament = { id: 1, name: 'EU Cup', currentRound: 'R32', status: 'IN_PROGRESS', transferWindowOpen: true };
    const club: Club = { id: 5, name: 'FC Test', shortName: 'TST', budget: 50000000, userManaged: true };

    saveToStorage(tournament, club);
    saveToStorage(null, null);

    const loaded = loadFromStorage();
    expect(loaded.tournament).toBeNull();
    expect(loaded.userClub).toBeNull();
  });

  it('handles corrupted localStorage gracefully', () => {
    localStorage.setItem(STORAGE_KEY, 'not valid json{{{');
    const loaded = loadFromStorage();
    expect(loaded.tournament).toBeNull();
    expect(loaded.userClub).toBeNull();
  });

  it('preserves updated budget after transfer', () => {
    const tournament: Tournament = { id: 1, name: 'EU Cup', currentRound: 'R16', status: 'IN_PROGRESS', transferWindowOpen: true };
    const club: Club = { id: 5, name: 'FC Test', shortName: 'TST', budget: 50000000, userManaged: true };

    saveToStorage(tournament, club);

    // Simulate buying a player
    const updatedClub = { ...club, budget: 45000000 };
    saveToStorage(tournament, updatedClub);

    const loaded = loadFromStorage();
    expect(loaded.userClub?.budget).toBe(45000000);
  });

  it('preserves round advancement', () => {
    const tournament: Tournament = { id: 1, name: 'EU Cup', currentRound: 'R32', status: 'IN_PROGRESS', transferWindowOpen: true };
    const club: Club = { id: 5, name: 'FC Test', shortName: 'TST', budget: 50000000, userManaged: true };

    saveToStorage(tournament, club);

    // Simulate round advance
    const advanced = { ...tournament, currentRound: 'R16', transferWindowOpen: true };
    saveToStorage(advanced, club);

    const loaded = loadFromStorage();
    expect(loaded.tournament?.currentRound).toBe('R16');
  });
});
