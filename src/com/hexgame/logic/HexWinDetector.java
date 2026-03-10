package com.hexgame.logic;

/**
 * ════════════════════════════════════════════════════════════════
 *  HexWinDetector — Union-Find (DSU) Win Detection with Rollback
 * ════════════════════════════════════════════════════════════════
 *
 *  WHY DSU INSTEAD OF BFS/DFS?
 *  ─────────────────────────────────────────────────────────────
 *  Old approach (checkWin via BFS/DFS):
 *    • O(N²) per check — scans the whole board every time
 *    • Called N² times inside evaluateMove() → O(N⁴) per turn
 *
 *  New approach (DSU with path compression + union by rank):
 *    • O(α(N²)) per place/check — α is the inverse-Ackermann
 *      function, effectively O(1) for any realistic N
 *    • Win state is always current — no re-scan needed
 *    • Rollback support → works seamlessly with minimax backtracking
 *
 * ════════════════════════════════════════════════════════════════
 *  DP STRUCTURE
 * ════════════════════════════════════════════════════════════════
 *
 *  The DSU IS a DP table. Its recurrence is:
 *
 *    parent[x] = x                            (base case: each node is its own root)
 *    parent[x] = find(parent[x])              (inductive step: path compression)
 *
 *  The "value" being computed for each node x is:
 *    dp[x] = root representative of x's connected component
 *
 *  Win condition (computed in O(α) from the DP table):
 *    RED  wins iff dp[VIRTUAL_RED_TOP]    == dp[VIRTUAL_RED_BOTTOM]
 *    BLUE wins iff dp[VIRTUAL_BLUE_LEFT]  == dp[VIRTUAL_BLUE_RIGHT]
 *
 * ════════════════════════════════════════════════════════════════
 *  NODE LAYOUT  (N = board side length)
 * ════════════════════════════════════════════════════════════════
 *
 *   Cell (r, c)      →  index  r * N + c          [0 … N²-1]
 *   VIRTUAL_RED_TOP  →  N²                         (RED's top edge)
 *   VIRTUAL_RED_BOT  →  N² + 1                     (RED's bottom edge)
 *   VIRTUAL_BLU_LEFT →  N² + 2                     (BLUE's left edge)
 *   VIRTUAL_BLU_RIGHT→  N² + 3                     (BLUE's right edge)
 *
 *  RED  must connect row 0 → row N-1   (top  → bottom)
 *  BLUE must connect col 0 → col N-1   (left → right)
 *
 * ════════════════════════════════════════════════════════════════
 *  ROLLBACK (for minimax backtracking)
 * ════════════════════════════════════════════════════════════════
 *
 *  Path compression would make rollback impossible (it rewrites
 *  parent[] entries that aren't part of the current union).
 *  Therefore we use UNION BY RANK WITHOUT PATH COMPRESSION.
 *    • find()  is O(log N)   instead of O(α(N))
 *    • rollback is O(1) per undone union (just restore 2 values)
 *
 *  Usage pattern (mirrors minimax backtrack):
 *      int cp = dsu.checkpoint();     // save stack pointer
 *      dsu.place(r, c, player, board);  // union, push undo records
 *      ... recurse ...
 *      dsu.rollback(cp);              // undo all unions since cp
 *
 * ════════════════════════════════════════════════════════════════
 *  COMPLEXITY SUMMARY
 * ════════════════════════════════════════════════════════════════
 *
 *  Operation          Old (BFS)      New (DSU)
 *  ─────────────────────────────────────────────
 *  checkWin()         O(N²)          O(log N)    ← union by rank
 *  place() + win?     O(N²)          O(log N)
 *  rollback(cp)       O(N²) copy     O(k log N)  k = unions since cp
 *  Space              O(N²)          O(N²)       same
 *
 *  Per-turn saving:   was O(N⁴),  now O(N² log N)  (warm cache)
 */
public class HexWinDetector {

    // ── virtual node indices ──────────────────────────────────────
    private final int VIRT_RED_TOP;
    private final int VIRT_RED_BOT;
    private final int VIRT_BLU_LEFT;
    private final int VIRT_BLU_RIGHT;

    private final int   N;          // board side length
    private final int[] parent;     // DSU parent array  ← the DP table
    private final int[] rank;       // union-by-rank (no path compression → rollback safe)

    // ── undo log for rollback ─────────────────────────────────────
    /**
     * Each successful union pushes TWO UndoRecord entries:
     *   (1) what parent[root_of_smaller] was before the union
     *   (2) what rank[root_of_larger]  was before the union (may be unchanged)
     */
    private static class UndoRecord {
        final int node;
        final int oldParent;
        final int oldRank;

        UndoRecord(int node, int oldParent, int oldRank) {
            this.node      = node;
            this.oldParent = oldParent;
            this.oldRank   = oldRank;
        }
    }

    // Fixed-size undo stack (max unions ≤ N² + 4 per game)
    private final UndoRecord[] undoStack;
    private int undoTop = 0;

    // ── hex neighbour directions ──────────────────────────────────
    private static final int[][] DIRS = { {-1,0},{1,0},{0,-1},{0,1},{-1,-1},{1,1} };

