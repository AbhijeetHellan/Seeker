package ai.engine;

import ai.models.GameAction;
import ai.models.GameRules;
import ai.models.GameState;
import ai.models.Side;

import java.util.List;

// Straightforward Minimax used as the baseline for comparison.
public final class Minimax {
    public DecisionResult chooseAction(GameState state, int depth) {
        if (depth < 1) throw new IllegalArgumentException("Depth must be at least 1.");

        long start = System.nanoTime();
        SearchMetrics metrics = new SearchMetrics();
        SearchPaths paths = new SearchPaths(state.board());
        List<GameAction> actions = GameRules.legalActions(state);

        if (actions.isEmpty()) {
            return new DecisionResult(
                    null,
                    Evaluator.evaluate(state),
                    0,
                    0,
                    0,
                    System.nanoTime() - start,
                    depth
            );
        }

        boolean maximizing = state.turn() == Side.AI;
        GameAction bestAction = actions.get(0);
        double bestScore = maximizing ? Double.NEGATIVE_INFINITY : Double.POSITIVE_INFINITY;

        for (GameAction action : actions) {
            GameState child = GameRules.searchChild(state, action, paths);
            double score = search(child, depth - 1, metrics, paths);

            if (maximizing && score > bestScore) {
                bestScore = score;
                bestAction = action;
            } else if (!maximizing && score < bestScore) {
                bestScore = score;
                bestAction = action;
            }
        }

        return new DecisionResult(
                bestAction,
                bestScore,
                metrics.nodesVisited(),
                0,
                0,
                System.nanoTime() - start,
                depth
        );
    }

    private double search(GameState state, int depth, SearchMetrics metrics, SearchPaths paths) {
        metrics.visitNode();

        // Stop at the depth limit or the end of the match.
        if (depth == 0 || state.isTerminal()) {
            return Evaluator.evaluate(state);
        }

        List<GameAction> actions = GameRules.legalActions(state);
        if (actions.isEmpty()) return Evaluator.evaluate(state);

        // The boss maximizes; the human minimizes the same score.
        if (state.turn() == Side.AI) {
            double best = Double.NEGATIVE_INFINITY;
            for (GameAction action : actions) {
                GameState child = GameRules.searchChild(state, action, paths);
                best = Math.max(best, search(child, depth - 1, metrics, paths));
            }
            return best;
        }

        double best = Double.POSITIVE_INFINITY;
        for (GameAction action : actions) {
            GameState child = GameRules.searchChild(state, action, paths);
            best = Math.min(best, search(child, depth - 1, metrics, paths));
        }
        return best;
    }
}
