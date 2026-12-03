import { useParams, useNavigate } from 'react-router-dom';
import { useMatchStream } from '@/hooks/useMatchStream';
import { useGame } from '@/contexts/GameContext';
import { useEffect, useState } from 'react';
import { api } from '@/api/client';
import { Club, MatchEvent } from '@/types';
import clsx from 'clsx';

export default function MatchPage() {
  const { id } = useParams<{ id: string }>();
  const matchId = id ? parseInt(id) : null;
  const { events, status, start } = useMatchStream(matchId);
  const { tournament, userClub, reset } = useGame();
  const navigate = useNavigate();
  const [homeClub, setHomeClub] = useState<Club | null>(null);
  const [awayClub, setAwayClub] = useState<Club | null>(null);
  const [advancing, setAdvancing] = useState(false);

  useEffect(() => {
    if (matchId) loadMatchDetails();
  }, [matchId]);

  const loadMatchDetails = async () => {
    if (!matchId) return;
    try {
      const match = await api.getMatch(matchId) as any;
      const clubs = await api.getClubs(match.tournamentId) as Club[];
      setHomeClub(clubs.find(c => c.id === match.homeClubId) ?? null);
      setAwayClub(clubs.find(c => c.id === match.awayClubId) ?? null);
    } catch (e) {
      console.error('Failed to load match', e);
    }
  };

  const handleStart = () => {
    start();
  };

  const handleContinue = async () => {
    if (!tournament || !userClub) return;
    setAdvancing(true);
    try {
      // Simulate remaining AI matches
      await api.simulateRemaining(tournament.id, tournament.currentRound, userClub.id);
      // Advance round
      await api.advanceRound(tournament.id);
      navigate('/');
    } catch (e) {
      console.error('Failed to advance', e);
    } finally {
      setAdvancing(false);
    }
  };

  const handleContinueEliminated = async () => {
    if (!tournament || !userClub) return;
    setAdvancing(true);
    try {
      // Simulate ALL matches (including what would have been ours)
      await api.simulateRemaining(tournament.id, tournament.currentRound, userClub.id);
      // Advance round
      await api.advanceRound(tournament.id);
      navigate('/');
    } catch (e) {
      console.error('Failed to advance', e);
    } finally {
      setAdvancing(false);
    }
  };

  // Calculate scores from events
  // Goal descriptions contain "(TeamName) scores!" - use that to identify the scoring team
  // Also count penalty scores (marked with ✅)
  const homeGoals = events.filter(e =>
    e.eventType === 'GOAL' && homeClub && e.description.includes(`(${homeClub.name}) scores`)
  ).length;
  const awayGoals = events.filter(e =>
    e.eventType === 'GOAL' && awayClub && e.description.includes(`(${awayClub.name}) scores`)
  ).length;
  const homePenGoals = events.filter(e =>
    e.eventType === 'PENALTY' && homeClub && e.description.includes(homeClub.name) && e.description.includes('✅')
  ).length;
  const awayPenGoals = events.filter(e =>
    e.eventType === 'PENALTY' && awayClub && e.description.includes(awayClub.name) && e.description.includes('✅')
  ).length;
  const homeScore = homeGoals + homePenGoals;
  const awayScore = awayGoals + awayPenGoals;

  // Determine if user won or lost — use backend match result as source of truth
  const [matchResult, setMatchResult] = useState<{ homeScore: number; awayScore: number } | null>(null);

  useEffect(() => {
    if (status === 'finished' && matchId) {
      // Fetch final result from backend (authoritative)
      api.getMatch(matchId).then((m: any) => {
        setMatchResult({ homeScore: m.homeScore, awayScore: m.awayScore });
      });
    }
  }, [status, matchId]);

  const finalHome = matchResult?.homeScore ?? homeScore;
  const finalAway = matchResult?.awayScore ?? awayScore;

  const userWon = status === 'finished' && userClub && matchResult && (
    (homeClub?.id === userClub.id && matchResult.homeScore > matchResult.awayScore) ||
    (awayClub?.id === userClub.id && matchResult.awayScore > matchResult.homeScore)
  );

  const currentMinute = events.length > 0 ? events[events.length - 1].minute : 0;

  // Match stats from events
  const stats = computeStats(events, homeClub?.name, awayClub?.name);

  return (
    <div className="space-y-4 max-w-4xl mx-auto">
      {/* Scoreboard */}
      <div className="bg-gray-800 rounded-lg p-6 text-center border border-gray-700">
        <div className="text-xs uppercase tracking-wider text-gray-500 mb-3">
          {status === 'idle' && 'Ready to kick off'}
          {status === 'connecting' && 'Starting match...'}
          {status === 'live' && `${currentMinute}'`}
          {status === 'finished' && 'Full Time'}
          {status === 'reconnecting' && 'Reconnecting...'}
          {status === 'error' && 'Connection lost'}
        </div>
        <div className="flex items-center justify-center gap-6">
          <div className="text-center flex-1">
            <div className="text-3xl mb-1">{homeClub?.badge ?? '🏠'}</div>
            <div className={`font-medium text-sm ${homeClub?.id === userClub?.id ? 'text-indigo-300' : ''}`}>
              {homeClub?.name ?? 'Home'}
              {homeClub?.id === userClub?.id && <span className="ml-1 text-[10px] bg-indigo-600 px-1.5 py-0.5 rounded">YOU</span>}
            </div>
            <div className="text-yellow-400 text-[10px]">{'★'.repeat(homeClub?.reputation ?? 0)}</div>
          </div>
          <div className="text-4xl font-bold font-mono min-w-[100px]">
            <span className={status !== 'idle' ? 'text-white' : 'text-gray-600'}>
              {status === 'idle' ? '- : -' : `${homeScore} : ${awayScore}`}
            </span>
          </div>
          <div className="text-center flex-1">
            <div className="text-3xl mb-1">{awayClub?.badge ?? '🏟️'}</div>
            <div className={`font-medium text-sm ${awayClub?.id === userClub?.id ? 'text-indigo-300' : ''}`}>
              {awayClub?.name ?? 'Away'}
              {awayClub?.id === userClub?.id && <span className="ml-1 text-[10px] bg-indigo-600 px-1.5 py-0.5 rounded">YOU</span>}
            </div>
            <div className="text-yellow-400 text-[10px]">{'★'.repeat(awayClub?.reputation ?? 0)}</div>
          </div>
        </div>

        {status === 'idle' && (
          <button
            onClick={handleStart}
            className="mt-6 bg-indigo-600 hover:bg-indigo-700 text-white px-8 py-3 rounded-lg font-medium text-lg transition-colors"
          >
            ⚽ Kick Off
          </button>
        )}
      </div>

      {/* Live Stats */}
      {status !== 'idle' && (
        <div className="bg-gray-800 rounded-lg p-4 border border-gray-700">
          <div className="grid grid-cols-3 gap-2 text-xs text-center">
            <StatRow label="Shots" home={stats.homeShots} away={stats.awayShots} />
            <StatRow label="On Target" home={stats.homeShotsOnTarget} away={stats.awayShotsOnTarget} />
            <StatRow label="Fouls" home={stats.homeFouls} away={stats.awayFouls} />
            <StatRow label="Yellow Cards" home={stats.homeYellows} away={stats.awayYellows} />
            <StatRow label="Red Cards" home={stats.homeReds} away={stats.awayReds} />
          </div>
        </div>
      )}

      {/* Event Feed */}
      {events.length > 0 && (
        <div className="bg-gray-800 rounded-lg p-4 border border-gray-700 max-h-[400px] overflow-y-auto">
          <h3 className="text-sm uppercase tracking-wide text-gray-400 mb-3">Match Events</h3>
          <div className="space-y-1">
            {[...events].reverse().map((event, i) => (
              <EventRow key={i} event={event} />
            ))}
          </div>
        </div>
      )}

      {/* Post-match */}
      {status === 'finished' && !matchResult && (
        <div className="bg-gray-800 rounded-lg p-6 border border-gray-700 text-center">
          <p className="text-gray-400">Loading result...</p>
        </div>
      )}
      {status === 'finished' && matchResult && (
        <div className="bg-gray-800 rounded-lg p-6 border border-indigo-500/50 text-center">
          {userWon ? (
            <>
              <h3 className="text-xl font-bold mb-2 text-green-400">🎉 Victory!</h3>
              <p className="text-3xl font-bold mb-4">
                {homeClub?.shortName} {finalHome} — {finalAway} {awayClub?.shortName}
              </p>
              <button
                onClick={handleContinue}
                disabled={advancing}
                className="bg-indigo-600 hover:bg-indigo-700 text-white px-8 py-3 rounded-lg font-medium text-lg transition-colors disabled:opacity-50"
              >
                {advancing ? 'Advancing...' : 'Continue →'}
              </button>
            </>
          ) : (
            <>
              <h3 className="text-xl font-bold mb-2 text-red-400">💔 Eliminated</h3>
              <p className="text-3xl font-bold mb-4">
                {homeClub?.shortName} {finalHome} — {finalAway} {awayClub?.shortName}
              </p>
              <p className="text-gray-400 mb-4">Your EU Cup journey ends here. Watch the rest unfold?</p>
              <div className="flex gap-3 justify-center">
                <button
                  onClick={handleContinueEliminated}
                  disabled={advancing}
                  className="bg-indigo-600 hover:bg-indigo-700 text-white px-6 py-3 rounded-lg font-medium transition-colors disabled:opacity-50"
                >
                  {advancing ? 'Simulating...' : '👀 Watch Tournament'}
                </button>
                <button
                  onClick={() => { reset(); navigate('/new'); }}
                  className="bg-gray-700 hover:bg-gray-600 text-white px-6 py-3 rounded-lg font-medium transition-colors"
                >
                  New Tournament
                </button>
              </div>
            </>
          )}
        </div>
      )}
    </div>
  );
}

