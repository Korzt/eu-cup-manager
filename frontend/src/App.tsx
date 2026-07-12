import { BrowserRouter, Routes, Route, NavLink, useNavigate } from 'react-router-dom';
import { GameProvider, useGame } from '@/contexts/GameContext';
import HomePage from '@/pages/HomePage';
import SquadPage from '@/pages/SquadPage';
import TransferPage from '@/pages/TransferPage';
import MatchPage from '@/pages/MatchPage';
import NewTournamentPage from '@/pages/NewTournamentPage';
import StatsPage from '@/pages/StatsPage';
import clsx from 'clsx';

function NavBar() {
  const { tournament, reset } = useGame();
  const navigate = useNavigate();

  const handleNewTournament = () => {
    if (tournament) {
      if (!window.confirm('Start a new tournament? Current progress will be lost.')) return;
    }
    reset();
    navigate('/new');
  };

  const linkClass = ({ isActive }: { isActive: boolean }) =>
    clsx(
      'px-4 py-2 rounded-lg font-medium transition-colors',
      isActive ? 'bg-indigo-600 text-white' : 'text-gray-300 hover:bg-gray-700'
    );

  return (
    <nav className="bg-gray-800 border-b border-gray-700 px-6 py-3">
      <div className="max-w-7xl mx-auto flex items-center justify-between">
        <NavLink to="/" className="text-xl font-bold text-indigo-400 hover:text-indigo-300">
          ⚽ EU Cup
        </NavLink>
        <div className="flex gap-2">
          <NavLink to="/" className={linkClass} end>Home</NavLink>
          <NavLink to="/squad" className={linkClass}>Squad</NavLink>
          <NavLink to="/transfers" className={linkClass}>Transfers</NavLink>
          <NavLink to="/stats" className={linkClass}>Stats</NavLink>
        </div>
        <button
          onClick={handleNewTournament}
          className="text-sm px-3 py-1.5 rounded-lg bg-gray-700 hover:bg-gray-600 text-gray-300 hover:text-white transition-colors"
        >
          🔄 New Tournament
        </button>
      </div>
    </nav>
  );
}

export default function App() {
  return (
    <GameProvider>
      <BrowserRouter>
        <div className="min-h-screen bg-gray-900 text-white">
          <NavBar />
          <main className="max-w-7xl mx-auto px-6 py-8">
            <Routes>
              <Route path="/" element={<HomePage />} />
              <Route path="/new" element={<NewTournamentPage />} />
              <Route path="/squad" element={<SquadPage />} />
              <Route path="/transfers" element={<TransferPage />} />
              <Route path="/stats" element={<StatsPage />} />
              <Route path="/match/:id" element={<MatchPage />} />
            </Routes>
          </main>
        </div>
      </BrowserRouter>
    </GameProvider>
  );
}
