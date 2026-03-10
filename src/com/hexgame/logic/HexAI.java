package com.hexgame.logic;

import java.util.*;

/**
 * HexAI — Divide & Conquer + TRUE DP with Backtracking
 *
 * ═══════════════════════════════════════════════════════════════
 *  DAA CONCEPTS (now fully realised)
 * ═══════════════════════════════════════════════════════════════
 *
 *  1. DIVIDE & CONQUER
 *     decomposeBoard → BFS hexagonal clustering → divideAndConquer(regions)
 *     Recurrence : T(R) = 2T(R/2) + O(K log K)
 *
 *  2. MERGE SORT  (within each region, descending by heuristic score)
 *     Recurrence : T(K) = 2T(K/2) + O(K)
 *
 *  3. DP WITH BACKTRACKING  ← NEW / FULLY IMPLEMENTED
 *     minimax(depth, α, β, maximising)
 *     • BACKTRACK  = undo move after recursion (board is restored)
 *     • DP / MEMO  = transposition table keyed by Zobrist hash
 *                    stores {score, depth, flag} so any repeated
 *                    board-state is answered in O(1) regardless of
 *                    how we reached it.
 *     Recurrence : T(d,b) = b·T(d-1,b) + O(N²)   (b = branching factor)
 *     With α-β pruning average case → O(b^(d/2)) instead of O(b^d)
 *
 *  4. HEURISTIC EVALUATION
 *     Multi-factor: Dijkstra progress + blocking gain + neighbours + centrality
 *
 *  5. DIJKSTRA CACHE  (retained, now used only inside heuristic leaf eval)
 *     Zobrist-keyed HashMap, O(1) hit, O(N² log N) miss
 *
 * ═══════════════════════════════════════════════════════════════
 *  COMPLEXITY
 * ═══════════════════════════════════════════════════════════════
 *  Minimax search (depth d, branching b, warm cache)
 *    Worst  : O(b^d · N² log N)   — cold transposition table
 *    Average: O(b^(d/2) · N² log N) — α-β + partial TT hits
 *  D&C region decomposition : O(N² log N)   per turn
 *  Merge sort per region    : O(K log K)
 */
public class HexAI {

    // ── tuneable constants ────────────────────────────────────────
    private static final int    MINIMAX_DEPTH          = 3;   // increase for stronger play
    private static final double WEIGHT_SELF_PROGRESS   = 2.5;
    private static final double WEIGHT_OPPONENT_BLOCK  = 3.5;
    private static final double WEIGHT_NEIGHBORS       = 0.5;
    private static final double WEIGHT_CENTRALITY      = 0.2;
    private static final double SCORE_IMMEDIATE_WIN    = 100_000.0;
    private static final double SCORE_IMMEDIATE_BLOCK  =  50_000.0;
    private static final int    MAX_CANDIDATES         = 12;  // top moves fed into minimax

    // ── transposition-table entry ─────────────────────────────────
    private static final int TT_EXACT = 0, TT_LOWER = 1, TT_UPPER = 2;

    private static class TTEntry {
        double score;
        int    depth;
        int    flag;   // EXACT / LOWER / UPPER

        TTEntry(double score, int depth, int flag) {
            this.score = score;
            this.depth = depth;
            this.flag  = flag;
        }
    }

    // ── internal move representation ──────────────────────────────
    private static class Move {
        int r, c;
        double score;
        Move(int r, int c, double score) { this.r = r; this.c = c; this.score = score; }
    }

    private static class Region {
        Move[] moves;
        int count = 0;
        Region(int cap) { moves = new Move[cap]; }
        void addMove(Move m) { moves[count++] = m; }
        Move[] toArray()    { return Arrays.copyOf(moves, count); }
    }

    // ── fields ────────────────────────────────────────────────────
    private final HexGame          game;
    private final Random           random      = new Random();
    private final long[][][]       zobristTable;

    /** DP memo for Dijkstra (unchanged from original) */
    private final Map<Long, Integer>  dijkstraCache      = new HashMap<>();

    /** DP memo for minimax — the NEW transposition table */
    private final Map<Long, TTEntry>  transpositionTable = new HashMap<>();