function EventRow({ event }: { event: MatchEvent }) {
  const bgMap: Record<string, string> = {
    GOAL: 'bg-yellow-900/30 border-l-yellow-400',
    YELLOW_CARD: 'border-l-yellow-400',
    RED_CARD: 'border-l-red-500 bg-red-900/20',
    HALF_TIME: 'border-l-gray-400 bg-gray-700/30',
    FULL_TIME: 'border-l-gray-400 bg-gray-700/30',
    PENALTY: 'border-l-purple-400',
    INJURY: 'border-l-orange-400',
    KICK_OFF: 'border-l-green-400',
  };

  const bgClass = bgMap[event.eventType] ?? 'border-l-gray-600';

  return (
    <div className={clsx('border-l-2 pl-3 py-1.5 text-sm', bgClass)}>
      {event.description}
    </div>
  );
}

function StatRow({ label, home, away }: { label: string; home: number; away: number }) {
  return (
    <>
      <div className="text-right font-mono font-bold">{home}</div>
      <div className="text-gray-400">{label}</div>
      <div className="text-left font-mono font-bold">{away}</div>
    </>
  );
}

function computeStats(events: MatchEvent[], homeName?: string, _awayName?: string) {
  const stats = {
    homeShots: 0, awayShots: 0,
    homeShotsOnTarget: 0, awayShotsOnTarget: 0,
    homeFouls: 0, awayFouls: 0,
    homeYellows: 0, awayYellows: 0,
    homeReds: 0, awayReds: 0,
  };

  for (const e of events) {
    // For shots: look for the attacking team (shooter's team) in the description
    // For fouls/cards: the fouling team is mentioned in parentheses
    const homeInParens = homeName ? e.description.includes(`(${homeName})`) : false;
    const awayInParens = _awayName ? e.description.includes(`(${_awayName})`) : false;

    switch (e.eventType) {
      case 'GOAL':
        if (homeInParens) { stats.homeShots++; stats.homeShotsOnTarget++; }
        else if (awayInParens) { stats.awayShots++; stats.awayShotsOnTarget++; }
        break;
      case 'SHOT_SAVED':
        // Description: "save by GK (DefTeam)! Shooter (AtkTeam)'s effort denied"
        // The shooter's team has the shot on target
        if (homeInParens && !awayInParens) { stats.homeShots++; stats.homeShotsOnTarget++; }
        else if (awayInParens && !homeInParens) { stats.awayShots++; stats.awayShotsOnTarget++; }
        else if (homeInParens && awayInParens) {
          // Both teams mentioned - shooter comes after GK, attribute to the one in "effort denied" part
          const effortPart = e.description.split('!')[1] ?? '';
          if (homeName && effortPart.includes(`(${homeName})`)) { stats.homeShots++; stats.homeShotsOnTarget++; }
          else { stats.awayShots++; stats.awayShotsOnTarget++; }
        }
        break;
      case 'SHOT_MISSED':
        if (homeInParens) { stats.homeShots++; }
        else if (awayInParens) { stats.awayShots++; }
        break;
      case 'FOUL':
        if (homeInParens) stats.homeFouls++; else if (awayInParens) stats.awayFouls++;
        break;
      case 'YELLOW_CARD':
        if (homeInParens) stats.homeYellows++; else if (awayInParens) stats.awayYellows++;
        break;
      case 'RED_CARD':
        if (homeInParens) stats.homeReds++; else if (awayInParens) stats.awayReds++;
        break;
    }
  }

  return stats;
}
