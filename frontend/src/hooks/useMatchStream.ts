import { useState, useCallback } from 'react';
import { MatchEvent } from '@/types';

interface UseMatchStreamReturn {
  events: MatchEvent[];
  status: 'idle' | 'connecting' | 'live' | 'finished' | 'error';
  start: () => void;
}

export function useMatchStream(matchId: number | null): UseMatchStreamReturn {
  const [events, setEvents] = useState<MatchEvent[]>([]);
  const [status, setStatus] = useState<'idle' | 'connecting' | 'live' | 'finished' | 'error'>('idle');

  const start = useCallback(() => {
    if (!matchId) return;
    setEvents([]);
    setStatus('connecting');

    const source = new EventSource(`/api/matches/${matchId}/live`);

    source.addEventListener('match-event', (e) => {
      const event: MatchEvent = JSON.parse(e.data);
      setEvents(prev => [...prev, event]);
      setStatus('live');
    });

    source.addEventListener('match-end', () => {
      setStatus('finished');
      source.close();
    });

    source.onerror = () => {
      setStatus('error');
      source.close();
    };
  }, [matchId]);

  return { events, status, start };
}
