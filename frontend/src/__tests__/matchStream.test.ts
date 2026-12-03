import { describe, it, expect, vi } from 'vitest';
import { EventSourceLike, StreamStatus, watchMatch } from '../lib/matchStream';
import { MatchEvent } from '../types';

class FakeEventSource implements EventSourceLike {
  readyState = 0; // CONNECTING
  closed = false;
  private listeners = new Map<string, ((e: MessageEvent) => void)[]>();

  constructor(public url: string) {}

  addEventListener(type: string, listener: (e: MessageEvent) => void) {
    this.listeners.set(type, [...(this.listeners.get(type) ?? []), listener]);
  }

  close() {
    this.closed = true;
    this.readyState = 2;
  }

  emit(type: string, data: unknown) {
    this.readyState = 1; // OPEN
    const event = { data: JSON.stringify(data) } as MessageEvent;
    this.listeners.get(type)?.forEach(l => l(event));
  }

  fail(readyState: number) {
    this.readyState = readyState;
    this.listeners.get('error')?.forEach(l => l({} as MessageEvent));
  }
}

const kickOff: MatchEvent = { minute: 0, eventType: 'KICK_OFF', description: 'Kick-off', playerId: null, assistPlayerId: null };

function setup(kickoff: (id: number) => Promise<unknown> = () => Promise.resolve({})) {
  const sources: FakeEventSource[] = [];
  const statuses: StreamStatus[] = [];
  const events: MatchEvent[] = [];
  const stop = watchMatch({
    matchId: 7,
    kickoff,
    openSource: (url) => {
      const s = new FakeEventSource(url);
      sources.push(s);
      return s;
    },
    onEvent: (e) => events.push(e),
    onStatus: (s) => statuses.push(s),
  });
  return { sources, statuses, events, stop };
}

const last = <T>(items: T[]): T | undefined => items[items.length - 1];

const flush = () => new Promise(resolve => setTimeout(resolve, 0));

describe('watchMatch', () => {
  it('kicks off before opening the stream', async () => {
    const kickoff = vi.fn(() => Promise.resolve({}));
    const { sources } = setup(kickoff);

    expect(kickoff).toHaveBeenCalledWith(7);
    expect(sources).toHaveLength(0);
    await flush();
    expect(sources).toHaveLength(1);
    expect(sources[0].url).toBe('/api/matches/7/live');
  });

  it('collects events and finishes on match-end', async () => {
    const { sources, statuses, events } = setup();
    await flush();

    sources[0].emit('match-event', kickOff);
    sources[0].emit('match-end', { homeScore: 1, awayScore: 0 });

    expect(events).toEqual([kickOff]);
    expect(statuses).toEqual(['connecting', 'live', 'finished']);
    expect(sources[0].closed).toBe(true);
  });

  it('keeps the stream open while the browser reconnects', async () => {
    const { sources, statuses, events } = setup();
    await flush();

    sources[0].emit('match-event', kickOff);
    sources[0].fail(0); // CONNECTING: EventSource is retrying with Last-Event-ID

    expect(last(statuses)).toBe('reconnecting');
    expect(sources[0].closed).toBe(false);

    sources[0].emit('match-event', { ...kickOff, minute: 3, eventType: 'FOUL' });
    expect(last(statuses)).toBe('live');
    expect(events).toHaveLength(2);
  });

  it('reports an error when the browser gives up', async () => {
    const { sources, statuses } = setup();
    await flush();

    sources[0].fail(2); // CLOSED
    expect(last(statuses)).toBe('error');
  });

  it('reports an error when kickoff fails, without opening a stream', async () => {
    const { sources, statuses } = setup(() => Promise.reject(new Error('HTTP 500')));
    await flush();

    expect(statuses).toEqual(['connecting', 'error']);
    expect(sources).toHaveLength(0);
  });

  it('stop() closes the stream', async () => {
    const { sources, stop } = setup();
    await flush();

    stop();
    expect(sources[0].closed).toBe(true);
  });
});
