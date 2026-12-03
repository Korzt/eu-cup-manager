const BASE_URL = '/api';

async function request<T>(path: string, options?: RequestInit): Promise<T> {
  const response = await fetch(`${BASE_URL}${path}`, {
    headers: { 'Content-Type': 'application/json' },
    ...options,
  });

  if (!response.ok) {
    const error = await response.json().catch(() => ({ message: 'Request failed' }));
    throw new Error(error.message || `HTTP ${response.status}`);
  }

  return response.json();
}

export const api = {
  // Tournament
  createTournament: (name: string, userClubIndex: number) =>
    request('/tournaments', {
      method: 'POST',
      body: JSON.stringify({ name, userClubIndex }),
    }),
  getTournament: (id: number) => request(`/tournaments/${id}`),
  getBracket: (id: number) => request(`/tournaments/${id}/bracket`),
  advanceRound: (id: number) => request(`/tournaments/${id}/advance`, { method: 'POST' }),

  // Clubs
  getClubs: (tournamentId: number) => request(`/clubs?tournamentId=${tournamentId}`),
  getClub: (id: number) => request(`/clubs/${id}`),
  getSquad: (clubId: number) => request(`/clubs/${clubId}/squad`),
  updateFormation: (clubId: number, formation: string) =>
    request(`/clubs/${clubId}/formation`, {
      method: 'PUT',
      body: JSON.stringify({ formation }),
    }),

  // Players
  getPlayer: (id: number) => request(`/players/${id}`),
  searchPlayers: (params: Record<string, string>) => {
    const query = new URLSearchParams(params).toString();
    return request(`/players?${query}`);
  },
  getStartingXI: (clubId: number) => request(`/clubs/${clubId}/starting-xi`),
  setStartingXI: (clubId: number, players: { playerId: number; position: string }[]) =>
    request(`/clubs/${clubId}/starting-xi`, {
      method: 'PUT',
      body: JSON.stringify(players),
    }),
  listForSale: (playerId: number, askingPrice: number) =>
    request(`/players/${playerId}/list`, {
      method: 'PUT',
      body: JSON.stringify({ askingPrice }),
    }),
  unlist: (playerId: number) =>
    request(`/players/${playerId}/list`, { method: 'DELETE' }),

  // Matches
  getMatch: (id: number) => request(`/matches/${id}`),
  getMatchEvents: (id: number) => request(`/matches/${id}/events`),
  // Plays the match once; idempotent. Watch it with GET /matches/{id}/live (EventSource).
  kickoff: (id: number) => request(`/matches/${id}/kickoff`, { method: 'POST' }),
  getMatchesByRound: (tournamentId: number, round: string) =>
    request(`/matches?tournamentId=${tournamentId}&round=${round}`),
  simulateRemaining: (tournamentId: number, round: string, userClubId: number) =>
    request('/matches/simulate-remaining', {
      method: 'POST',
      body: JSON.stringify({ tournamentId, round, userClubId }),
    }),

  // Transfers
  getMarket: (tournamentId: number, excludeClubId: number) =>
    request(`/transfers/market?tournamentId=${tournamentId}&excludeClubId=${excludeClubId}`),
  purchase: (playerId: number, buyerClubId: number) =>
    request('/transfers', {
      method: 'POST',
      body: JSON.stringify({ playerId, buyerClubId }),
    }),
  getTransferHistory: (tournamentId: number, clubId: number) =>
    request(`/transfers/history?tournamentId=${tournamentId}&clubId=${clubId}`),

  // Stats
  getTournamentStats: (tournamentId: number) =>
    request(`/tournaments/${tournamentId}/stats`),
};
