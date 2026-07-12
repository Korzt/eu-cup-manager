import { useGame } from '@/contexts/GameContext';
import { useNavigate } from 'react-router-dom';
import { useEffect, useState } from 'react';
import { api } from '@/api/client';
import { Match, Club, Tournament } from '@/types';

export default function HomePage() {
  const { tournament, userClub, reset, setTournament } = useGame();
  const navigate = useNavigate();
  const [bracket, setBracket] = useState<Match[]>([]);
  const [clubs, setClubs] = useState<Map<number, Club>>(new Map());
  const [nextMatch, setNextMatch] = useState<Match | null>(null);
  const [loading, setLoading] = useState(false);

  useEffect(() => {
    if (!tournament) return;
    // Always refresh tournament state from backend on load
    refreshTournament();
  }, [tournament?.id]);

  const refreshTournament = async () => {
    if (!tournament) return;
    try {
      const fresh = await api.getTournament(tournament.id) as Tournament;
      setTournament(fresh);
      await loadData(fresh);
    } catch {
      // Tournament might not exist anymore (e.g. DB reset)
      reset();
      navigate('/new');
      return;
    }
  };

  const loadData = async (t?: Tournament) => {
    const currentTournament = t ?? tournament;
    if (!currentTournament || !userClub) return;
    setLoading(true);
    try {
      const [bracketData, clubsData] = await Promise.all([
        api.getBracket(currentTournament.id) as Promise<Match[]>,
        api.getClubs(currentTournament.id) as Promise<Club[]>,
      ]);

      setBracket(bracketData);

      const clubMap = new Map<number, Club>();
      clubsData.forEach(c => clubMap.set(c.id, c));
      setClubs(clubMap);

      // Find next match for user
      const userNext = bracketData.find(m =>
        m.status === 'SCHEDULED' &&
        m.round === currentTournament.currentRound &&
        (m.homeClubId === userClub.id || m.awayClubId === userClub.id)
      );
      setNextMatch(userNext ?? null);
    } catch (e) {
      console.error('Failed to load home data', e);
    } finally {
      setLoading(false);
    }
  };

  if (!tournament || !userClub) {
    navigate('/new');
    return null;
  }

  const opponentId = nextMatch
    ? (nextMatch.homeClubId === userClub.id ? nextMatch.awayClubId : nextMatch.homeClubId)
    : null;
  const opponent = opponentId ? clubs.get(opponentId) : null;

  // Check if user is eliminated (no scheduled match for them in current round)
  const userEliminated = !loading && !nextMatch && tournament.status !== 'COMPLETED';
  const tournamentOver = tournament.status === 'COMPLETED';

  // Check if there are remaining matches to sim in spectator mode
  const remainingMatches = bracket.filter(m => m.round === tournament.currentRound && m.status === 'SCHEDULED');

  const handleSimRound = async () => {
    if (!tournament || !userClub) return;
    setLoading(true);
    try {
      await api.simulateRemaining(tournament.id, tournament.currentRound, userClub.id);
      await api.advanceRound(tournament.id);
      // Re-fetch tournament state
      const updatedTournament = await api.getTournament(tournament.id) as Tournament;
      setTournament(updatedTournament);
      await loadData(updatedTournament);
    } catch (e) {
      console.error('Failed to sim round', e);
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="space-y-6">
      {/* Header */}
      <div className="flex items-center justify-between">
        <div>
          <h2 className="text-2xl font-bold">{userClub.badge} {userClub.name}</h2>
          <p className="text-gray-400">
            Budget: £{(userClub.budget / 1_000_000).toFixed(1)}M
          </p>
        </div>
        <div className="text-right">
          <p className="text-lg font-semibold text-indigo-400">{tournament.name}</p>
          <p className="text-sm text-gray-400">
            Round: {formatRound(tournament.currentRound)}
          </p>
          <p className="text-sm">
            Transfer window:{' '}
            {tournament.transferWindowOpen
              ? <span className="text-green-400">Open</span>
              : <span className="text-red-400">Closed</span>}
          </p>
        </div>
      </div>

      {/* Next Match Card */}
      {nextMatch && opponent ? (
        <div className="bg-gray-800 rounded-lg p-6 border border-gray-700">
          <h3 className="text-sm uppercase tracking-wide text-gray-400 mb-4">Next Match</h3>
          <div className="flex items-center justify-between">
            <div className="text-center flex-1">
              <div className="text-3xl mb-1">{userClub.badge}</div>
              <div className="font-medium">{userClub.shortName}</div>
              <div className="text-yellow-400 text-xs">{'★'.repeat(userClub.reputation)}</div>
            </div>
            <div className="text-center px-8">
              <div className="text-2xl font-bold text-gray-500">VS</div>
              <div className="text-xs text-gray-500 mt-1">{formatRound(nextMatch.round)}</div>
            </div>
            <div className="text-center flex-1">
              <div className="text-3xl mb-1">{opponent.badge}</div>
              <div className="font-medium">{opponent.shortName}</div>
              <div className="text-yellow-400 text-xs">{'★'.repeat(opponent.reputation)}</div>
            </div>
          </div>
          <div className="text-center mt-6">
            <button
              onClick={() => navigate(`/match/${nextMatch.id}`)}
              className="bg-indigo-600 hover:bg-indigo-700 text-white px-8 py-3 rounded-lg font-medium text-lg transition-colors"
            >
              ⚽ Play Match
            </button>
          </div>
        </div>
      ) : !loading && (
        <div className="bg-gray-800 rounded-lg p-6 border border-gray-700 text-center">
          {tournamentOver ? (
            <>
              <h3 className="text-2xl font-bold text-yellow-400 mb-2">🏆 Champion!</h3>
              <p className="text-gray-400 mb-4">
                {tournament.winnerId === userClub.id
                  ? "You've won the " + tournament.name + "!"
                  : (clubs.get(tournament.winnerId ?? 0)?.name ?? 'Unknown') + " wins the " + tournament.name}
              </p>
              <button
                onClick={() => { reset(); navigate('/new'); }}
                className="bg-indigo-600 hover:bg-indigo-700 text-white px-6 py-2 rounded-lg font-medium transition-colors"
              >
                New Tournament
              </button>
            </>
          ) : userEliminated ? (
            <>
              <h3 className="text-xl font-bold text-gray-300 mb-2">👀 Spectator Mode</h3>
              <p className="text-gray-400 mb-4">You were eliminated. Watching the rest unfold...</p>
              {remainingMatches.length > 0 ? (
                <button
                  onClick={handleSimRound}
                  className="bg-indigo-600 hover:bg-indigo-700 text-white px-6 py-2 rounded-lg font-medium transition-colors"
                >
                  Simulate {formatRound(tournament.currentRound)} →
                </button>
              ) : (
                <p className="text-gray-500">Waiting for round to complete...</p>
              )}
            </>
          ) : null}
        </div>
      )}

      {/* Tournament Bracket */}
      <div className="bg-gray-800 rounded-lg p-6 border border-gray-700">
        <h3 className="text-sm uppercase tracking-wide text-gray-400 mb-4">Tournament Bracket</h3>
        {loading ? (
          <p className="text-gray-500">Loading...</p>
        ) : (
          <BracketView bracket={bracket} clubs={clubs} userClubId={userClub.id} currentRound={tournament.currentRound} />
        )}
      </div>
    </div>
  );
}

function BracketView({ bracket, clubs, userClubId, currentRound }: {
  bracket: Match[];
  clubs: Map<number, Club>;
  userClubId: number;
  currentRound: string;
}) {
  const rounds = ['R32', 'R16', 'QF', 'SF', 'FINAL'];

  return (
    <div className="overflow-x-auto">
      <div className="flex gap-6 min-w-[800px]">
        {rounds.map(round => {
          const roundMatches = bracket.filter(m => m.round === round);
          const isCurrent = round === currentRound;

          return (
            <div key={round} className="flex-1 min-w-[140px]">
              <div className={`text-xs font-bold uppercase mb-3 ${isCurrent ? 'text-indigo-400' : 'text-gray-500'}`}>
                {formatRound(round)} ({roundMatches.length})
              </div>
              <div className="space-y-2">
                {roundMatches.map(match => (
                  <MatchCard
                    key={match.id}
                    match={match}
                    clubs={clubs}
                    userClubId={userClubId}
                  />
                ))}
                {roundMatches.length === 0 && (
                  <div className="text-xs text-gray-600 italic">TBD</div>
                )}
              </div>
            </div>
          );
        })}
      </div>
    </div>
  );
}

function MatchCard({ match, clubs, userClubId }: {
  match: Match;
  clubs: Map<number, Club>;
  userClubId: number;
}) {
  const home = clubs.get(match.homeClubId);
  const away = clubs.get(match.awayClubId);
  const isUserMatch = match.homeClubId === userClubId || match.awayClubId === userClubId;
  const isComplete = match.status === 'COMPLETED';
  const homeWon = isComplete && match.homeScore > match.awayScore;
  const awayWon = isComplete && match.awayScore > match.homeScore;

  return (
    <div className={`text-xs rounded p-2 border ${
      isUserMatch ? 'border-indigo-500 bg-indigo-900/30 ring-1 ring-indigo-500/50' : 'border-gray-700 bg-gray-900'
    }`}>
      <div className="flex justify-between items-center gap-1">
        <span className={`flex items-center gap-1 ${
          match.homeClubId === userClubId ? 'text-indigo-300 font-bold' :
          homeWon ? 'text-white font-medium' : isComplete ? 'text-gray-500' : ''
        }`}>
          {match.homeClubId === userClubId && <span className="text-[10px]">👤</span>}
          {home?.shortName ?? '???'}
          <span className="text-yellow-400 text-[8px]">{'★'.repeat(home?.reputation ?? 0)}</span>
        </span>
        {isComplete ? (
          <span className="font-mono font-bold">{match.homeScore}-{match.awayScore}</span>
        ) : (
          <span className="text-gray-600">vs</span>
        )}
        <span className={`flex items-center gap-1 ${
          match.awayClubId === userClubId ? 'text-indigo-300 font-bold' :
          awayWon ? 'text-white font-medium' : isComplete ? 'text-gray-500' : ''
        }`}>
          <span className="text-yellow-400 text-[8px]">{'★'.repeat(away?.reputation ?? 0)}</span>
          {away?.shortName ?? '???'}
          {match.awayClubId === userClubId && <span className="text-[10px]">👤</span>}
        </span>
      </div>
    </div>
  );
}

function formatRound(round: string): string {
  switch (round) {
    case 'R32': return 'Round of 32';
    case 'R16': return 'Round of 16';
    case 'QF': return 'Quarter Finals';
    case 'SF': return 'Semi Finals';
    case 'FINAL': return 'Final';
    default: return round;
  }
}
