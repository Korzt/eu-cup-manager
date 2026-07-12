package com.eucup.model.enums;

public enum TournamentRound {
    R32, R16, QF, SF, FINAL;

    public TournamentRound next() {
        return switch (this) {
            case R32 -> R16;
            case R16 -> QF;
            case QF -> SF;
            case SF -> FINAL;
            case FINAL -> null;
        };
    }

    public int matchCount() {
        return switch (this) {
            case R32 -> 16;
            case R16 -> 8;
            case QF -> 4;
            case SF -> 2;
            case FINAL -> 1;
        };
    }
}