    // ─────────────────────────────────────────────────────────────
    public HexAI(HexGame game) {
        this.game = game;
        int size  = game.getSize();
        zobristTable = new long[size][size][3];
        for (int i = 0; i < size; i++)
            for (int j = 0; j < size; j++)
                for (int k = 0; k < 3; k++)
                    zobristTable[i][j][k] = random.nextLong();
    }

    // ═════════════════════════════════════════════════════════════
    //  PUBLIC ENTRY POINT
    // ═════════════════════════════════════════════════════════════
    public int[] getBestMove() {
        int size             = game.getSize();
        HexGame.Player[][] board = game.getBoard();

        // ── STEP 1: D&C decomposition → merge-sorted candidate list ──
        Region[] regions  = decomposeBoard(size, board);
        if (regions.length == 0) return null;

        Move champion = divideAndConquer(regions, 0, regions.length - 1);
        if (champion == null) return null;

        // Immediate win / block → skip minimax, play instantly
        if (champion.score >= SCORE_IMMEDIATE_BLOCK) {
            return new int[]{ champion.r, champion.c };
        }

        // ── STEP 2: collect top-N candidates (D&C gave best first) ──
        List<Move> candidates = topCandidates(regions, MAX_CANDIDATES);

        // ── STEP 3: DP minimax with backtracking over candidates ──────
        transpositionTable.clear();            // fresh search each turn
        double bestScore = Double.NEGATIVE_INFINITY;
        Move   bestMove  = champion;           // fallback

        HexGame.Player ai    = game.getAIPlayer();
        HexGame.Player human = game.getHumanPlayer();

        for (Move m : candidates) {
            // PLACE (forward step)
            board[m.r][m.c] = ai;

            // RECURSE (backtracking: returns after undoing all sub-moves)
            double score = minimax(board, MINIMAX_DEPTH - 1,
                                   Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY,
                                   false /*minimising = human's turn*/,
                                   ai, human);

            // UNDO (backtrack)
            board[m.r][m.c] = HexGame.Player.NONE;

            if (score > bestScore) {
                bestScore = score;
                bestMove  = m;
            }
        }

        return new int[]{ bestMove.r, bestMove.c };
    }

    // ═════════════════════════════════════════════════════════════
    //  MINIMAX WITH ALPHA-BETA PRUNING + DP TRANSPOSITION TABLE
    //  This IS the full "DP with backtracking" frame.
    //
    //  DP recurrence (value function):
    //    V(s, 0)      = heuristic(s)
    //    V(s, d, MAX) = max over moves m of V(apply(s,m), d-1, MIN)
    //    V(s, d, MIN) = min over moves m of V(apply(s,m), d-1, MAX)
    //
    //  BACKTRACKING: board[r][c] is set before recursion, restored after.
    //  MEMOISATION : TTEntry keyed by Zobrist(board) + depth + player-flag.
    // ═════════════════════════════════════════════════════════════
    private double minimax(HexGame.Player[][] board,
                           int depth, double alpha, double beta,
                           boolean maximising,
                           HexGame.Player ai, HexGame.Player human) {

        HexGame.Player current = maximising ? ai : human;

        // ── terminal check ────────────────────────────────────────
        if (game.checkWin(board, ai))    return  SCORE_IMMEDIATE_WIN  + depth; // prefer shorter wins
        if (game.checkWin(board, human)) return -SCORE_IMMEDIATE_WIN  - depth;

        // ── leaf / base case ─────────────────────────────────────
        if (depth == 0) return heuristicEval(board, ai, human);

        // ── TRANSPOSITION TABLE LOOKUP (DP memo) ─────────────────
        long key = boardHashKey(current, board);
        TTEntry cached = transpositionTable.get(key);
        if (cached != null && cached.depth >= depth) {
            if (cached.flag == TT_EXACT)                    return cached.score;
            if (cached.flag == TT_LOWER && cached.score >= beta)  return cached.score;
            if (cached.flag == TT_UPPER && cached.score <= alpha) return cached.score;
        }

        // ── gather & order moves ──────────────────────────────────
        List<int[]> moves = orderedEmptyCells(board, current, game.getSize());
        if (moves.isEmpty()) return heuristicEval(board, ai, human);

        double originalAlpha = alpha;
        double best = maximising ? Double.NEGATIVE_INFINITY : Double.POSITIVE_INFINITY;

        for (int[] mv : moves) {
            int r = mv[0], c = mv[1];

            // ── PLACE (forward) ───────────────────────────────────
            board[r][c] = current;

            double score = minimax(board, depth - 1, alpha, beta,
                                   !maximising, ai, human);

            // ── BACKTRACK (undo) ──────────────────────────────────
            board[r][c] = HexGame.Player.NONE;

            if (maximising) {
                best  = Math.max(best, score);
                alpha = Math.max(alpha, best);
            } else {
                best  = Math.min(best, score);
                beta  = Math.min(beta, best);
            }

            // α-β cutoff (pruning)
            if (beta <= alpha) break;
        }

        // ── STORE IN TRANSPOSITION TABLE ─────────────────────────
        int flag;
        if      (best <= originalAlpha) flag = TT_UPPER;
        else if (best >= beta)          flag = TT_LOWER;
        else                            flag = TT_EXACT;
        transpositionTable.put(key, new TTEntry(best, depth, flag));

        return best;
    }

