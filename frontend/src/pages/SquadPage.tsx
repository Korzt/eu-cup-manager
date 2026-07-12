import { useEffect, useState } from 'react';
import { useGame } from '@/contexts/GameContext';
import { api } from '@/api/client';
import { Player, Position } from '@/types';
import clsx from 'clsx';

const FORMATIONS: Record<string, { positions: { pos: Position; x: number; y: number }[] }> = {
  '4-3-3': {
    positions: [
      { pos: 'GK', x: 50, y: 90 },
      { pos: 'LB', x: 15, y: 70 },
      { pos: 'CB', x: 37, y: 72 },
      { pos: 'CB', x: 63, y: 72 },
      { pos: 'RB', x: 85, y: 70 },
      { pos: 'CM', x: 30, y: 48 },
      { pos: 'CM', x: 50, y: 44 },
      { pos: 'CM', x: 70, y: 48 },
      { pos: 'LW', x: 20, y: 22 },
      { pos: 'ST', x: 50, y: 18 },
      { pos: 'RW', x: 80, y: 22 },
    ],
  },
  '4-4-2': {
    positions: [
      { pos: 'GK', x: 50, y: 90 },
      { pos: 'LB', x: 15, y: 70 },
      { pos: 'CB', x: 37, y: 72 },
      { pos: 'CB', x: 63, y: 72 },
      { pos: 'RB', x: 85, y: 70 },
      { pos: 'LW', x: 15, y: 45 },
      { pos: 'CM', x: 37, y: 48 },
      { pos: 'CM', x: 63, y: 48 },
      { pos: 'RW', x: 85, y: 45 },
      { pos: 'ST', x: 37, y: 20 },
      { pos: 'ST', x: 63, y: 20 },
    ],
  },
  '3-5-2': {
    positions: [
      { pos: 'GK', x: 50, y: 90 },
      { pos: 'CB', x: 30, y: 72 },
      { pos: 'CB', x: 50, y: 74 },
      { pos: 'CB', x: 70, y: 72 },
      { pos: 'LB', x: 10, y: 50 },
      { pos: 'CM', x: 35, y: 48 },
      { pos: 'CDM', x: 50, y: 55 },
      { pos: 'CM', x: 65, y: 48 },
      { pos: 'RB', x: 90, y: 50 },
      { pos: 'ST', x: 37, y: 20 },
      { pos: 'ST', x: 63, y: 20 },
    ],
  },
  '4-2-3-1': {
    positions: [
      { pos: 'GK', x: 50, y: 90 },
      { pos: 'LB', x: 15, y: 70 },
      { pos: 'CB', x: 37, y: 72 },
      { pos: 'CB', x: 63, y: 72 },
      { pos: 'RB', x: 85, y: 70 },
      { pos: 'CDM', x: 37, y: 55 },
      { pos: 'CDM', x: 63, y: 55 },
      { pos: 'LW', x: 20, y: 35 },
      { pos: 'CAM', x: 50, y: 33 },
      { pos: 'RW', x: 80, y: 35 },
      { pos: 'ST', x: 50, y: 15 },
    ],
  },
  '5-3-2': {
    positions: [
      { pos: 'GK', x: 50, y: 90 },
      { pos: 'LB', x: 10, y: 68 },
      { pos: 'CB', x: 30, y: 72 },
      { pos: 'CB', x: 50, y: 74 },
      { pos: 'CB', x: 70, y: 72 },
      { pos: 'RB', x: 90, y: 68 },
      { pos: 'CM', x: 30, y: 48 },
      { pos: 'CM', x: 50, y: 45 },
      { pos: 'CM', x: 70, y: 48 },
      { pos: 'ST', x: 37, y: 20 },
      { pos: 'ST', x: 63, y: 20 },
    ],
  },
};

const FORMATION_OPTIONS = Object.keys(FORMATIONS);

