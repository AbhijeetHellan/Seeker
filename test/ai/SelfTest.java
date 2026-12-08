package ai;

import ai.api.DefaultGameApi;
import ai.api.GameApi;
import ai.engine.AStar;
import ai.engine.AlphaBeta;
import ai.engine.DecisionResult;
import ai.engine.Minimax;
import ai.engine.PathResult;
import ai.models.ActionType;
import ai.models.Difficulty;
import ai.models.Board;
import ai.models.GameAction;
import ai.models.GameRules;
import ai.models.GameState;
import ai.models.Position;
import ai.models.Side;
import ai.models.UnitState;

public final class SelfTest {
    private SelfTest() {
    }

    public static void main(String[] args) {
        testAStarManhattan();
        testRandomArenaReachable();
        testArenaSpacing();
        testRandomDamageRanges();
        testPowerStrikeAfterFiveAttacks();
        testDifficultyAndLock();
        testDifficultyDamageRanges();
        testComparisonData();
        testWasdMovement();
        testHoldDoesNotReset();
        testNoHiddenState();
        testAggressiveBossChasesWhenHealthyOrWounded();
        testBossStaysToFightAtCloseRange();
        testBossRetreatAndReturn();
        testBossFollowsAStarAroundObstacles();
        testApiReset();
        testMinimaxAlphaBetaConsistency();
        testSearchAgreementAcrossDifficulties();
        System.out.println("All Seeker self-tests passed.");
    }

    private static void testAStarManhattan() {
        Board board = Board.empty(5, 5);
        Position start = new Position(0, 0);
        Position goal = new Position(4, 4);

        PathResult result = AStar.findPath(board, start, goal);
        require(result.found(), "A* should find a path.");
        require(Math.abs(result.pathCost() - 8.0) < 0.0001, "Expected path cost 8.");
    }

    private static void testRandomArenaReachable() {
        GameState state = GameState.newRandomArena(12345L);
        PathResult path = AStar.findPath(
                state.board(),
                state.human().position(),
                state.ai().position()
        );
        require(path.found(), "Generated arena must keep human and AI connected.");
    }

    private static void testArenaSpacing() {
        for (long seed = 1; seed <= 200; seed++) {
            GameState state = GameState.newRandomArena(seed);
            Board board = state.board();
            int rocks = 0;
            for (int r = 0; r < board.rows(); r++) {
                for (int c = 0; c < board.cols(); c++) {
                    Position pos = new Position(r, c);
                    if (board.isBlocked(pos)) {
                        rocks++;
                        if (r + 1 < board.rows()) {
                            require(!board.isBlocked(new Position(r + 1, c)), "Rocks must not touch vertically.");
                        }
                        if (c + 1 < board.cols()) {
                            require(!board.isBlocked(new Position(r, c + 1)), "Rocks must not touch horizontally.");
                        }
                    } else {
                        require(board.neighbors(pos).size() >= 2, "Open tiles should have at least two exits.");
                        require(AStar.findPath(board, state.human().position(), pos).found(),
                                "Every open tile should be reachable.");
                    }
                }
            }
            require(rocks >= 25 && rocks <= 29, "Arena should retain about 20 percent obstacles.");
        }
    }

    private static void testRandomDamageRanges() {
        Board board = Board.empty(4, 4);
        UnitState human = unit("H", Side.HUMAN, new Position(1, 1));
        UnitState ai = unit("A", Side.AI, new Position(1, 2));

        for (int i = 0; i < 100; i++) {
            GameState humanTurn = state(board, human, ai, Side.HUMAN, 0);
            GameState afterHuman = GameRules.apply(humanTurn, GameAction.attack()).state();
            int humanDamage = 100 - afterHuman.ai().health();
            require(humanDamage >= 5 && humanDamage <= 15,
                    "Human damage must stay between 5 and 15.");

            GameState aiTurn = state(board, human, ai, Side.AI, 0);
            GameState afterAi = GameRules.apply(aiTurn, GameAction.attack()).state();
            int aiDamage = 100 - afterAi.human().health();
            require(aiDamage >= Difficulty.MEDIUM.minAiDamage()
                    && aiDamage <= Difficulty.MEDIUM.maxAiDamage(),
                    "AI damage must follow the Medium difficulty damage range.");
        }
    }