    // ─────────────────────────────────────────────────────────────
    //  Board-level heuristic (leaf evaluation for minimax)
    // ─────────────────────────────────────────────────────────────
    private double heuristicEval(HexGame.Player[][] board,
                                  HexGame.Player ai, HexGame.Player human) {
        int aiDist    = getShortestPath(ai,    board);
        int humanDist = getShortestPath(human, board);
        // Positive = good for AI, negative = good for human
        return (humanDist - aiDist) * 10.0;
    }

    // ─────────────────────────────────────────────────────────────
    //  Returns empty cells ordered by quick heuristic score
    //  (move ordering — critical for α-β efficiency)
    // ─────────────────────────────────────────────────────────────
    private List<int[]> orderedEmptyCells(HexGame.Player[][] board,
                                           HexGame.Player player, int size) {
        List<int[]> cells = new ArrayList<>();
        for (int i = 0; i < size; i++)
            for (int j = 0; j < size; j++)
                if (board[i][j] == HexGame.Player.NONE)
                    cells.add(new int[]{ i, j });

        // light move-ordering: prefer cells near centre
        double cx = size / 2.0, cy = size / 2.0;
        cells.sort(Comparator.comparingDouble(
            mv -> Math.abs(mv[0] - cx) + Math.abs(mv[1] - cy)));
        return cells;
    }

    // ─────────────────────────────────────────────────────────────
    //  Collect top-N candidates from all regions (for minimax seed)
    // ─────────────────────────────────────────────────────────────
    private List<Move> topCandidates(Region[] regions, int n) {
        List<Move> all = new ArrayList<>();
        for (Region reg : regions) {
            Move[] sorted = mergeSort(reg.toArray());
            for (Move m : sorted) all.add(m);
        }
        all.sort((a, b) -> Double.compare(b.score, a.score));
        return all.subList(0, Math.min(n, all.size()));
    }

    // ═════════════════════════════════════════════════════════════
    //  DIVIDE & CONQUER over the region array (unchanged logic)
    //  T(R) = 2T(R/2) + O(K log K)
    // ═════════════════════════════════════════════════════════════
    private Move divideAndConquer(Region[] regions, int lo, int hi) {
        if (lo == hi) {
            Move[] sorted = mergeSort(regions[lo].toArray());
            return (sorted.length > 0) ? sorted[0] : null;
        }
        int  mid        = lo + (hi - lo) / 2;
        Move leftChamp  = divideAndConquer(regions, lo,    mid);
        Move rightChamp = divideAndConquer(regions, mid+1, hi);
        if (leftChamp  == null) return rightChamp;
        if (rightChamp == null) return leftChamp;
        return (leftChamp.score >= rightChamp.score) ? leftChamp : rightChamp;
    }

