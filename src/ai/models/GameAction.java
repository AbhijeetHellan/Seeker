package ai.models;

public record GameAction(ActionType type, String label) {
    // Actions are immutable, so they can be reused in the search tree.
    private static final GameAction ATTACK = new GameAction(ActionType.ATTACK, "Attack");
    private static final GameAction POWER_STRIKE = new GameAction(ActionType.POWER_STRIKE, "Power Strike");
    private static final GameAction APPROACH = new GameAction(ActionType.APPROACH, "A* Move");
    private static final GameAction RETREAT = new GameAction(ActionType.RETREAT, "Retreat");
    private static final GameAction DEFEND = new GameAction(ActionType.DEFEND, "Defend");
    private static final GameAction HOLD = new GameAction(ActionType.HOLD, "Hold");

    public static GameAction attack() {
        return ATTACK;
    }

    public static GameAction powerStrike() {
        return POWER_STRIKE;
    }

    public static GameAction approach() {
        return APPROACH;
    }

    public static GameAction retreat() {
        return RETREAT;
    }

    public static GameAction defend() {
        return DEFEND;
    }

    public static GameAction hold() {
        return HOLD;
    }

    @Override
    public String toString() {
        return label;
    }
}