    private static void testPowerStrikeAfterFiveAttacks() {
        Board board = Board.empty(4, 4);
        UnitState human = unit("H", Side.HUMAN, new Position(1, 1));
        UnitState ai = unit("A", Side.AI, new Position(1, 2));
        GameState current = state(board, human, ai, Side.HUMAN, 0);

        for (int i = 0; i < 5; i++) {
            current = GameRules.applyForSearch(current, GameAction.attack()).state();
            if (i < 4) {
                require(!current.powerStrikeReady(), "Power Strike should not be ready early.");
            }
            current = current.withTurn(Side.HUMAN);
        }

        require(current.powerStrikeReady(), "Power Strike should unlock after five attacks.");
        require(GameRules.isLegal(current, ActionType.POWER_STRIKE),
                "Power Strike should be legal when charged and adjacent.");

        int healthBefore = current.ai().health();
        GameState after = GameRules.apply(current, GameAction.powerStrike()).state();
        require(healthBefore - after.ai().health() == 15,
                "Power Strike should deal a guaranteed 15 damage.");
        require(after.humanAttackCharge() == 0, "Power Strike should reset the charge.");
    }

    private static void testDifficultyAndLock() {
        GameApi api = new DefaultGameApi(101L);
        api.setDifficulty(Difficulty.EASY);
        require(api.state().difficulty() == Difficulty.EASY, "Difficulty must be selectable before play.");
        require(api.state().turnNumber() == 1, "Selecting difficulty must not consume a turn.");

        api.performHumanAction(ActionType.HOLD);
        require(api.state().turnNumber() > 1, "Human action should start the match.");
        boolean rejected = false;
        try {
            api.setDifficulty(Difficulty.HARD);
        } catch (IllegalStateException expected) {
            rejected = true;
        }
        require(rejected, "Difficulty must be locked once a match has started.");
        require(api.state().difficulty() == Difficulty.EASY, "Rejected change must preserve difficulty.");
        require(api.runAiTurn().alphaBeta().depth() == Difficulty.EASY.searchDepth(),
                "AI search must use the locked difficulty depth.");

        api.resetArena();
        require(api.state().turnNumber() == 1, "Reset must return to pre-game state.");
        require(api.state().difficulty() == Difficulty.EASY, "Reset should retain chosen difficulty.");
        api.setDifficulty(Difficulty.HARD);
        require(api.state().difficulty() == Difficulty.HARD, "Difficulty should unlock after Reset.");
        api.newArena(202L);
        require(api.state().difficulty() == Difficulty.HARD, "New arena should retain selected difficulty.");
        api.setDifficulty(Difficulty.MEDIUM);
        require(api.state().difficulty() == Difficulty.MEDIUM, "Difficulty should unlock on new arena.");
    }

    private static void testDifficultyDamageRanges() {
        Board board = Board.empty(4, 4);
        UnitState human = unit("H", Side.HUMAN, new Position(1, 1));
        UnitState ai = unit("A", Side.AI, new Position(1, 2));
        for (Difficulty difficulty : Difficulty.values()) {
            for (int i = 0; i < 100; i++) {
                GameState starting = new GameState(board, human, ai, Side.AI, 1, 12L, 0, difficulty);
                GameState after = GameRules.apply(starting, GameAction.attack()).state();
                int damage = 100 - after.human().health();
                require(damage >= difficulty.minAiDamage() && damage <= difficulty.maxAiDamage(),
                        "AI damage must follow the chosen difficulty.");
            }
        }
    }

    private static void testComparisonData() {
        GameState starting = GameState.newRandomArena(9988L, Difficulty.EASY).withTurn(Side.AI);
        DecisionResult mm = new Minimax().chooseAction(starting, Difficulty.EASY.searchDepth());
        DecisionResult ab = new AlphaBeta().chooseAction(starting, Difficulty.EASY.searchDepth());
        ai.experiment.ComparisonSample sample = new ai.experiment.ComparisonSample(1, 2, Difficulty.EASY, mm, ab);
        require(sample.difficulty() == Difficulty.EASY, "CSV comparison needs match difficulty.");
        require(sample.minimax().nodesVisited() >= sample.alphaBeta().nodesVisited(),
                "Two-line comparison should show Alpha-Beta explores no more nodes.");
        require(sample.alphaBetaEfficiencyGainPercent() >= 0.0, "Efficiency percentage must be nonnegative.");
    }

    private static void testWasdMovement() {
        Board board = Board.empty(4, 4);
        UnitState human = unit("H", Side.HUMAN, new Position(2, 1));
        UnitState ai = unit("A", Side.AI, new Position(0, 3));
        GameState state = state(board, human, ai, Side.HUMAN, 0);

        GameState after = GameRules.moveHuman(state, -1, 0).state();
        require(after.human().position().equals(new Position(1, 1)),
                "W should move the human up one tile.");
        require(after.turn() == Side.AI, "Manual movement should consume the human turn.");
    }

