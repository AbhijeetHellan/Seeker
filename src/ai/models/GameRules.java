package ai.models;

import ai.engine.AStar;
import ai.engine.PathResult;
import ai.engine.SearchPaths;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

// Central rules used by the UI, Minimax, and Alpha-Beta.
public final class GameRules {
    public static final int HUMAN_MIN_DAMAGE = 5;
    public static final int HUMAN_MAX_DAMAGE = 15;
    public static final int POWER_STRIKE_DAMAGE = 15;

    private static final int HUMAN_SEARCH_DAMAGE = 10;

    private GameRules() {
    }

    // Both algorithms use the same action list.
    public static List<GameAction> legalActions(GameState state) {
        if (state.isTerminal()) {
            return List.of();
        }

        UnitState actor = state.unit(state.turn());
        UnitState opponent = state.unit(state.turn().opposite());
        int distance = actor.position().manhattanDistance(opponent.position());
        List<GameAction> actions = new ArrayList<>(5);

        if (actor.side() == Side.AI) {
            // Pursue outside melee range; retreat only when threatened up close.
            if (distance > 1) {
                actions.add(GameAction.approach());
            } else {
                actions.add(GameAction.attack());
                if (canBossRetreat(state)) {
                    actions.add(GameAction.retreat());
                }
                actions.add(GameAction.defend());
                actions.add(GameAction.hold());
            }
            return actions;
        }

        // Human actions: dodge, defend, counterattack and use Power Strike.
        if (distance == 1) {
            if (state.powerStrikeReady()) {
                actions.add(GameAction.powerStrike());
            }
            actions.add(GameAction.attack());
        }
        boolean wounded = actor.healthPercent() <= 35;
        if (wounded) {
            actions.add(GameAction.defend());
            actions.add(GameAction.retreat());
        }
        if (distance > 1) {
            actions.add(GameAction.approach());
        }
        if (!wounded) {
            actions.add(GameAction.retreat());
            actions.add(GameAction.defend());
        }
        actions.add(GameAction.hold());
        return actions;
    }

    private static boolean canBossRetreat(GameState state) {
        // A retreat is a short reset, not a permanent escape.
        boolean threatened = state.ai().healthPercent() <= 45 || state.powerStrikeReady();
        boolean recovered = state.turnNumber() - state.lastAiRetreatTurn() >= 6;
        return threatened && recovered
                && !chooseRetreat(state.board(), state.ai().position(), state.human().position())
                .equals(state.ai().position());
    }

    public static boolean isLegal(GameState state, ActionType type) {
        for (GameAction action : legalActions(state)) {
            if (action.type() == type) {
                return true;
            }
        }
        return false;
    }

    // One-tile W/A/S/D movement for the human player.
    public static ActionOutcome moveHuman(GameState state, int dRow, int dCol) {
        if (state.isTerminal()) {
            return new ActionOutcome(state, null, "The match is already finished.");
        }
        if (state.turn() != Side.HUMAN) {
            return new ActionOutcome(state, null, "Wait for the AI turn to finish.");
        }
        if (Math.abs(dRow) + Math.abs(dCol) != 1) {
            return new ActionOutcome(state, null, "Movement must be exactly one tile.");
        }

        UnitState human = state.human().withDefending(false);
        Position destination = new Position(
                human.position().row() + dRow,
                human.position().col() + dCol
        );

        if (!state.board().isWalkable(destination)) {
            return new ActionOutcome(state, null, "That direction is blocked by an obstacle or arena edge.");
        }
        if (destination.equals(state.ai().position())) {
            return new ActionOutcome(state, null, "The AI occupies that tile. Use Attack instead.");
        }

        human = human.moveTo(destination);

        GameState next = new GameState(
                state.board(),
                human,
                state.ai(),
                Side.AI,
                state.turnNumber() + 1,
                state.arenaSeed(),
                state.humanAttackCharge(),
                state.difficulty(),
                state.lastAiRetreatTurn()
        );

        String message = "Human Ranger moved to tile " + destination.row() + "," + destination.col() + ".";
        return new ActionOutcome(next, null, message);
    }

    // Applies a real game action. Normal attack damage is randomized here.
    public static ActionOutcome apply(GameState state, GameAction action) {
        return applyInternal(state, action, false, null, true);
    }

    // Deterministic version used only by Minimax and Alpha-Beta while searching.
    public static ActionOutcome applyForSearch(GameState state, GameAction action) {
        return applyInternal(state, action, true, null, true);
    }

    // Search actions already came from legalActions, so do not build that list again.
    public static GameState searchChild(GameState state, GameAction action, SearchPaths paths) {
        return applyInternal(state, action, true, paths, false).state();
    }

