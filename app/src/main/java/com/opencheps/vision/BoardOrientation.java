package com.opencheps.vision;

import com.opencheps.util.Side;

public final class BoardOrientation {
    private BoardOrientation() {}

    public static char[][] startingGrid(Side side) {
        char[][] white = {
            "rnbqkbnr".toCharArray(), "pppppppp".toCharArray(),
            "........".toCharArray(), "........".toCharArray(),
            "........".toCharArray(), "........".toCharArray(),
            "PPPPPPPP".toCharArray(), "RNBQKBNR".toCharArray()
        };
        return side == Side.BLACK ? FenBuilder.flip(white) : white;
    }

    // Only the opening has two intact pawn lines and an empty middle.
    // Allow a few confused back-rank pieces, but require a real colour signal.
    public static Side startingSide(char[][] grid) {
        for (int row = 2; row <= 5; row++) {
            for (char piece : grid[row]) if (piece != '.') return null;
        }
        for (Side side : Side.values()) {
            char[][] expected = startingGrid(side);
            int topPawns = matches(grid[1], expected[1]);
            int bottomPawns = matches(grid[6], expected[6]);
            if (topPawns >= 7 && bottomPawns >= 7
                    && matches(grid[0], expected[0]) >= 6
                    && matches(grid[7], expected[7]) >= 6) return side;
        }
        return null;
    }

    private static int matches(char[] first, char[] second) {
        int count = 0;
        for (int i = 0; i < first.length; i++) if (first[i] == second[i]) count++;
        return count;
    }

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
