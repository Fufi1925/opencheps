package com.opencheps.vision;

import com.opencheps.util.Side;

public final class BoardOrientationTest {
    private static void expect(Side expected, char[][] grid) {
        Side actual = BoardOrientation.bottomSide(grid);
        if (actual != expected) throw new AssertionError("Expected " + expected + ", got " + actual);
    }

    private static char[][] board(String... rows) {
        char[][] grid = new char[rows.length][];
        for (int i = 0; i < rows.length; i++) grid[i] = rows[i].toCharArray();
        return grid;
    }

    public static void main(String[] args) {
        char[][] start = board("rnbqkbnr", "pppppppp", "........", "........",
                "........", "........", "PPPPPPPP", "RNBQKBNR");
        expect(Side.WHITE, start);
        expect(Side.BLACK, FenBuilder.flip(start));

        char[][] opening = board("rnbqkbnr", "pppp.ppp", "........", "....p...",
                "....P...", "........", "PPPP.PPP", "RNBQKBNR");
        expect(Side.WHITE, opening);
        expect(Side.BLACK, FenBuilder.flip(opening));

        expect(null, board("....k...", "........", "........", "........",
                "........", "........", "........", "....K..."));
        expect(null, board("....k...", "PPPPPPPP", "........", "........",
                "........", "........", "pppppppp", "....K..."));
        System.out.println("Board orientation checks passed.");
    }
}
