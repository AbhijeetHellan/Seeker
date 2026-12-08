# Seeker

**Seeker** is a tactical grid-based game built in **Java 21 and Swing**. A human player battles an AI opponent on an arena with automatically generated obstacles. The project demonstrates three AI search techniques: **A\*** pathfinding, **Minimax**, and **Alpha-Beta Pruning**.

This project is being developed as a three-person AI course project. The goal is to demonstrate a playable game **and** compare how efficiently Minimax and Alpha-Beta make decisions.

## Features

- Dark graphical interface with a human character, AI opponent, health bars, and turn counter
- Automatically generated obstacles and a reachable arena
- **A\*** navigation using **Manhattan distance only** (four-directional movement)
- **Minimax** and **Alpha-Beta Pruning** evaluating the same game position
- One live comparison graph with **two lines**: Minimax nodes visited and Alpha-Beta nodes visited
- Efficiency percentage showing how many search nodes Alpha-Beta saves
- **Easy, Medium, and Hard** difficulties that change AI search depth and attack damage
- Difficulty selection **before the first move**, locked during the match
- Random attack damage, defending, retreating, holding position, and A\*-assisted movement
- Human-only **Power Strike**, charged by five normal attacks
- CSV export/logging for algorithm comparison and later analysis
- Gradle, Checkstyle, and GitHub Actions for code-quality checks



**Boss behavior:** The AI uses a 60% aggressive and 40% tactical evaluation. It chases the player using A* and can attack, defend, or retreat when needed. Retreat has a cooldown of three AI turns.

**Arena generation:** Obstacles are randomly generated with proper spacing to prevent clutter. The generator targets 20% obstacle coverage while ensuring all open tiles are reachable and have at least two exits.

**Search performance:** Both algorithms reuse previously calculated A* paths and avoid unnecessary calculations to improve performance without changing their search logic.

## Difficulty and damage

Choose a difficulty before your first move. The dropdown locks after the match begins so that gameplay and recorded comparisons use consistent settings.

| Difficulty | AI search depth | AI normal attack | Human normal attack |
|---|---:|---:|---:|
| Easy | **4** | **4–9** damage | **5–15** damage |
| Medium | **5** | **6–12** damage | **5–15** damage |
| Hard | **6** | **8–16** damage | **5–15** damage |

- **Medium** is the default difficulty.
- The selected difficulty changes **AI damage and search depth**, not human damage. The selector stays dark when locked.
- **Reset Match** keeps the current arena and unlocks the difficulty selector for a new match.
- **New Random Arena** generates a new map and unlocks the difficulty selector.
- The search depth appears in the UI as **AI Depth: 4**, **AI Depth: 5**, or **AI Depth: 6**.

## How to play

You control the human character. After each valid human action, the AI takes its turn using Alpha-Beta decision-making. A\* is used to find paths around obstacles when automatic movement is needed.

### Keyboard controls

| Key | Action |
|---|---|
| `W` | Move up one tile |
| `A` | Move left one tile |
| `S` | Move down one tile |
| `D` | Move right one tile |
| `F` | Normal attack (when in range) |
| `G` | Power Strike (when charged and in range) |
| `E` | Defend |
| `R` | A\* Move toward the AI |
| `X` | Retreat |
| `Space` | Hold position |

These actions are also available through the game's on-screen buttons when legal.

### Combat rules

- A successful **human normal attack** deals a random **5–15 damage**.
- An **AI normal attack** deals random damage based on the selected difficulty.
- **Defend** reduces incoming normal-attack damage.
- **Power Strike** is for the human player only: after **five normal attacks**, the Power Strike button becomes available. It deals a **guaranteed 15 damage**, then the charge resets to zero.
- A match ends when a character is defeated or the **200-turn limit** is reached.

## AI algorithms

### A\* search

A\* handles automatic movement around obstacles. Seeker uses **Manhattan distance** as its only heuristic because the grid permits movement in four directions.

### Minimax

Minimax searches possible future turns and assigns scores to game positions using factors such as health, distance, attack opportunities, defense, and available movement.

### Alpha-Beta Pruning

Alpha-Beta uses the same rules, evaluation function, and search depth as Minimax, but skips branches that cannot change the final decision. **Alpha-Beta controls the AI's actual move**; Minimax is run on the same position for comparison.

To make the comparison repeatable, simulations use **expected damage values**. Random damage is rolled only when an actual attack happens in gameplay.

## Live algorithm comparison

Seeker has **one live graph containing two lines**:

- **Minimax** — nodes visited for each AI decision
- **Alpha-Beta** — nodes visited for the same decision

The horizontal axis shows AI turns, and the vertical axis shows search nodes visited. The interface also reports the latest node-saving efficiency:

```text
Efficiency (%) = (Minimax nodes - Alpha-Beta nodes) / Minimax nodes × 100
```

The comparison panel includes search depth, selected actions, execution times, and pruning statistics. There are **no separate runtime or nodes graphs**.

Experimental results are recorded in `results/live_comparison.csv`, including difficulty, turn, search depth, nodes visited, execution times, and Alpha-Beta pruning results.

## Project structure

```text
Seeker/
├── .github/
│   ├── CODEOWNERS
│   └── workflows/
│       └── gradle-check.yml
├── config/
│   └── checkstyle/
│       └── checkstyle.xml
├── src/
│   └── ai/
│       ├── App.java
│       ├── api/          # Interface between the UI and game logic
│       ├── engine/       # A*, Minimax, Alpha-Beta, evaluation
│       ├── experiment/   # Comparison data and CSV recording
│       ├── models/       # Board, game state, rules, actions, difficulty
│       └── ui/           # Swing screens, arena and live graph
├── test/
│   └── ai/
├── build.gradle
├── settings.gradle
├── .gitignore
└── README.md
```

The source code uses `src/ai/` rather than the default `src/main/java/`; this is configured in `build.gradle`.

## Requirements

- **JDK 21** (the full JDK, including `javac`)
- **Gradle** for build, run and test commands
- **Eclipse IDE** or another Java IDE (optional)