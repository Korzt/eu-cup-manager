import { useEffect, useState } from 'react';
import { useGame } from '@/contexts/GameContext';
import { api } from '@/api/client';
import { Club } from '@/types';

interface PlayerStat {
  playerId: number;
  name: string;
  position: string;
  clubId: number;
  count: number;
}

interface TournamentStats {
  totalMatches: number;
  totalGoals: number;
  totalYellowCards: number;
  totalRedCards: number;
  goalsPerMatch: number;
  topScorers: PlayerStat[];
  topAssisters: PlayerStat[];
  mostYellowCards: PlayerStat[];
  mostRedCards: PlayerStat[];
}

export default function StatsPage() {
  const { tournament } = useGame();
  const [stats, setStats] = useState<TournamentStats | null>(null);
  const [clubs, setClubs] = useState<Map<number, Club>>(new Map());
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    if (tournament) loadStats();
  }, [tournament]);

  const loadStats = async () => {
    if (!tournament) return;
    setLoading(true);
    try {
      const [statsData, clubsData] = await Promise.all([
        api.getTournamentStats(tournament.id) as Promise<TournamentStats>,
        api.getClubs(tournament.id) as Promise<Club[]>,
      ]);
      setStats(statsData);
      const clubMap = new Map<number, Club>();
      clubsData.forEach(c => clubMap.set(c.id, c));
      setClubs(clubMap);
    } catch (e) {
      console.error('Failed to load stats', e);
    } finally {
      setLoading(false);
    }
  };

  if (loading) {
    return <p className="text-gray-500 text-center py-12">Loading stats...</p>;
  }

  if (!stats) {
    return <p className="text-gray-500 text-center py-12">No stats available yet. Play a match first!</p>;
  }

  return (
    <div className="space-y-6">
      <h2 className="text-2xl font-bold">📊 Tournament Statistics</h2>

      {/* Overview Cards */}
      <div className="grid grid-cols-2 sm:grid-cols-4 gap-4">
        <StatCard label="Matches Played" value={stats.totalMatches} />
        <StatCard label="Total Goals" value={stats.totalGoals} />
        <StatCard label="Goals/Match" value={stats.goalsPerMatch} />
        <StatCard label="Cards" value={`🟨 ${stats.totalYellowCards} 🟥 ${stats.totalRedCards}`} />
      </div>

      {/* Leaderboards */}
      <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
        <Leaderboard
          title="⚽ Top Scorers"
          icon="⚽"
          players={stats.topScorers}
          clubs={clubs}
        />
        <Leaderboard
          title="🅰️ Top Assists"
          icon="🅰️"
          players={stats.topAssisters}
          clubs={clubs}
        />
        <Leaderboard
          title="🟨 Most Yellow Cards"
          icon="🟨"
          players={stats.mostYellowCards}
          clubs={clubs}
        />
        {stats.mostRedCards.length > 0 && (
          <Leaderboard
            title="🟥 Red Cards"
            icon="🟥"
            players={stats.mostRedCards}
            clubs={clubs}
          />
        )}
      </div>
    </div>
  );
}

function StatCard({ label, value }: { label: string; value: number | string }) {
  return (
    <div className="bg-gray-800 rounded-lg p-4 border border-gray-700 text-center">
      <div className="text-2xl font-bold text-indigo-400">{value}</div>
      <div className="text-xs text-gray-400 mt-1">{label}</div>
    </div>
  );
}

function Leaderboard({ title, icon, players, clubs }: {
  title: string;
  icon: string;
  players: PlayerStat[];
  clubs: Map<number, Club>;
}) {
  if (players.length === 0) {
    return (
      <div className="bg-gray-800 rounded-lg p-4 border border-gray-700">
        <h3 className="text-sm uppercase tracking-wide text-gray-400 mb-3">{title}</h3>
        <p className="text-gray-500 text-sm">No data yet</p>
      </div>
    );
  }

  return (
    <div className="bg-gray-800 rounded-lg p-4 border border-gray-700">
      <h3 className="text-sm uppercase tracking-wide text-gray-400 mb-3">{title}</h3>
      <div className="space-y-2">
        {players.map((player, i) => {
          const club = clubs.get(player.clubId);
          return (
            <div
              key={player.playerId}
              className="flex items-center justify-between py-2 border-b border-gray-700/50 last:border-0"
            >
              <div className="flex items-center gap-3">
                <span className={`text-sm font-bold w-6 text-center ${i === 0 ? 'text-yellow-400' : i === 1 ? 'text-gray-300' : i === 2 ? 'text-orange-400' : 'text-gray-500'}`}>
                  {i + 1}
                </span>
                <div>
                  <div className="font-medium text-sm">{player.name}</div>
                  <div className="text-xs text-gray-400">
                    {club?.badge} {club?.shortName ?? '???'} · {player.position}
                  </div>
                </div>
              </div>
              <div className="flex items-center gap-1">
                <span className="text-lg font-bold">{player.count}</span>
                <span className="text-xs">{icon}</span>
              </div>
            </div>
          );
        })}
      </div>
    </div>
  );
}
