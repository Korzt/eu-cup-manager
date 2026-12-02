import { useState, useCallback, useEffect, useRef } from 'react';
import { MatchEvent } from '@/types';
import { api } from '@/api/client';
import { StreamStatus, watchMatch } from '@/lib/matchStream';

interface UseMatchStreamReturn {
  events: MatchEvent[];
  status: StreamStatus;
  start: () => void;
}

export function useMatchStream(matchId: number | null): UseMatchStreamReturn {
  const [events, setEvents] = useState<MatchEvent[]>([]);
  const [status, setStatus] = useState<StreamStatus>('idle');
  const stop = useRef<(() => void) | null>(null);

  const start = useCallback(() => {
    if (!matchId) return;
    stop.current?.();
    setEvents([]);
    stop.current = watchMatch({
      matchId,
      kickoff: api.kickoff,
      openSource: (url) => new EventSource(url),
      onEvent: (event) => setEvents(prev => [...prev, event]),
      onStatus: setStatus,
    });
  }, [matchId]);

  // Stop watching when leaving the page
  useEffect(() => () => stop.current?.(), []);

  return { events, status, start };
}
