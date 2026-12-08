package ai.models;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Queue;
import java.util.Random;

// Immutable obstacle map.
public final class Board {
    private final int rows;
    private final int cols;
    private final boolean[][] blocked;
    private final List<List<Position>> neighborLists;

    public Board(boolean[][] blocked) {
        if (blocked == null || blocked.length == 0 || blocked[0].length == 0) {
            throw new IllegalArgumentException("Board cannot be empty.");
        }
        this.rows = blocked.length;
        this.cols = blocked[0].length;
        this.blocked = new boolean[rows][cols];
        for (int r = 0; r < rows; r++) {
            if (blocked[r].length != cols) throw new IllegalArgumentException("Board rows must be equal length.");
            System.arraycopy(blocked[r], 0, this.blocked[r], 0, cols);
        }
        // The map never changes, so build its neighbor lists only once.
        neighborLists = new ArrayList<>(rows * cols);
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                neighborLists.add(findNeighbors(new Position(r, c)));
            }
        }
    }

    public static Board empty(int rows, int cols) {
        return new Board(new boolean[rows][cols]);
    }

    // Spread obstacles out and keep the entire arena connected.
    public static Board randomReachable(
            int rows, int cols, double obstacleDensity,
            Position humanStart, Position aiStart, long seed) {
        if (obstacleDensity < 0 || obstacleDensity > 0.45) {
            throw new IllegalArgumentException("Obstacle density must be between 0 and 0.45.");
        }
        int target = (int) Math.round(rows * cols * obstacleDensity);
        Board best = empty(rows, cols);
        int bestCount = 0;
        for (int attempt = 0; attempt < 100; attempt++) {
            Random random = new Random(seed + attempt * 9_973L);
            boolean[][] walls = new boolean[rows][cols];
            List<Position> candidates = new ArrayList<>();
            for (int r = 0; r < rows; r++) {
                for (int c = 0; c < cols; c++) {
                    Position p = new Position(r, c);
                    if (p.manhattanDistance(humanStart) > 1 && p.manhattanDistance(aiStart) > 1) {
                        candidates.add(p);
                    }
                }
            }
            Collections.shuffle(candidates, random);
            int count = 0;
            for (Position p : candidates) {
                if (count == target) {
                    break;
                }
                if (canPlaceWall(walls, p)) {
                    walls[p.row()][p.col()] = true;
                    count++;
                }
            }
            Board candidate = new Board(walls);
            if (candidate.allOpenConnected(humanStart, rows * cols - count)
                    && candidate.openNeighborCount(humanStart) >= 2
                    && candidate.openNeighborCount(aiStart) >= 2) {
                if (count == target) {
                    return candidate;
                }
                if (count > bestCount) {
                    best = candidate;
                    bestCount = count;
                }
            }
        }
        // If the requested density is too high, use the safest lower-density map.
        return best;
    }

    private static boolean canPlaceWall(boolean[][] walls, Position p) {
        int[][] directions = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}};
        for (int[] d : directions) {
            int row = p.row() + d[0];
            int col = p.col() + d[1];
            if (row < 0 || col < 0 || row >= walls.length || col >= walls[0].length) {
                continue;
            }
            // Rocks cannot touch along an edge or create one-exit pockets.
            if (walls[row][col] || openCount(walls, row, col) <= 2) {
                return false;
            }
        }
        return true;
    }

    private static int openCount(boolean[][] walls, int row, int col) {
        int count = 0;
        if (row > 0 && !walls[row - 1][col]) count++;
        if (row + 1 < walls.length && !walls[row + 1][col]) count++;
        if (col > 0 && !walls[row][col - 1]) count++;
        if (col + 1 < walls[0].length && !walls[row][col + 1]) count++;
        return count;
    }

    public int rows() { return rows; }
    public int cols() { return cols; }

    public boolean inBounds(Position p) {
        return p.row() >= 0 && p.row() < rows && p.col() >= 0 && p.col() < cols;
    }

    public boolean isBlocked(Position p) {
        return !inBounds(p) || blocked[p.row()][p.col()];
    }

    public boolean isWalkable(Position p) {
        return inBounds(p) && !blocked[p.row()][p.col()];
    }

    public List<Position> neighbors(Position p) {
        if (!inBounds(p)) {
            return List.of();
        }
        return neighborLists.get(p.row() * cols + p.col());
    }

    private List<Position> findNeighbors(Position p) {
        int[][] directions = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}};
        List<Position> result = new ArrayList<>(4);
        for (int[] d : directions) {
            Position next = new Position(p.row() + d[0], p.col() + d[1]);
            if (isWalkable(next)) result.add(next);
        }
        return List.copyOf(result);
    }

    private int openNeighborCount(Position p) {
        return neighbors(p).size();
    }

    private boolean allOpenConnected(Position start, int totalOpen) {
        if (!isWalkable(start)) return false;
        int visited = 0;
        boolean[][] seen = new boolean[rows][cols];
        Queue<Position> queue = new ArrayDeque<>();
        queue.add(start);
        seen[start.row()][start.col()] = true;

        while (!queue.isEmpty()) {
            Position current = queue.remove();
            visited++;
            for (Position next : neighbors(current)) {
                if (!seen[next.row()][next.col()]) {
                    seen[next.row()][next.col()] = true;
                    queue.add(next);
                }
            }
        }
        return visited == totalOpen;
    }
}