    // ─────────────────────────────────────────────────────────────
    //  CONSTRUCTOR  — O(N²)
    // ─────────────────────────────────────────────────────────────
    public HexWinDetector(int boardSize) {
        this.N = boardSize;

        // Virtual node indices
        VIRT_RED_TOP   = N * N;
        VIRT_RED_BOT   = N * N + 1;
        VIRT_BLU_LEFT  = N * N + 2;
        VIRT_BLU_RIGHT = N * N + 3;

        int total = N * N + 4;
        parent    = new int[total];
        rank      = new int[total];
        undoStack = new UndoRecord[total * 6 + 16]; // generous bound

        // Base case of DP: every node is its own root
        for (int i = 0; i < total; i++) {
            parent[i] = i;
            rank[i]   = 0;
        }
    }

    // ─────────────────────────────────────────────────────────────
    //  FACTORY — build a detector pre-loaded with a full board
    //  Used when entering minimax from a non-empty position.
    // ─────────────────────────────────────────────────────────────
    public static HexWinDetector fromBoard(int size, HexGame.Player[][] board) {
        HexWinDetector dsu = new HexWinDetector(size);
        // Replay every occupied cell in row-major order
        for (int r = 0; r < size; r++)
            for (int c = 0; c < size; c++)
                if (board[r][c] != HexGame.Player.NONE)
                    dsu.place(r, c, board[r][c], board);
        return dsu;
    }

    // ─────────────────────────────────────────────────────────────
    //  FIND  — O(log N) with union-by-rank, no path compression
    // ─────────────────────────────────────────────────────────────
    public int find(int x) {
        // Iterative traversal up the tree (no compression → rollback safe)
        while (parent[x] != x) x = parent[x];
        return x;
    }

    // ─────────────────────────────────────────────────────────────
    //  UNION  — O(log N); pushes undo records
    //  Returns true if the two nodes were in different components.
    // ─────────────────────────────────────────────────────────────
    private boolean union(int a, int b) {
        int ra = find(a);
        int rb = find(b);
        if (ra == rb) return false; // already connected — nothing to record

        // Union by rank: attach smaller tree under larger
        if (rank[ra] < rank[rb]) { int tmp = ra; ra = rb; rb = tmp; }

        // Push undo: we are about to change parent[rb] and possibly rank[ra]
        undoStack[undoTop++] = new UndoRecord(rb, parent[rb], rank[rb]);
        undoStack[undoTop++] = new UndoRecord(ra, parent[ra], rank[ra]);

        parent[rb] = ra;                    // rb's subtree joins ra
        if (rank[ra] == rank[rb]) rank[ra]++; // only grows when ranks were equal

        return true;
    }

    // ─────────────────────────────────────────────────────────────
    //  PLACE  — register a move on the board
    //  Call BEFORE the minimax recursive call; rollback() AFTER.
    // ─────────────────────────────────────────────────────────────
    public void place(int r, int c, HexGame.Player player, HexGame.Player[][] board) {
        int cell = r * N + c;

        // Connect to the appropriate virtual edge nodes
        if (player == HexGame.Player.RED) {
            if (r == 0)     union(cell, VIRT_RED_TOP);
            if (r == N - 1) union(cell, VIRT_RED_BOT);
        } else {
            if (c == 0)     union(cell, VIRT_BLU_LEFT);
            if (c == N - 1) union(cell, VIRT_BLU_RIGHT);
        }

        // Connect to all same-colour neighbours
        for (int[] d : DIRS) {
            int nr = r + d[0], nc = c + d[1];
            if (nr >= 0 && nr < N && nc >= 0 && nc < N && board[nr][nc] == player)
                union(cell, nr * N + nc);
        }
    }

    // ─────────────────────────────────────────────────────────────
    //  WIN CHECK  — O(log N)
    // ─────────────────────────────────────────────────────────────
    public boolean redWins()  { return find(VIRT_RED_TOP)  == find(VIRT_RED_BOT);   }
    public boolean blueWins() { return find(VIRT_BLU_LEFT) == find(VIRT_BLU_RIGHT); }

    public boolean wins(HexGame.Player player) {
        return (player == HexGame.Player.RED) ? redWins() : blueWins();
    }

    // ─────────────────────────────────────────────────────────────
    //  CHECKPOINT / ROLLBACK  — for minimax backtracking
    // ─────────────────────────────────────────────────────────────

    /**
     * Returns a checkpoint token = current undo-stack pointer.
     * Call before placing a move that will be undone later.
     */
    public int checkpoint() {
        return undoTop;
    }

    /**
     * Undoes all union operations performed since the given checkpoint.
     * O(k) where k = number of union() calls since checkpoint.
     *
     * DP BACKTRACK:
     *   The parent[] array IS the DP table.
     *   Rollback restores parent[x] and rank[x] to their pre-union values,
     *   which is exactly "undo the last inductive step of the recurrence."
     */
    public void rollback(int cp) {
        // Pop and restore in reverse order
        while (undoTop > cp) {
            UndoRecord rec = undoStack[--undoTop];
            parent[rec.node] = rec.oldParent;
            rank[rec.node]   = rec.oldRank;
        }
    }

    // ─────────────────────────────────────────────────────────────
    //  DEEP COPY  — for use when a fresh independent DSU is needed
    //  (e.g. evaluateMove on a temporary board copy)
    // ─────────────────────────────────────────────────────────────
    public HexWinDetector deepCopy() {
        HexWinDetector copy = new HexWinDetector(N);
        System.arraycopy(parent, 0, copy.parent, 0, parent.length);
        System.arraycopy(rank,   0, copy.rank,   0, rank.length);
        // undoStack not copied — copy starts with clean undo log
        return copy;
    }
}