    // ═════════════════════════════════════════════════════════════
    //  BOARD DECOMPOSITION (BFS hex clustering — unchanged)
    // ═════════════════════════════════════════════════════════════
    private Region[] decomposeBoard(int size, HexGame.Player[][] board) {
        List<Move> allMoves    = new ArrayList<>();
        int baseAiDist    = getShortestPath(game.getAIPlayer(),    board);
        int baseHumanDist = getShortestPath(game.getHumanPlayer(), board);

        for (int i = 0; i < size; i++)
            for (int j = 0; j < size; j++)
                if (board[i][j] == HexGame.Player.NONE)
                    allMoves.add(new Move(i, j,
                        evaluateMove(i, j, baseAiDist, baseHumanDist, board)));

        if (allMoves.isEmpty()) return new Region[0];

        List<Region> regions     = new ArrayList<>();
        boolean[]    visited     = new boolean[allMoves.size()];
        int          clusterRad  = Math.max(3, size / 4);

        for (int i = 0; i < allMoves.size(); i++) {
            if (!visited[i]) {
                Region region = new Region(allMoves.size());
                clusterMovesHex(allMoves, visited, i, region, clusterRad);
                if (region.count > 0) regions.add(region);
            }
        }
        return regions.toArray(new Region[0]);
    }

    private void clusterMovesHex(List<Move> allMoves, boolean[] visited,
                                  int startIdx, Region region, int radius) {
        Queue<Integer> queue = new LinkedList<>();
        queue.add(startIdx);
        visited[startIdx] = true;

        while (!queue.isEmpty()) {
            int  idx     = queue.poll();
            Move current = allMoves.get(idx);
            region.addMove(current);

            for (int i = 0; i < allMoves.size(); i++) {
                if (!visited[i]) {
                    Move neighbor = allMoves.get(i);
                    if (hexDistance(current.r, current.c, neighbor.r, neighbor.c) <= radius) {
                        visited[i] = true;
                        queue.add(i);
                    }
                }
            }
        }
    }

    private double hexDistance(int r1, int c1, int r2, int c2) {
        int dr = Math.abs(r1 - r2), dc = Math.abs(c1 - c2);
        return dr + Math.max(0, dc - dr / 2);
    }

    // ═════════════════════════════════════════════════════════════
    //  MERGE SORT (unchanged)
    // ═════════════════════════════════════════════════════════════
    private Move[] mergeSort(Move[] moves) {
        if (moves.length <= 1) return moves;
        int    mid   = moves.length / 2;
        Move[] left  = mergeSort(Arrays.copyOfRange(moves, 0,   mid));
        Move[] right = mergeSort(Arrays.copyOfRange(moves, mid, moves.length));
        return merge(left, right);
    }

    private Move[] merge(Move[] left, Move[] right) {
        Move[] merged = new Move[left.length + right.length];
        int i = 0, j = 0, k = 0;
        while (i < left.length && j < right.length)
            merged[k++] = (left[i].score >= right[j].score) ? left[i++] : right[j++];
        while (i < left.length)  merged[k++] = left[i++];
        while (j < right.length) merged[k++] = right[j++];
        return merged;
    }

    // ═════════════════════════════════════════════════════════════
    //  HEURISTIC MOVE EVALUATION  (now takes board as parameter — fixed)
    // ═════════════════════════════════════════════════════════════
    private double evaluateMove(int r, int c,
                                 int baseAiDist, int baseHumanDist,
                                 HexGame.Player[][] board) {
        int size           = game.getSize();
        HexGame.Player ai  = game.getAIPlayer();
        HexGame.Player hum = game.getHumanPlayer();

        // win check
        board[r][c] = ai;
        if (game.checkWin(board, ai)) { board[r][c] = HexGame.Player.NONE; return SCORE_IMMEDIATE_WIN; }

        // block check
        board[r][c] = hum;
        if (game.checkWin(board, hum)) { board[r][c] = HexGame.Player.NONE; return SCORE_IMMEDIATE_BLOCK; }

        // Dijkstra gains
        board[r][c] = ai;
        int newAiDist    = getShortestPath(ai,  board);
        board[r][c] = hum;
        int humanPotDist = getShortestPath(hum, board);
        board[r][c] = HexGame.Player.NONE;

        double selfGain      = baseAiDist    - newAiDist;
        double disruptGain   = baseHumanDist - humanPotDist;
        double friendlyNeigh = countNeighbors(r, c, ai, board);

        double score = selfGain    * WEIGHT_SELF_PROGRESS
                     + disruptGain * WEIGHT_OPPONENT_BLOCK
                     + friendlyNeigh * WEIGHT_NEIGHBORS;

        double distToCenter = Math.sqrt(Math.pow(r - size/2.0, 2) + Math.pow(c - size/2.0, 2));
        score += (size - distToCenter) * WEIGHT_CENTRALITY;

        return score + random.nextDouble() * 0.05;
    }

