package com.opencheps.vision;

import com.opencheps.util.Side;

final class BoardOrientation {
    private BoardOrientation() {}

    // Use the kings and the pawn lines together. In an ambiguous endgame,
    // a king can be on the opposite half, so defer to the manual selection.
    static Side bottomSide(char[][] grid) {
        int whiteKing = -1;
        int blackKing = -1;
        int whiteHomePawns = 0;
        int blackHomePawns = 0;
        int whiteAwayPawns = 0;
        int blackAwayPawns = 0;
        for (int row = 0; row < 8; row++) {
            for (char piece : grid[row]) {
                if (piece == 'K') whiteKing = row;
                if (piece == 'k') blackKing = row;
                if (piece == 'P' && row >= 5) whiteHomePawns++;
                if (piece == 'p' && row <= 2) blackHomePawns++;
                if (piece == 'P' && row <= 2) whiteAwayPawns++;
                if (piece == 'p' && row >= 5) blackAwayPawns++;
            }
        }
        int whiteBelow = whiteHomePawns + blackHomePawns;
        int blackBelow = whiteAwayPawns + blackAwayPawns;
        if (whiteKing >= 5 && blackKing >= 0 && blackKing <= 2 && whiteBelow >= blackBelow + 4) {
            return Side.WHITE;
        }
        if (blackKing >= 5 && whiteKing >= 0 && whiteKing <= 2 && blackBelow >= whiteBelow + 4) {
            return Side.BLACK;
        }
        return null;
    }
}