export default function SquadPage() {
  const { userClub } = useGame();
  const [squad, setSquad] = useState<Player[]>([]);
  const [formation, setFormation] = useState(userClub?.formation ?? '4-3-3');
  const [startingXI, setStartingXI] = useState<(Player | null)[]>(Array(11).fill(null));
  const [selectedSlot, setSelectedSlot] = useState<number | null>(null);
  const [sortBy, setSortBy] = useState<keyof Player>('overallRating');
  const [sortDir, setSortDir] = useState<'asc' | 'desc'>('desc');
  const [saving, setSaving] = useState(false);
  const [message, setMessage] = useState<string | null>(null);

  useEffect(() => {
    if (userClub) loadSquad();
  }, [userClub]);

  const loadSquad = async () => {
    if (!userClub) return;
    try {
      const players = await api.getSquad(userClub.id) as Player[];
      setSquad(players);

      // Load current starting XI from backend
      const formationSlots = FORMATIONS[formation]?.positions ?? [];
      const startingPlayers = players.filter(p => p.starting);
      
      // Map starting players to formation slots by their saved position
      const xi: (Player | null)[] = Array(11).fill(null);
      
      for (const player of startingPlayers) {
        // Find the first unfilled slot matching this player's starting position
        const slotIndex = formationSlots.findIndex((slot, i) => 
          xi[i] === null && slot.pos === player.startingPosition
        );
        if (slotIndex >= 0) {
          xi[slotIndex] = player;
        }
      }
      
      // Fill any remaining starting players into empty slots
      for (const player of startingPlayers) {
        if (!xi.includes(player)) {
          const emptySlot = xi.findIndex(p => p === null);
          if (emptySlot >= 0) xi[emptySlot] = player;
        }
      }

      setStartingXI(xi);
    } catch (e) {
      console.error('Failed to load squad', e);
    }
  };

  const handleSlotClick = (index: number) => {
    setSelectedSlot(selectedSlot === index ? null : index);
  };

  const handlePlayerSelect = (player: Player) => {
    if (selectedSlot === null) return;
    // Remove player from current slot if already in XI
    const newXI = [...startingXI];
    const existingIdx = newXI.findIndex(p => p?.id === player.id);
    if (existingIdx >= 0) newXI[existingIdx] = null;
    newXI[selectedSlot] = player;
    setStartingXI(newXI);
    setSelectedSlot(null);
  };

  const handleSave = async () => {
    if (!userClub) return;
    const formationSlots = FORMATIONS[formation]?.positions ?? [];
    const payload = startingXI
      .filter((p): p is Player => p !== null)
      .map((p, i) => ({ playerId: p.id, position: formationSlots[i]?.pos ?? p.position }));

    if (payload.length !== 11) {
      setMessage('Select exactly 11 players');
      return;
    }

    setSaving(true);
    setMessage(null);
    try {
      await api.setStartingXI(userClub.id, payload);
      setMessage('Starting XI saved!');
    } catch (e) {
      setMessage(e instanceof Error ? e.message : 'Failed to save');
    } finally {
      setSaving(false);
    }
  };

  const handleFormationChange = (f: string) => {
    setFormation(f);
    if (userClub) {
      api.updateFormation(userClub.id, f).catch(console.error);
    }
  };

  const handleSort = (col: keyof Player) => {
    if (sortBy === col) setSortDir(d => d === 'asc' ? 'desc' : 'asc');
    else { setSortBy(col); setSortDir('desc'); }
  };

  const sortedSquad = [...squad].sort((a, b) => {
    const aVal = a[sortBy] as number;
    const bVal = b[sortBy] as number;
    return sortDir === 'desc' ? bVal - aVal : aVal - bVal;
  });

  const startingIds = new Set(startingXI.filter(Boolean).map(p => p!.id));
  const formationSlots = FORMATIONS[formation]?.positions ?? [];

  return (
    <div className="space-y-6">
      <div className="flex items-center justify-between">
        <h2 className="text-2xl font-bold">Squad Management</h2>
        <div className="flex items-center gap-3">
          <select
            value={formation}
            onChange={e => handleFormationChange(e.target.value)}
            className="bg-gray-700 text-white px-3 py-2 rounded-lg border border-gray-600"
          >
            {FORMATION_OPTIONS.map(f => <option key={f} value={f}>{f}</option>)}
          </select>
          <button
            onClick={handleSave}
            disabled={saving}
            className="bg-indigo-600 hover:bg-indigo-700 text-white px-4 py-2 rounded-lg font-medium disabled:opacity-50"
          >
            {saving ? 'Saving...' : 'Save XI'}
          </button>
        </div>
      </div>

      {message && (
        <div className={`px-4 py-2 rounded-lg text-sm ${
          message.includes('saved') ? 'bg-green-900/50 text-green-300' : 'bg-red-900/50 text-red-300'
        }`}>
          {message}
        </div>
      )}

      {/* Pitch View */}
      <div className="bg-pitch rounded-lg relative overflow-hidden" style={{ paddingTop: '60%' }}>
        {/* Pitch markings */}
        <div className="absolute inset-0">
          <div className="absolute top-1/2 left-0 right-0 h-px bg-white/20"></div>
          <div className="absolute top-1/2 left-1/2 -translate-x-1/2 -translate-y-1/2 w-24 h-24 border border-white/20 rounded-full"></div>
          {/* Penalty areas */}
          <div className="absolute top-0 left-1/4 right-1/4 h-[18%] border-b border-l border-r border-white/20"></div>
          <div className="absolute bottom-0 left-1/4 right-1/4 h-[18%] border-t border-l border-r border-white/20"></div>
        </div>

        {/* Player slots */}
        {formationSlots.map((slot, i) => {
          const player = startingXI[i];
          const isSelected = selectedSlot === i;

          return (
            <button
              key={i}
              onClick={() => handleSlotClick(i)}
              className={clsx(
                'absolute transform -translate-x-1/2 -translate-y-1/2 w-14 h-14 rounded-full flex flex-col items-center justify-center text-xs transition-all',
                isSelected && 'ring-2 ring-yellow-400 scale-110',
                player ? 'bg-gray-900/80 border-2 border-white/60' : 'bg-gray-900/40 border-2 border-dashed border-white/30'
              )}
              style={{ left: `${slot.x}%`, top: `${slot.y}%` }}
            >
              {player ? (
                <>
                  <span className="font-bold text-xs">{player.overallRating}</span>
                  <span className="text-[9px] truncate max-w-[50px]">{player.lastName}</span>
                </>
              ) : (
                <span className="text-white/50 text-[10px]">{slot.pos}</span>
              )}
            </button>
          );
        })}
      </div>

      {/* Player List */}
      <div className="bg-gray-800 rounded-lg p-4 overflow-x-auto">
        <h3 className="text-lg font-semibold mb-3">
          Full Squad ({squad.length})
          {selectedSlot !== null && <span className="text-yellow-400 text-sm ml-2">— Click a player to assign</span>}
        </h3>
        <table className="w-full text-sm">
          <thead>
            <tr className="text-gray-400 text-left border-b border-gray-700">
              <th className="pb-2 pr-2"></th>
              <th className="pb-2 pr-2">Name</th>
              <th className="pb-2 pr-2 cursor-pointer hover:text-white" onClick={() => handleSort('position')}>Pos</th>
              <th className="pb-2 pr-2 cursor-pointer hover:text-white" onClick={() => handleSort('overallRating')}>OVR</th>
              <th className="pb-2 pr-2 cursor-pointer hover:text-white" onClick={() => handleSort('pace')}>PAC</th>
              <th className="pb-2 pr-2 cursor-pointer hover:text-white" onClick={() => handleSort('shooting')}>SHO</th>
              <th className="pb-2 pr-2 cursor-pointer hover:text-white" onClick={() => handleSort('passing')}>PAS</th>
              <th className="pb-2 pr-2 cursor-pointer hover:text-white" onClick={() => handleSort('dribbling')}>DRI</th>
              <th className="pb-2 pr-2 cursor-pointer hover:text-white" onClick={() => handleSort('defending')}>DEF</th>
              <th className="pb-2 pr-2 cursor-pointer hover:text-white" onClick={() => handleSort('physical')}>PHY</th>
              <th className="pb-2">Value</th>
            </tr>
          </thead>
          <tbody>
            {sortedSquad.map(player => {
              const inXI = startingIds.has(player.id);
              const isInjured = player.status === 'INJURED';
              const isSuspended = player.status === 'SUSPENDED';
              const canSelect = selectedSlot !== null && !isInjured && !isSuspended;

              return (
                <tr
                  key={player.id}
                  onClick={() => canSelect && handlePlayerSelect(player)}
                  className={clsx(
                    'border-b border-gray-700/50 transition-colors',
                    inXI && 'bg-indigo-900/20',
                    canSelect && 'cursor-pointer hover:bg-gray-700',
                    (isInjured || isSuspended) && 'opacity-50'
                  )}
                >
                  <td className="py-2 pr-2">
                    {inXI && <span className="text-indigo-400">●</span>}
                    {isInjured && <span>🤕</span>}
                    {isSuspended && <span>🟥</span>}
                  </td>
                  <td className="py-2 pr-2 font-medium">{player.firstName[0]}. {player.lastName}</td>
                  <td className="py-2 pr-2"><PositionBadge pos={player.position} /></td>
                  <td className="py-2 pr-2"><RatingBadge rating={player.overallRating} /></td>
                  <td className="py-2 pr-2 text-gray-300">{player.pace}</td>
                  <td className="py-2 pr-2 text-gray-300">{player.shooting}</td>
                  <td className="py-2 pr-2 text-gray-300">{player.passing}</td>
                  <td className="py-2 pr-2 text-gray-300">{player.dribbling}</td>
                  <td className="py-2 pr-2 text-gray-300">{player.defending}</td>
                  <td className="py-2 pr-2 text-gray-300">{player.physical}</td>
                  <td className="py-2 text-gray-400">£{(player.marketValue / 1_000_000).toFixed(1)}M</td>
                </tr>
              );
            })}
          </tbody>
        </table>
      </div>
    </div>
  );
}

function PositionBadge({ pos }: { pos: string }) {
  const color = {
    GK: 'bg-yellow-600',
    CB: 'bg-blue-600', LB: 'bg-blue-600', RB: 'bg-blue-600',
    CDM: 'bg-green-600', CM: 'bg-green-600', CAM: 'bg-green-600',
    LW: 'bg-red-600', RW: 'bg-red-600', ST: 'bg-red-600',
  }[pos] ?? 'bg-gray-600';

  return (
    <span className={`${color} px-1.5 py-0.5 rounded text-[10px] font-bold`}>{pos}</span>
  );
}

function RatingBadge({ rating }: { rating: number }) {
  const color = rating >= 85 ? 'text-yellow-400' : rating >= 75 ? 'text-green-400' : rating >= 65 ? 'text-white' : 'text-gray-400';
  return <span className={`font-bold ${color}`}>{rating}</span>;
}