    private int countNeighbors(int r, int c, HexGame.Player player, HexGame.Player[][] board) {
        int     count = 0;
        int[][] dirs  = { {-1,0},{1,0},{0,-1},{0,1},{-1,-1},{1,1} };
        for (int[] d : dirs) {
            int nr = r+d[0], nc = c+d[1];
            if (nr>=0 && nr<game.getSize() && nc>=0 && nc<game.getSize())
                if (board[nr][nc] == player) count++;
        }
        return count;
    }

    // ═════════════════════════════════════════════════════════════
    //  DIJKSTRA + CACHE  (unchanged, still used for heuristic eval)
    // ═════════════════════════════════════════════════════════════
    private int getShortestPath(HexGame.Player player, HexGame.Player[][] board) {
        long    key    = boardHashKey(player, board);
        Integer cached = dijkstraCache.get(key);
        if (cached != null) return cached;
        int result = dijkstra(player, board);
        dijkstraCache.put(key, result);
        return result;
    }

    private long boardHashKey(HexGame.Player player, HexGame.Player[][] board) {
        long hash = (player == HexGame.Player.RED) ? 0xDEADBEEFCAFE0001L
                                                   : 0xDEADBEEFCAFE0002L;
        for (int i = 0; i < board.length; i++)
            for (int j = 0; j < board[i].length; j++)
                hash ^= zobristTable[i][j][playerIndex(board[i][j])];
        return hash;
    }

    private int playerIndex(HexGame.Player p) {
        if (p == HexGame.Player.RED)  return 1;
        if (p == HexGame.Player.BLUE) return 2;
        return 0;
    }

    private int dijkstra(HexGame.Player player, HexGame.Player[][] board) {
        int size    = game.getSize();
        int[][] dist = new int[size][size];
        for (int[] row : dist) Arrays.fill(row, Integer.MAX_VALUE);

        PriorityQueue<int[]> pq = new PriorityQueue<>(Comparator.comparingInt(a -> a[2]));

        if (player == HexGame.Player.RED) {
            for (int j = 0; j < size; j++) {
                int cost = (board[0][j] == player) ? 0 : (board[0][j] == HexGame.Player.NONE ? 1 : 999);
                if (cost < 999) { dist[0][j] = cost; pq.add(new int[]{0,j,cost}); }
            }
        } else {
            for (int i = 0; i < size; i++) {
                int cost = (board[i][0] == player) ? 0 : (board[i][0] == HexGame.Player.NONE ? 1 : 999);
                if (cost < 999) { dist[i][0] = cost; pq.add(new int[]{i,0,cost}); }
            }
        }

        int[][] neighbors = { {-1,0},{1,0},{0,-1},{0,1},{-1,-1},{1,1} };

        while (!pq.isEmpty()) {
            int[] curr = pq.poll();
            int r=curr[0], c=curr[1], d=curr[2];
            if (d > dist[r][c]) continue;
            if (player == HexGame.Player.RED  && r == size-1) return d;
            if (player == HexGame.Player.BLUE && c == size-1) return d;

            for (int[] n : neighbors) {
                int nr=r+n[0], nc=c+n[1];
                if (nr>=0 && nr<size && nc>=0 && nc<size &&
                    (board[nr][nc] == player || board[nr][nc] == HexGame.Player.NONE)) {
                    int w = (board[nr][nc] == player) ? 0 : 1;
                    if (dist[r][c]+w < dist[nr][nc]) {
                        dist[nr][nc] = dist[r][c]+w;
                        pq.add(new int[]{nr, nc, dist[nr][nc]});
                    }
                }
            }
        }
        return 999;
    }
}