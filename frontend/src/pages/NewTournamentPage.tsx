import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useGame } from '@/contexts/GameContext';
import { api } from '@/api/client';
import { Club, Tournament } from '@/types';

interface ClubSelection {
  index: number;
  name: string;
  badge: string;
  reputation: number;
}

// Pre-defined clubs matching the backend TeamGenerator
const AVAILABLE_CLUBS: ClubSelection[] = [
  { index: 0, name: "FC Stellaris", badge: "⭐", reputation: 5 },
  { index: 1, name: "Dynamo Voss", badge: "⚡", reputation: 5 },
  { index: 2, name: "Atletico Ferro", badge: "🔴", reputation: 5 },
  { index: 3, name: "Inter Nordica", badge: "🔵", reputation: 5 },
  { index: 4, name: "Olympique Lumière", badge: "🟡", reputation: 4 },
  { index: 5, name: "Sporting Kastell", badge: "🟢", reputation: 4 },
  { index: 6, name: "Red Star Valko", badge: "🌟", reputation: 4 },
  { index: 7, name: "Borussia Stein", badge: "🟠", reputation: 4 },
  { index: 8, name: "FC Zephyr", badge: "💨", reputation: 4 },
  { index: 9, name: "Rapid Solberg", badge: "🏃", reputation: 4 },
  { index: 10, name: "Partizan Nova", badge: "⚔️", reputation: 4 },
  { index: 11, name: "Celtic Varden", badge: "🍀", reputation: 4 },
  { index: 12, name: "Valencia Oceano", badge: "🌊", reputation: 3 },
  { index: 13, name: "FC Kronos", badge: "⏰", reputation: 3 },
  { index: 14, name: "Hertha Wald", badge: "🌲", reputation: 3 },
  { index: 15, name: "Ajax Koraal", badge: "🐚", reputation: 3 },
  { index: 16, name: "Fiorentina Sole", badge: "☀️", reputation: 3 },
  { index: 17, name: "Sparta Drakov", badge: "🐉", reputation: 3 },
  { index: 18, name: "Benfica Porto", badge: "🦅", reputation: 3 },
  { index: 19, name: "Malmö Frost", badge: "❄️", reputation: 3 },
  { index: 20, name: "Slavia Brno", badge: "🏰", reputation: 3 },
  { index: 21, name: "Galatasaray Est", badge: "🦁", reputation: 3 },
  { index: 22, name: "Dinamo Riga", badge: "💎", reputation: 3 },
  { index: 23, name: "FC Aurelia", badge: "👑", reputation: 3 },
  { index: 24, name: "Steaua Lux", badge: "💫", reputation: 2 },
  { index: 25, name: "Lazio Montagna", badge: "🏔️", reputation: 2 },
  { index: 26, name: "Fenerbahce Nox", badge: "🌙", reputation: 2 },
  { index: 27, name: "Shakhtar Volga", badge: "⛏️", reputation: 2 },
  { index: 28, name: "Marseille Azur", badge: "🌀", reputation: 2 },
  { index: 29, name: "Porto Estrela", badge: "✨", reputation: 1 },
  { index: 30, name: "Basel Alpin", badge: "🏔️", reputation: 1 },
  { index: 31, name: "Legia Orion", badge: "🌌", reputation: 1 },
];

function StarRating({ stars }: { stars: number }) {
  return (
    <span className="text-yellow-400">
      {'★'.repeat(stars)}{'☆'.repeat(5 - stars)}
    </span>
  );
}

export default function NewTournamentPage() {
  const [step, setStep] = useState<'select' | 'loading'>('select');
  const [selectedIndex, setSelectedIndex] = useState<number | null>(null);
  const [error, setError] = useState<string | null>(null);
  const { setTournament, setUserClub } = useGame();
  const navigate = useNavigate();

  const handleStart = async () => {
    if (selectedIndex === null) return;
    setStep('loading');
    setError(null);

    try {
      const tournament = await api.createTournament('EU Cup 2026', selectedIndex) as Tournament;
      setTournament(tournament);

      // Fetch user club
      const clubs = await api.getClubs(tournament.id) as Club[];
      const userClub = clubs.find(c => c.userManaged);
      if (userClub) setUserClub(userClub);

      navigate('/');
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Failed to create tournament');
      setStep('select');
    }
  };

  if (step === 'loading') {
    return (
      <div className="text-center py-20">
        <div className="animate-spin text-4xl mb-4">⚽</div>
        <h2 className="text-2xl font-bold mb-2">Generating Tournament...</h2>
        <p className="text-gray-400">Creating 32 teams with 800+ players</p>
      </div>
    );
  }

  return (
    <div className="space-y-6">
      <div className="text-center">
        <h2 className="text-3xl font-bold mb-2">⚽ EU Cup 2026</h2>
        <p className="text-gray-400">Choose your club</p>
      </div>

      {error && (
        <div className="bg-red-900/50 border border-red-500 text-red-200 px-4 py-3 rounded-lg text-center">
          {error}
        </div>
      )}

      <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-3">
        {AVAILABLE_CLUBS.map((club) => (
          <button
            key={club.index}
            onClick={() => setSelectedIndex(club.index)}
            className={`p-4 rounded-lg border-2 text-left transition-all ${
              selectedIndex === club.index
                ? 'border-indigo-500 bg-indigo-900/30'
                : 'border-gray-700 bg-gray-800 hover:border-gray-500'
            }`}
          >
            <div className="text-2xl mb-1">{club.badge}</div>
            <div className="font-medium text-sm">{club.name}</div>
            <StarRating stars={club.reputation} />
          </button>
        ))}
      </div>

      <div className="text-center pt-4">
        <button
          onClick={handleStart}
          disabled={selectedIndex === null}
          className={`px-8 py-3 rounded-lg text-lg font-medium transition-colors ${
            selectedIndex !== null
              ? 'bg-indigo-600 hover:bg-indigo-700 text-white'
              : 'bg-gray-700 text-gray-500 cursor-not-allowed'
          }`}
        >
          Start Tournament
        </button>
      </div>
    </div>
  );
}