    private static ActionOutcome applyInternal(GameState state, GameAction action, boolean searchMode,
                                               SearchPaths paths, boolean validate) {
        if (state.isTerminal()) {
            return new ActionOutcome(state, null, "The match is already finished.");
        }
        if (validate && !isLegal(state, action.type())) {
            return new ActionOutcome(state, null, "Illegal action: " + action.label());
        }

        Side actorSide = state.turn();
        Side targetSide = actorSide.opposite();
        UnitState actor = state.unit(actorSide).withDefending(false);
        UnitState target = state.unit(targetSide);
        PathResult pathResult = null;
        String description = "";
        int humanCharge = state.humanAttackCharge();
        int lastRetreat = state.lastAiRetreatTurn();

        switch (action.type()) {
            case ATTACK -> {
                int rawDamage = attackDamage(actorSide, state.difficulty(), searchMode);
                int damage = reducedDamage(rawDamage, target);
                target = target.receiveDamage(damage);

                if (actorSide == Side.HUMAN) {
                    humanCharge = Math.min(GameState.POWER_STRIKE_REQUIRED_ATTACKS, humanCharge + 1);
                }

                if (!searchMode) description = actor.name() + " attacked " + target.name() + " for " + damage + " damage.";
                if (!searchMode && actorSide == Side.HUMAN && humanCharge >= GameState.POWER_STRIKE_REQUIRED_ATTACKS) {
                    description += " Power Strike is ready.";
                }
            }
            case POWER_STRIKE -> {
                target = target.receiveDamage(POWER_STRIKE_DAMAGE);
                humanCharge = 0;
                if (!searchMode) description = actor.name() + " used Power Strike for a guaranteed "
                        + POWER_STRIKE_DAMAGE + " damage.";
            }
            case APPROACH -> {
                pathResult = paths == null
                        ? AStar.findPath(state.board(), actor.position(), target.position())
                        : paths.find(actor.position(), target.position());
                if (pathResult.found() && pathResult.path().size() >= 3) {
                    actor = actor.moveTo(pathResult.path().get(1));
                    if (!searchMode) description = actor.name() + " advanced one tile using A* with Manhattan distance.";
                } else {
                    if (!searchMode) description = actor.name() + " could not advance and held position.";
                }
            }
            case RETREAT -> {
                Position retreat = chooseRetreat(state.board(), actor.position(), target.position());
                if (!retreat.equals(actor.position())) {
                    actor = actor.moveTo(retreat);
                    if (actorSide == Side.AI) {
                        lastRetreat = state.turnNumber();
                    }
                    if (!searchMode) description = actor.name() + " retreated to create distance.";
                } else {
                    if (!searchMode) description = actor.name() + " had no safer retreat tile.";
                }
            }
            case DEFEND -> {
                actor = actor.withDefending(true);
                if (!searchMode) description = actor.name() + " raised a defensive guard.";
            }
            case HOLD -> {
                if (!searchMode) description = actor.name() + " held position.";
            }
            default -> throw new IllegalStateException("Unexpected action: " + action.type());
        }

        UnitState nextHuman = actorSide == Side.HUMAN ? actor : target;
        UnitState nextAi = actorSide == Side.AI ? actor : target;

        GameState next = new GameState(
                state.board(),
                nextHuman,
                nextAi,
                state.turn().opposite(),
                state.turnNumber() + 1,
                state.arenaSeed(),
                humanCharge,
                state.difficulty(),
                lastRetreat
        );

        return new ActionOutcome(next, pathResult, description);
    }

    private static int attackDamage(Side attacker, Difficulty difficulty, boolean searchMode) {
        // Search uses predictable damage so Minimax and Alpha-Beta compare the same moves.
        if (attacker == Side.HUMAN) {
            return searchMode ? HUMAN_SEARCH_DAMAGE
                    : ThreadLocalRandom.current().nextInt(HUMAN_MIN_DAMAGE, HUMAN_MAX_DAMAGE + 1);
        }
        return searchMode ? difficulty.expectedAiDamage()
                : ThreadLocalRandom.current().nextInt(difficulty.minAiDamage(), difficulty.maxAiDamage() + 1);
    }

    private static int reducedDamage(int rawDamage, UnitState target) {
        if (target.defending()) {
            return Math.max(1, (int) Math.round(rawDamage * 0.50));
        }
        return rawDamage;
    }

    private static Position chooseRetreat(Board board, Position actor, Position opponent) {
        Position best = actor;
        int bestDistance = actor.manhattanDistance(opponent);
        for (Position next : board.neighbors(actor)) {
            int distance = next.manhattanDistance(opponent);
            if (!next.equals(opponent) && distance > bestDistance) {
                best = next;
                bestDistance = distance;
            }
        }
        return best;
    }
}
