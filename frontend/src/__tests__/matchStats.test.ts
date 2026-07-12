import { describe, it, expect } from 'vitest';
import { MatchEvent } from '../types';

// Extracted stat computation logic from MatchPage for testing
function computeStats(events: MatchEvent[], homeName: string, awayName: string) {
  const stats = {
    homeShots: 0, awayShots: 0,
    homeShotsOnTarget: 0, awayShotsOnTarget: 0,
    homeFouls: 0, awayFouls: 0,
    homeYellows: 0, awayYellows: 0,
    homeReds: 0, awayReds: 0,
  };

  for (const e of events) {
    const homeInParens = e.description.includes(`(${homeName})`);
    const awayInParens = e.description.includes(`(${awayName})`);

    switch (e.eventType) {
      case 'GOAL':
        if (homeInParens) { stats.homeShots++; stats.homeShotsOnTarget++; }
        else if (awayInParens) { stats.awayShots++; stats.awayShotsOnTarget++; }
        break;
      case 'SHOT_SAVED':
        if (homeInParens && awayInParens) {
          const effortPart = e.description.split('!')[1] ?? '';
          if (effortPart.includes(`(${homeName})`)) { stats.homeShots++; stats.homeShotsOnTarget++; }
          else { stats.awayShots++; stats.awayShotsOnTarget++; }
        } else if (homeInParens) { stats.homeShots++; stats.homeShotsOnTarget++; }
        else if (awayInParens) { stats.awayShots++; stats.awayShotsOnTarget++; }
        break;
      case 'SHOT_MISSED':
        if (homeInParens) { stats.homeShots++; }
        else if (awayInParens) { stats.awayShots++; }
        break;
      case 'FOUL':
        if (homeInParens) stats.homeFouls++; else if (awayInParens) stats.awayFouls++;
        break;
      case 'YELLOW_CARD':
        if (homeInParens) stats.homeYellows++; else if (awayInParens) stats.awayYellows++;
        break;
      case 'RED_CARD':
        if (homeInParens) stats.homeReds++; else if (awayInParens) stats.awayReds++;
        break;
    }
  }
  return stats;
}

const HOME = 'FC Stellaris';
const AWAY = 'Dynamo Voss';

describe('Match stats computation', () => {
  it('counts goals as shots on target for correct team', () => {
    const events: MatchEvent[] = [
      { minute: 23, eventType: 'GOAL', description: `⚽ 23' — GOAL! Smith (${HOME}) scores! ${HOME} 1 - 0 ${AWAY}`, playerId: 1, assistPlayerId: 2 },
    ];

    const stats = computeStats(events, HOME, AWAY);
    expect(stats.homeShots).toBe(1);
    expect(stats.homeShotsOnTarget).toBe(1);
    expect(stats.awayShots).toBe(0);
  });

  it('attributes shot saved to the shooting team', () => {
    const events: MatchEvent[] = [
      { minute: 30, eventType: 'SHOT_SAVED', description: `🧤 30' — Great save by Keeper (${AWAY})! Smith (${HOME})'s effort denied.`, playerId: 10, assistPlayerId: 1 },
    ];

    const stats = computeStats(events, HOME, AWAY);
    // Home team took the shot (it was saved)
    expect(stats.homeShots).toBe(1);
    expect(stats.homeShotsOnTarget).toBe(1);
    expect(stats.awayShots).toBe(0);
  });

  it('attributes shot missed to correct team', () => {
    const events: MatchEvent[] = [
      { minute: 55, eventType: 'SHOT_MISSED', description: `💨 55' — Jones (${AWAY}) fires wide!`, playerId: 3, assistPlayerId: null },
    ];

    const stats = computeStats(events, HOME, AWAY);
    expect(stats.awayShots).toBe(1);
    expect(stats.awayShotsOnTarget).toBe(0);
    expect(stats.homeShots).toBe(0);
  });

  it('counts fouls for correct team', () => {
    const events: MatchEvent[] = [
      { minute: 15, eventType: 'FOUL', description: `⚠️ 15' — Foul by Mueller (${HOME})`, playerId: 5, assistPlayerId: null },
      { minute: 33, eventType: 'FOUL', description: `⚠️ 33' — Foul by Garcia (${AWAY})`, playerId: 6, assistPlayerId: null },
      { minute: 67, eventType: 'FOUL', description: `⚠️ 67' — Foul by Schmidt (${HOME})`, playerId: 7, assistPlayerId: null },
    ];

    const stats = computeStats(events, HOME, AWAY);
    expect(stats.homeFouls).toBe(2);
    expect(stats.awayFouls).toBe(1);
  });

  it('counts yellow and red cards', () => {
    const events: MatchEvent[] = [
      { minute: 40, eventType: 'YELLOW_CARD', description: `🟨 40' — Mueller (${HOME}) is booked.`, playerId: 5, assistPlayerId: null },
      { minute: 72, eventType: 'RED_CARD', description: `🟥 72' — Garcia (${AWAY}) receives a second yellow! Sent off!`, playerId: 6, assistPlayerId: null },
    ];

    const stats = computeStats(events, HOME, AWAY);
    expect(stats.homeYellows).toBe(1);
    expect(stats.awayReds).toBe(1);
  });

  it('handles match with no events', () => {
    const stats = computeStats([], HOME, AWAY);
    expect(stats.homeShots).toBe(0);
    expect(stats.awayShots).toBe(0);
    expect(stats.homeFouls).toBe(0);
  });

  it('handles multiple events correctly', () => {
    const events: MatchEvent[] = [
      { minute: 10, eventType: 'SHOT_MISSED', description: `💨 10' — Smith (${HOME}) fires wide!`, playerId: 1, assistPlayerId: null },
      { minute: 20, eventType: 'SHOT_SAVED', description: `🧤 20' — Great save by GK (${HOME})! Jones (${AWAY})'s effort denied.`, playerId: 10, assistPlayerId: 3 },
      { minute: 35, eventType: 'GOAL', description: `⚽ 35' — GOAL! Smith (${HOME}) scores! ${HOME} 1 - 0 ${AWAY}`, playerId: 1, assistPlayerId: 2 },
      { minute: 50, eventType: 'GOAL', description: `⚽ 50' — GOAL! Jones (${AWAY}) scores! ${HOME} 1 - 1 ${AWAY}`, playerId: 3, assistPlayerId: 4 },
      { minute: 60, eventType: 'SHOT_MISSED', description: `💨 60' — Jones (${AWAY}) fires wide!`, playerId: 3, assistPlayerId: null },
    ];

    const stats = computeStats(events, HOME, AWAY);
    // Home: 1 miss + 1 goal = 2 shots, 1 on target
    expect(stats.homeShots).toBe(2);
    expect(stats.homeShotsOnTarget).toBe(1);
    // Away: 1 save + 1 goal + 1 miss = 3 shots, 2 on target
    expect(stats.awayShots).toBe(3);
    expect(stats.awayShotsOnTarget).toBe(2);
  });
});
