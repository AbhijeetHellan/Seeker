package ai.engine;

import ai.models.GameState;
import ai.models.Side;
import ai.models.UnitState;

// Higher scores favor the boss.
public final class Evaluator {
    private Evaluator() {
    }

    public static double evaluate(GameState state) {
        if (!state.ai().isAlive()) {
            return -100_000 + state.turnNumber();
        }
        if (!state.human().isAlive()) {
            return 100_000 - state.turnNumber();
        }
        if (state.isTerminal()) {
            return 0;
        }

        UnitState ai = state.ai();
        UnitState human = state.human();
        int distance = ai.position().manhattanDistance(human.position());
        boolean threatened = ai.healthPercent() <= 45 || state.powerStrikeReady();

        // Health and damage remain the main objectives.
        double score = (ai.health() - human.health()) * 5.5;
        score -= state.humanAttackCharge() * 2.0;

        // Aggression rewards pursuing and engaging the player.
        double aggressive = -5.0 * distance;
        if (distance == 1) {
            aggressive += 18.0;
        }

        // Tactical play values defense and a little space when threatened.
        double tactical = -1.8 * distance;
        if (distance == 1) {
            tactical += state.turn() == Side.AI ? 34 : -24;
            if (state.powerStrikeReady()) {
                tactical -= 32;
            }
        } else if (distance == 2 && threatened) {
            tactical += 24;
        }
        if (ai.defending() && distance == 1) {
            tactical += threatened ? 18 : 8;
        }
        if (human.defending() && distance == 1) {
            tactical -= 7;
        }
        // A timely retreat can buy a safer turn before the boss attacks again.
        int sinceRetreat = state.turnNumber() - state.lastAiRetreatTurn();
        if (sinceRetreat <= 6) {
            tactical += 60 - 4 * sinceRetreat;
        }
        // Blend the two styles, not random actions.
        return score + 0.60 * aggressive + 0.40 * tactical;
    }
}