    // Holding consumes a turn but never resets the arena or difficulty.
    private static void testHoldDoesNotReset() {
        GameApi api = new DefaultGameApi(2026L);
        api.setDifficulty(Difficulty.HARD);
        GameState before = api.state();
        api.performHumanAction(ActionType.HOLD);
        GameState after = api.state();
        require(after.turnNumber() == before.turnNumber() + 1,
                "Hold should advance one turn, not reset the match.");
        require(after.arenaSeed() == before.arenaSeed(),
                "Hold should not generate another arena.");
        require(after.difficulty() == Difficulty.HARD,
                "Hold should preserve the selected difficulty.");
    }

    private static void testNoHiddenState() {
        for (ActionType type : ActionType.values()) {
            require(!type.name().equals("HIDE"), "Hide must not be available as an action.");
        }
        GameState state = GameState.newRandomArena(2026L);
        require(GameRules.legalActions(state).stream().noneMatch(a -> a.label().equalsIgnoreCase("Hide")),
                "Neither player should have Hide in the legal action list.");
        require(GameRules.legalActions(state.withTurn(Side.AI)).stream()
                .noneMatch(a -> a.label().equalsIgnoreCase("Hide")),
                "The AI must not be offered a Hide action.");
    }

    private static void testAggressiveBossChasesWhenHealthyOrWounded() {
        Board board = Board.empty(8, 8);
        UnitState human = unit("Human", Side.HUMAN, new Position(4, 4));
        for (int hp : new int[] {100, 20, 1}) {
            UnitState boss = new UnitState("Boss", Side.AI,
                    new Position(0, 0), hp, 100, false);
            GameState starting = state(board, human, boss, Side.AI, 5);

            require(GameRules.legalActions(starting).size() == 1,
                    "Out-of-range boss should chase instead of waiting or retreating.");
            require(GameRules.isLegal(starting, ActionType.APPROACH),
                    "Boss must be able to approach.");
            require(!GameRules.isLegal(starting, ActionType.RETREAT),
                    "Boss cannot retreat when already outside attack range.");
            require(!GameRules.isLegal(starting, ActionType.HOLD),
                    "Boss must not idle while the human is out of range.");

            DecisionResult decision = new AlphaBeta().chooseAction(starting, 4);
            require(decision.action().type() == ActionType.APPROACH,
                    "Alpha-Beta boss should pursue when the human is not adjacent.");
            GameState moved = GameRules.applyForSearch(starting, decision.action()).state();
            require(moved.ai().position().manhattanDistance(human.position()) == 7,
                    "Boss should take one tile toward the human on an empty board.");
        }
    }

    private static void testBossStaysToFightAtCloseRange() {
        Board board = Board.empty(6, 6);
        UnitState human = unit("Human", Side.HUMAN, new Position(2, 2));
        UnitState boss = unit("Boss", Side.AI, new Position(2, 3));
        GameState starting = state(board, human, boss, Side.AI, 0);

        require(GameRules.isLegal(starting, ActionType.ATTACK),
                "Boss must be able to attack when adjacent.");
        require(GameRules.isLegal(starting, ActionType.DEFEND),
                "Boss should retain an option to guard in close combat.");
        require(!GameRules.isLegal(starting, ActionType.RETREAT),
                "A healthy boss should not retreat without a threat.");
        DecisionResult mm = new Minimax().chooseAction(starting, 4);
        DecisionResult ab = new AlphaBeta().chooseAction(starting, 4);
        require(mm.action().type() == ab.action().type(),
                "Both algorithms must agree on boss combat decisions.");
    }

