package ai.engine;

import ai.models.Board;
import ai.models.Position;
import java.util.HashMap;
import java.util.Map;

// Each search gets its own path cache for a fair comparison.
public final class SearchPaths {
    private record Route(Position start, Position goal) { }

    private final Board board;
    private final Map<Route, PathResult> paths = new HashMap<>();

    public SearchPaths(Board board) {
        this.board = board;
    }

    public PathResult find(Position start, Position goal) {
        Route route = new Route(start, goal);
        PathResult path = paths.get(route);
        if (path == null) {
            path = AStar.findPath(board, start, goal);
            paths.put(route, path);
        }
        return path;
    }
}
