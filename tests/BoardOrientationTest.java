package com.opencheps.vision;

import com.opencheps.util.Side;

public final class BoardOrientationTest {
    private static void expect(Side expected, char[][] grid) {
        Side actual = BoardOrientation.bottomSide(grid);
        if (actual != expected) throw new AssertionError("Expected " + expected + ", got " + actual);
    }

    private static void expectStart(Side expected, char[][] grid) {
        Side actual = BoardOrientation.startingSide(grid);
        if (actual != expected) throw new AssertionError("Expected opening " + expected + ", got " + actual);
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

        expectStart(Side.WHITE, start);
        expectStart(Side.BLACK, FenBuilder.flip(start));

        char[][] noisy = BoardOrientation.startingGrid(Side.BLACK);
        noisy[0][3] = 'Q';
        noisy[7][4] = 'k';
        noisy[6][0] = '.';
        expectStart(Side.BLACK, noisy);
        noisy[4][3] = 'p';
        expectStart(null, noisy);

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
