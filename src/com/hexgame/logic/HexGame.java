package com.hexgame.logic;

import java.util.*;

public class HexGame {
    public enum Player {
        NONE, RED, BLUE
    }

    private final int size;
    private final Player[][] board;
    private Player currentPlayer;
    private Player winner;
    private Player humanPlayer; // Track which color the human is playing

    public HexGame(int size) {
        this.size = size;
        this.board = new Player[size][size];
        this.humanPlayer = Player.RED; // Default human is Red
        reset();
    }

    public int getSize() {
        return size;
    }

    public Player[][] getBoard() {
        return board;
    }

    public Player getCurrentPlayer() {
        return currentPlayer;
    }

    public Player getWinner() {
        return winner;
    }

    public Player getHumanPlayer() {
        return humanPlayer;
    }

    public Player getAIPlayer() {
        if (humanPlayer == Player.RED)
            return Player.BLUE;
        if (humanPlayer == Player.BLUE)
            return Player.RED;
        return Player.NONE;
    }

    public void setHumanPlayer(Player player) {
        this.humanPlayer = player;
    }

    public boolean makeMove(int r, int c) {
        if (winner != Player.NONE || r < 0 || r >= size || c < 0 || c >= size || board[r][c] != Player.NONE) {
            return false;
        }

        board[r][c] = currentPlayer;
        if (checkWin(r, c, currentPlayer)) {
            winner = currentPlayer;
        } else {
            currentPlayer = (currentPlayer == Player.RED) ? Player.BLUE : Player.RED;
        }
        return true;
    }

    public boolean checkWin(int r, int c, Player player) {
        return checkWin(this.board, player);
    }

    public boolean checkWin(Player[][] board, Player player) {
        if (player == Player.NONE)
            return false;

        boolean[][] visited = new boolean[size][size];
        Queue<int[]> queue = new LinkedList<>();

        // Start BFS from all pieces on the starting edge
        if (player == Player.RED) {
            // RED: Top edge (r=0) to Bottom edge (r=size-1)
            for (int j = 0; j < size; j++) {
                if (board[0][j] == Player.RED) {
                    queue.add(new int[] { 0, j });
                    visited[0][j] = true;
                }
            }
        } else {
            // BLUE: Left edge (c=0) to Right edge (c=size-1)
            for (int i = 0; i < size; i++) {
                if (board[i][0] == Player.BLUE) {
                    queue.add(new int[] { i, 0 });
                    visited[i][0] = true;
                }
            }
        }

        // Correct neighbors for the current diamond-shaped geometry:
        int[][] directions = {
                { -1, 0 }, { 1, 0 },
                { 0, -1 }, { 0, 1 },
                { -1, -1 }, { 1, 1 }
        };

        while (!queue.isEmpty()) {
            int[] curr = queue.poll();
            int currR = curr[0];
            int currC = curr[1];

            // Check if we've reached the target edge
            if (player == Player.RED && currR == size - 1)
                return true;
            if (player == Player.BLUE && currC == size - 1)
                return true;

            for (int[] d : directions) {
                int nextR = currR + d[0];
                int nextC = currC + d[1];

                if (nextR >= 0 && nextR < size && nextC >= 0 && nextC < size &&
                        board[nextR][nextC] == player && !visited[nextR][nextC]) {
                    visited[nextR][nextC] = true;
                    queue.add(new int[] { nextR, nextC });
                }
            }
        }
        return false;
    }

    public void reset() {
        for (int i = 0; i < size; i++) {
            Arrays.fill(board[i], Player.NONE);
        }
        currentPlayer = Player.RED; // Red always starts in Hex
        winner = Player.NONE;
    }
}