    private static void testBossRetreatAndReturn() {
        Board board = Board.empty(8, 8);
        UnitState human = unit("Human", Side.HUMAN, new Position(4, 4));
        UnitState boss = new UnitState("Boss", Side.AI, new Position(4, 5), 8, 100, false);
        for (Difficulty level : Difficulty.values()) {
            GameState state = new GameState(board, human, boss, Side.AI, 10, 1L, 5, level);
            require(GameRules.isLegal(state, ActionType.RETREAT), "Threatened boss can retreat.");
            DecisionResult mm = new Minimax().chooseAction(state, level.searchDepth());
            DecisionResult ab = new AlphaBeta().chooseAction(state, level.searchDepth());
            require(mm.action().type() == ActionType.RETREAT && ab.action().type() == ActionType.RETREAT,
                    "A wounded boss should avoid a lethal immediate strike.");
            require(mm.score() == ab.score(), "Both algorithms must agree on the retreat score.");
            GameState retreated = GameRules.applyForSearch(state, ab.action()).state();
            require(retreated.ai().position().manhattanDistance(human.position()) == 2,
                    "Boss should retreat by one tile.");
            GameState next = GameRules.applyForSearch(retreated, GameAction.hold()).state();
            require(GameRules.legalActions(next).getFirst().type() == ActionType.APPROACH,
                    "Boss must resume the chase.");
            GameState back = GameRules.applyForSearch(next, GameAction.approach()).state();
            GameState nextCombat = GameRules.applyForSearch(back, GameAction.hold()).state();
            require(!GameRules.isLegal(nextCombat, ActionType.RETREAT), "Cooldown prevents repeated retreats.");
        }
    }

    private static void testBossFollowsAStarAroundObstacles() {
        // The wall forces a detour. Manhattan distance may temporarily grow,
        // but the boss must follow the valid A* path instead of giving up.
        boolean[][] walls = new boolean[7][7];
        walls[2][3] = true;
        walls[3][3] = true;
        walls[4][3] = true;
        Board board = new Board(walls);
        UnitState human = unit("Human", Side.HUMAN, new Position(3, 4));
        UnitState boss = unit("Boss", Side.AI, new Position(3, 2));
        GameState current = state(board, human, boss, Side.AI, 0);

        int moved = 0;
        while (current.ai().position().manhattanDistance(human.position()) > 1 && moved < 20) {
            require(GameRules.legalActions(current).get(0).type() == ActionType.APPROACH,
                    "Boss should keep chasing around an obstacle wall.");
            GameState next = GameRules.applyForSearch(current, GameAction.approach()).state();
            require(!next.ai().position().equals(current.ai().position()),
                    "Boss should actually move through the detour.");
            require(board.isWalkable(next.ai().position()),
                    "A* chase must avoid walls.");
            current = next.withTurn(Side.AI);
            moved++;
        }
        require(current.ai().position().manhattanDistance(human.position()) == 1,
                "Boss should reach melee range through the maze.");
    }

    private static void testApiReset() {
        GameApi api = new DefaultGameApi(777L);
        long seed = api.state().arenaSeed();
        api.resetArena();
        require(api.state().arenaSeed() == seed, "Reset should keep the same arena seed.");
    }

    private static void testMinimaxAlphaBetaConsistency() {
        GameState state = GameState.newRandomArena(9988L).withTurn(Side.AI);
        DecisionResult minimax = new Minimax().chooseAction(state, 4);
        DecisionResult alphaBeta = new AlphaBeta().chooseAction(state, 4);

        require(minimax.action() != null && alphaBeta.action() != null,
                "Both searches must return an action.");
        require(minimax.action().type() == alphaBeta.action().type(),
                "Minimax and Alpha-Beta should choose the same move.");
        require(Math.abs(minimax.score() - alphaBeta.score()) < 0.0001,
                "Search scores should match.");
        require(alphaBeta.nodesVisited() <= minimax.nodesVisited(),
                "Alpha-Beta should not visit more nodes than Minimax.");
    }

    private static void testSearchAgreementAcrossDifficulties() {
        Board board = Board.empty(8, 8);
        UnitState human = unit("H", Side.HUMAN, new Position(3, 3));
        for (Difficulty level : Difficulty.values()) {
            for (int hp : new int[] {100, 40, 15}) {
                for (int distance : new int[] {1, 2, 4}) {
                    UnitState boss = new UnitState("B", Side.AI, new Position(3, 3 + distance), hp, 100, false);
                    GameState state = new GameState(board, human, boss, Side.AI, 12, 5L, 5, level);
                    DecisionResult mm = new Minimax().chooseAction(state, level.searchDepth());
                    DecisionResult ab = new AlphaBeta().chooseAction(state, level.searchDepth());
                    require(mm.action().equals(ab.action()), "Both searches must select the same action.");
                    require(mm.score() == ab.score(), "Both searches must return the same score.");
                    require(ab.nodesVisited() <= mm.nodesVisited(), "Pruning must not increase nodes.");
                }
            }
        }
    }

    private static UnitState unit(String name, Side side, Position position) {
        return new UnitState(name, side, position, 100, 100, false);
    }

    private static GameState state(
            Board board,
            UnitState human,
            UnitState ai,
            Side turn,
            int attackCharge
    ) {
        return new GameState(board, human, ai, turn, 1, 1L, attackCharge);
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
