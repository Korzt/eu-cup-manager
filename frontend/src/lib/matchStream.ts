import { MatchEvent } from '@/types';

export type StreamStatus = 'idle' | 'connecting' | 'live' | 'reconnecting' | 'finished' | 'error';

/** The parts of EventSource the stream uses, so tests can supply a fake. */
export interface EventSourceLike {
  readyState: number;
  addEventListener(type: string, listener: (e: MessageEvent) => void): void;
  close(): void;
}

export interface MatchStreamOptions {
  matchId: number;
  kickoff: (matchId: number) => Promise<unknown>;
  openSource: (url: string) => EventSourceLike;
  onEvent: (event: MatchEvent) => void;
  onStatus: (status: StreamStatus) => void;
}

const CLOSED = 2; // EventSource.CLOSED

/**
 * Kick off the match (idempotent), then watch it.
 *
 * The server streams stored events with ids. When the connection drops (a backend pod
 * restarts during a rolling update, say), EventSource reconnects by itself and sends
 * Last-Event-ID, so the server sends only what was missed. The stream is closed here only
 * at match-end or when the browser gives up.
 *
 * Returns a function that stops watching.
 */
export function watchMatch(options: MatchStreamOptions): () => void {
  const { matchId, kickoff, openSource, onEvent, onStatus } = options;
  let source: EventSourceLike | null = null;
  let stopped = false;

  onStatus('connecting');
  kickoff(matchId)
    .then(() => {
      if (stopped) return;
      const s = openSource(`/api/matches/${matchId}/live`);
      source = s;

      s.addEventListener('match-event', (e) => {
        onEvent(JSON.parse(e.data) as MatchEvent);
        onStatus('live');
      });

      s.addEventListener('match-end', () => {
        onStatus('finished');
        s.close();
      });

      s.addEventListener('error', () => {
        // CONNECTING: the browser is retrying. CLOSED: it gave up (e.g. an HTTP error).
        onStatus(s.readyState === CLOSED ? 'error' : 'reconnecting');
      });
    })
    .catch(() => {
      if (!stopped) onStatus('error');
    });

  return () => {
    stopped = true;
    source?.close();
  };
}
