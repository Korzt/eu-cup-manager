import { describe, it, expect } from 'vitest';
import { MatchEvent } from '../types';

// Extracted scoring logic from MatchPage for testing
function countGoals(events: MatchEvent[], teamName: string): number {
  return events.filter(e =>
    e.eventType === 'GOAL' && e.description.includes(`(${teamName}) scores`)
  ).length;
}

function countPenaltyGoals(events: MatchEvent[], teamName: string): number {
  return events.filter(e =>
    e.eventType === 'PENALTY' && e.description.includes(teamName) && e.description.includes('✅')
  ).length;
}

function totalScore(events: MatchEvent[], teamName: string): number {
  return countGoals(events, teamName) + countPenaltyGoals(events, teamName);
}

describe('Goal counting', () => {
  const homeTeam = 'FC Stellaris';
  const awayTeam = 'Dynamo Voss';

  it('counts home goals correctly', () => {
    const events: MatchEvent[] = [
      { minute: 23, eventType: 'GOAL', description: `⚽ 23' — GOAL! Smith (${homeTeam}) scores! ${homeTeam} 1 - 0 ${awayTeam}`, playerId: 1, assistPlayerId: 2 },
      { minute: 45, eventType: 'GOAL', description: `⚽ 45' — GOAL! Jones (${awayTeam}) scores! ${homeTeam} 1 - 1 ${awayTeam}`, playerId: 3, assistPlayerId: 4 },
      { minute: 78, eventType: 'GOAL', description: `⚽ 78' — GOAL! Smith (${homeTeam}) scores! ${homeTeam} 2 - 1 ${awayTeam}`, playerId: 1, assistPlayerId: 5 },
    ];

    expect(countGoals(events, homeTeam)).toBe(2);
    expect(countGoals(events, awayTeam)).toBe(1);
  });

  it('returns 0 for no goals', () => {
    const events: MatchEvent[] = [
      { minute: 0, eventType: 'KICK_OFF', description: `⚽ Kick-off! ${homeTeam} vs ${awayTeam}`, playerId: null, assistPlayerId: null },
      { minute: 15, eventType: 'FOUL', description: `⚠️ 15' — Foul by Mueller (${homeTeam})`, playerId: 1, assistPlayerId: null },
    ];

    expect(countGoals(events, homeTeam)).toBe(0);
    expect(countGoals(events, awayTeam)).toBe(0);
  });

  it('does not count shot saved as goal', () => {
    const events: MatchEvent[] = [
      { minute: 30, eventType: 'SHOT_SAVED', description: `🧤 30' — Great save by Keeper! Smith (${homeTeam})'s effort denied.`, playerId: 10, assistPlayerId: 1 },
    ];

    expect(countGoals(events, homeTeam)).toBe(0);
  });

  it('does not double-count when team name appears in score text', () => {
    // This was the original bug: description contains both team names
    const events: MatchEvent[] = [
      { minute: 55, eventType: 'GOAL', description: `⚽ 55' — GOAL! Garcia (${awayTeam}) scores! ${homeTeam} 0 - 1 ${awayTeam}`, playerId: 7, assistPlayerId: 8 },
    ];

    expect(countGoals(events, homeTeam)).toBe(0); // Home team did NOT score
    expect(countGoals(events, awayTeam)).toBe(1); // Away team scored
  });
});

describe('Penalty goal counting', () => {
  const homeTeam = 'FC Stellaris';
  const awayTeam = 'Dynamo Voss';

  it('counts penalty goals separately', () => {
    const events: MatchEvent[] = [
      { minute: 45, eventType: 'GOAL', description: `⚽ 45' — GOAL! Smith (${homeTeam}) scores! ${homeTeam} 1 - 0 ${awayTeam}`, playerId: 1, assistPlayerId: 2 },
      { minute: 80, eventType: 'GOAL', description: `⚽ 80' — GOAL! Jones (${awayTeam}) scores! ${homeTeam} 1 - 1 ${awayTeam}`, playerId: 3, assistPlayerId: 4 },
      { minute: 121, eventType: 'PENALTY', description: `✅ ${homeTeam} — Mueller scores! (1-0)`, playerId: 5, assistPlayerId: null },
      { minute: 121, eventType: 'PENALTY', description: `❌ ${awayTeam} — Garcia misses! (1-0)`, playerId: 6, assistPlayerId: null },
      { minute: 122, eventType: 'PENALTY', description: `✅ ${homeTeam} — Smith scores! (2-0)`, playerId: 1, assistPlayerId: null },
      { minute: 122, eventType: 'PENALTY', description: `✅ ${awayTeam} — Jones scores! (2-1)`, playerId: 3, assistPlayerId: null },
    ];

    expect(countGoals(events, homeTeam)).toBe(1);
    expect(countGoals(events, awayTeam)).toBe(1);
    expect(countPenaltyGoals(events, homeTeam)).toBe(2);
    expect(countPenaltyGoals(events, awayTeam)).toBe(1);
    expect(totalScore(events, homeTeam)).toBe(3); // 1 goal + 2 pens
    expect(totalScore(events, awayTeam)).toBe(2); // 1 goal + 1 pen
  });

  it('does not count missed penalties', () => {
    const events: MatchEvent[] = [
      { minute: 121, eventType: 'PENALTY', description: `❌ ${homeTeam} — Mueller misses! (0-0)`, playerId: 5, assistPlayerId: null },
    ];

    expect(countPenaltyGoals(events, homeTeam)).toBe(0);
  });
});
