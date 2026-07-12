import { useEffect, useState } from 'react';
import { useGame } from '@/contexts/GameContext';
import { api } from '@/api/client';
import { Player, Transfer, Position } from '@/types';
import clsx from 'clsx';

type Tab = 'market' | 'mysquad' | 'history';

const POSITIONS: (Position | '')[] = ['', 'GK', 'CB', 'LB', 'RB', 'CDM', 'CM', 'CAM', 'LW', 'RW', 'ST'];

export default function TransferPage() {
  const { tournament, userClub, setUserClub } = useGame();
  const [tab, setTab] = useState<Tab>('market');
  const [market, setMarket] = useState<Player[]>([]);
  const [mySquad, setMySquad] = useState<Player[]>([]);
  const [history, setHistory] = useState<Transfer[]>([]);
  const [loading, setLoading] = useState(false);
  const [message, setMessage] = useState<{ text: string; type: 'success' | 'error' } | null>(null);

  // Filters
  const [posFilter, setPosFilter] = useState<Position | ''>('');
  const [minRating, setMinRating] = useState(0);
  const [maxPrice, setMaxPrice] = useState(100); // in millions

  useEffect(() => {
    if (tournament && userClub) {
      loadData();
    }
  }, [tournament, userClub, tab]);

  const loadData = async () => {
    if (!tournament || !userClub) return;
    setLoading(true);
    try {
      if (tab === 'market') {
        const data = await api.getMarket(tournament.id, userClub.id) as Player[];
        setMarket(data);
      } else if (tab === 'mysquad') {
        const data = await api.getSquad(userClub.id) as Player[];
        setMySquad(data);
      } else if (tab === 'history') {
        const data = await api.getTransferHistory(tournament.id, userClub.id) as Transfer[];
        setHistory(data);
      }
    } catch (e) {
      console.error('Failed to load transfer data', e);
    } finally {
      setLoading(false);
    }
  };

  const handleBuy = async (player: Player) => {
    if (!userClub) return;
    const confirmMsg = `Buy ${player.firstName} ${player.lastName} for £${(player.marketValue / 1_000_000).toFixed(1)}M?`;
    if (!window.confirm(confirmMsg)) return;

    try {
      await api.purchase(player.id, userClub.id);
      setMessage({ text: `Signed ${player.firstName} ${player.lastName}!`, type: 'success' });
      // Update budget locally
      setUserClub({ ...userClub, budget: userClub.budget - player.marketValue });
      // Refresh market
      loadData();
    } catch (e) {
      setMessage({ text: e instanceof Error ? e.message : 'Transfer failed', type: 'error' });
    }
  };

  const handleList = async (player: Player) => {
    try {
      await api.listForSale(player.id, player.marketValue);
      setMessage({ text: `${player.lastName} listed for sale`, type: 'success' });
      loadData();
    } catch (e) {
      setMessage({ text: e instanceof Error ? e.message : 'Failed to list', type: 'error' });
    }
  };

  const handleUnlist = async (player: Player) => {
    try {
      await api.unlist(player.id);
      setMessage({ text: `${player.lastName} removed from market`, type: 'success' });
      loadData();
    } catch (e) {
      setMessage({ text: e instanceof Error ? e.message : 'Failed to unlist', type: 'error' });
    }
  };

  // Apply filters to market
  const filteredMarket = market.filter(p => {
    if (posFilter && p.position !== posFilter) return false;
    if (p.overallRating < minRating) return false;
    if (p.marketValue > maxPrice * 1_000_000) return false;
    return true;
  });

  const windowOpen = tournament?.transferWindowOpen ?? false;

  return (
    <div className="space-y-4">
      <div className="flex items-center justify-between">
        <h2 className="text-2xl font-bold">Transfer Market</h2>
        <div className="flex items-center gap-3">
          <span className={`text-sm px-3 py-1 rounded-full ${windowOpen ? 'bg-green-900/50 text-green-300' : 'bg-red-900/50 text-red-300'}`}>
            Window: {windowOpen ? 'Open' : 'Closed'}
          </span>
          {userClub && (
            <span className="text-sm text-gray-400">
              Budget: <span className="text-white font-medium">£{(userClub.budget / 1_000_000).toFixed(1)}M</span>
            </span>
          )}
        </div>
      </div>

      {message && (
        <div className={`px-4 py-2 rounded-lg text-sm ${
          message.type === 'success' ? 'bg-green-900/50 text-green-300' : 'bg-red-900/50 text-red-300'
        }`}>
          {message.text}
        </div>
      )}

      {/* Tabs */}
      <div className="flex gap-1 bg-gray-800 p-1 rounded-lg w-fit">
        {(['market', 'mysquad', 'history'] as Tab[]).map(t => (
          <button
            key={t}
            onClick={() => { setTab(t); setMessage(null); }}
            className={clsx(
              'px-4 py-2 rounded-md text-sm font-medium transition-colors',
              tab === t ? 'bg-indigo-600 text-white' : 'text-gray-400 hover:text-white'
            )}
          >
            {t === 'market' ? 'Market' : t === 'mysquad' ? 'My Squad' : 'History'}
          </button>
        ))}
      </div>

      {/* Market Tab */}
      {tab === 'market' && (
        <div className="space-y-4">
          {/* Filters */}
          <div className="bg-gray-800 rounded-lg p-4 flex flex-wrap gap-4 items-end border border-gray-700">
            <div>
              <label className="text-xs text-gray-400 block mb-1">Position</label>
              <select
                value={posFilter}
                onChange={e => setPosFilter(e.target.value as Position | '')}
                className="bg-gray-700 text-white px-3 py-2 rounded border border-gray-600 text-sm"
              >
                <option value="">All</option>
                {POSITIONS.filter(Boolean).map(p => <option key={p} value={p}>{p}</option>)}
              </select>
            </div>
            <div>
              <label className="text-xs text-gray-400 block mb-1">Min Rating: {minRating}</label>
              <input
                type="range"
                min={0}
                max={95}
                value={minRating}
                onChange={e => setMinRating(parseInt(e.target.value))}
                className="w-32"
              />
            </div>
            <div>
              <label className="text-xs text-gray-400 block mb-1">Max Price: £{maxPrice}M</label>
              <input
                type="range"
                min={1}
                max={100}
                value={maxPrice}
                onChange={e => setMaxPrice(parseInt(e.target.value))}
                className="w-32"
              />
            </div>
            <div className="text-sm text-gray-400">
              {filteredMarket.length} players
            </div>
          </div>

          {/* Player Grid */}
          {loading ? (
            <p className="text-gray-500 text-center py-8">Loading...</p>
          ) : filteredMarket.length === 0 ? (
            <p className="text-gray-500 text-center py-8">No players match your filters</p>
          ) : (
            <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-3">
              {filteredMarket.map(player => (
                <PlayerMarketCard
                  key={player.id}
                  player={player}
                  onBuy={() => handleBuy(player)}
                  canBuy={windowOpen && userClub !== null && userClub.budget >= player.marketValue}
                />
              ))}
            </div>
          )}
        </div>
      )}

      {/* My Squad Tab */}
      {tab === 'mysquad' && (
        <div className="bg-gray-800 rounded-lg border border-gray-700 overflow-hidden">
          <table className="w-full text-sm">
            <thead>
              <tr className="text-gray-400 text-left bg-gray-900">
                <th className="px-4 py-3">Player</th>
                <th className="px-4 py-3">Pos</th>
                <th className="px-4 py-3">OVR</th>
                <th className="px-4 py-3">Value</th>
                <th className="px-4 py-3">Status</th>
                <th className="px-4 py-3">Action</th>
              </tr>
            </thead>
            <tbody>
              {mySquad.map(player => (
                <tr key={player.id} className="border-t border-gray-700/50 hover:bg-gray-700/30">
                  <td className="px-4 py-3 font-medium">{player.firstName} {player.lastName}</td>
                  <td className="px-4 py-3">{player.position}</td>
                  <td className="px-4 py-3 font-bold">{player.overallRating}</td>
                  <td className="px-4 py-3">£{(player.marketValue / 1_000_000).toFixed(1)}M</td>
                  <td className="px-4 py-3">
                    <StatusBadge status={player.status} />
                  </td>
                  <td className="px-4 py-3">
                    {player.status === 'TRANSFER_LISTED' ? (
                      <button
                        onClick={() => handleUnlist(player)}
                        className="text-xs bg-red-900/50 text-red-300 px-2 py-1 rounded hover:bg-red-900"
                      >
                        Unlist
                      </button>
                    ) : player.status === 'AVAILABLE' ? (
                      <button
                        onClick={() => handleList(player)}
                        disabled={!windowOpen}
                        className="text-xs bg-green-900/50 text-green-300 px-2 py-1 rounded hover:bg-green-900 disabled:opacity-50"
                      >
                        List for Sale
                      </button>
                    ) : null}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      {/* History Tab */}
      {tab === 'history' && (
        <div className="bg-gray-800 rounded-lg border border-gray-700 p-4">
          {history.length === 0 ? (
            <p className="text-gray-500 text-center py-8">No transfers yet</p>
          ) : (
            <div className="space-y-2">
              {history.map(t => (
                <div key={t.id} className="flex items-center justify-between py-2 border-b border-gray-700/50">
                  <span className="text-sm">Player #{t.playerId}</span>
                  <span className="text-sm text-gray-400">{t.round}</span>
                  <span className="text-sm font-medium">£{(t.fee / 1_000_000).toFixed(1)}M</span>
                </div>
              ))}
            </div>
          )}
        </div>
      )}
    </div>
  );
}

function PlayerMarketCard({ player, onBuy, canBuy }: { player: Player; onBuy: () => void; canBuy: boolean }) {
  return (
    <div className="bg-gray-900 rounded-lg p-4 border border-gray-700 hover:border-gray-500 transition-colors">
      <div className="flex items-start justify-between mb-2">
        <div>
          <div className="font-medium">{player.firstName} {player.lastName}</div>
          <div className="text-xs text-gray-400">{player.nationality} · {player.age} yrs</div>
        </div>
        <div className="text-right">
          <div className="text-xl font-bold">{player.overallRating}</div>
          <div className="text-xs text-gray-400">{player.position}</div>
        </div>
      </div>

      {/* Mini stat bars */}
      <div className="grid grid-cols-3 gap-x-3 gap-y-1 text-xs mb-3">
        <MiniStat label="PAC" value={player.pace} />
        <MiniStat label="SHO" value={player.shooting} />
        <MiniStat label="PAS" value={player.passing} />
        <MiniStat label="DRI" value={player.dribbling} />
        <MiniStat label="DEF" value={player.defending} />
        <MiniStat label="PHY" value={player.physical} />
      </div>

      <div className="flex items-center justify-between pt-2 border-t border-gray-700">
        <span className="font-medium text-sm">£{(player.marketValue / 1_000_000).toFixed(1)}M</span>
        <button
          onClick={onBuy}
          disabled={!canBuy}
          className="bg-indigo-600 hover:bg-indigo-700 text-white text-xs px-3 py-1.5 rounded font-medium disabled:opacity-50 disabled:cursor-not-allowed transition-colors"
        >
          Buy
        </button>
      </div>
    </div>
  );
}

function MiniStat({ label, value }: { label: string; value: number }) {
  const color = value >= 80 ? 'bg-green-500' : value >= 65 ? 'bg-yellow-500' : 'bg-red-500';
  return (
    <div className="flex items-center gap-1">
      <span className="text-gray-500 w-7">{label}</span>
      <div className="flex-1 h-1.5 bg-gray-700 rounded-full overflow-hidden">
        <div className={`h-full rounded-full ${color}`} style={{ width: `${value}%` }}></div>
      </div>
      <span className="w-5 text-right text-gray-300">{value}</span>
    </div>
  );
}

function StatusBadge({ status }: { status: string }) {
  const styles = {
    AVAILABLE: 'bg-green-900/50 text-green-300',
    TRANSFER_LISTED: 'bg-blue-900/50 text-blue-300',
    INJURED: 'bg-orange-900/50 text-orange-300',
    SUSPENDED: 'bg-red-900/50 text-red-300',
  }[status] ?? 'bg-gray-700 text-gray-300';

  return (
    <span className={`text-xs px-2 py-0.5 rounded ${styles}`}>
      {status.replace('_', ' ')}
    </span>
  );
}
