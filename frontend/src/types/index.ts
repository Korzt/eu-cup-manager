export interface Club {
  id: number;
  name: string;
  shortName: string;
  badge: string;
  budget: number;
  formation: string;
  reputation: number;
  userManaged: boolean;
  tournamentId: number;
}

export interface Player {
  id: number;
  firstName: string;
  lastName: string;
  age: number;
  nationality: string;
  position: Position;
  overallRating: number;
  pace: number;
  shooting: number;
  passing: number;
  dribbling: number;
  defending: number;
  physical: number;
  marketValue: number;
  weeklySalary: number;
  status: PlayerStatus;
  clubId: number;
  starting: boolean;
  startingPosition: string | null;
}

export interface Tournament {
  id: number;
  name: string;
  currentRound: TournamentRound;
  status: 'IN_PROGRESS' | 'COMPLETED';
  winnerId: number | null;
  transferWindowOpen: boolean;
  seed: number;
}

export interface Match {
  id: number;
  tournamentId: number;
  homeClubId: number;
  awayClubId: number;
  homeScore: number;
  awayScore: number;
  round: TournamentRound;
  status: MatchStatus;
  hasExtraTime: boolean;
  hasPenalties: boolean;
}

export interface MatchEvent {
  minute: number;
  eventType: EventType;
  description: string;
  playerId: number | null;
  assistPlayerId: number | null;
}

export interface Transfer {
  id: number;
  playerId: number;
  fromClubId: number;
  toClubId: number;
  fee: number;
  round: TournamentRound;
  tournamentId: number;
  createdAt: string;
}

export type Position = 'GK' | 'CB' | 'LB' | 'RB' | 'CDM' | 'CM' | 'CAM' | 'LW' | 'RW' | 'ST';
export type PlayerStatus = 'AVAILABLE' | 'TRANSFER_LISTED' | 'INJURED' | 'SUSPENDED';
export type MatchStatus = 'SCHEDULED' | 'IN_PROGRESS' | 'COMPLETED';
export type TournamentRound = 'R32' | 'R16' | 'QF' | 'SF' | 'FINAL';
export type EventType = 'KICK_OFF' | 'GOAL' | 'SHOT_SAVED' | 'SHOT_MISSED' | 'FOUL' | 'YELLOW_CARD' | 'RED_CARD' | 'INJURY' | 'SUBSTITUTION' | 'HALF_TIME' | 'FULL_TIME' | 'EXTRA_TIME_START' | 'PENALTY';
