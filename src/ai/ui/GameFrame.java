package ai.ui;

import ai.api.AiTurnResult;
import ai.api.DefaultGameApi;
import ai.api.GameApi;
import ai.ui.UIStyle.DarkButton;
import ai.engine.*;
import ai.experiment.ComparisonSample;
import ai.experiment.CsvRecorder;
import ai.models.*;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.plaf.basic.BasicScrollBarUI;
import javax.swing.plaf.basic.BasicProgressBarUI;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

public final class GameFrame extends JFrame {
    private static final Color BG = new Color(14, 19, 29);
    private static final Color PANEL = new Color(23, 29, 41);
    private static final Color TEXT = new Color(228, 232, 240);
    private static final Color MUTED = new Color(157, 166, 183);

    private final GameApi game;
    private GameState state;
    private final BoardPanel boardPanel;
    private final UnitStatusPanel humanStatus = new UnitStatusPanel(Side.HUMAN);
    private final UnitStatusPanel aiStatus = new UnitStatusPanel(Side.AI);
    private final EfficiencyChartPanel chartPanel = new EfficiencyChartPanel();
    private final List<ComparisonSample> samples = new ArrayList<>();

    private final JLabel turnLabel = label("", 18, Font.BOLD, TEXT);
    private final JLabel arenaLabel = label("", 11, Font.PLAIN, MUTED);
    private final JLabel aStarLabel = label("A*: waiting for a path", 12, Font.PLAIN, MUTED);
    private final JLabel minimaxStats = label("Minimax: —", 12, Font.PLAIN, TEXT);
    private final JLabel alphaStats = label("Alpha-Beta: —", 12, Font.PLAIN, TEXT);
    private final JLabel sameMoveLabel = label("Live comparison starts on the AI turn", 11, Font.BOLD, MUTED);
    private final JLabel depthLabel = label("AI Depth: 5", 11, Font.BOLD, TEXT);
    private final JComboBox<Difficulty> difficultyChoice = new JComboBox<>(Difficulty.values());
    private final JLabel difficultyHint = label("Choose before your first turn", 11, Font.PLAIN, MUTED);
    private final JLabel tacticalHint = label(
            "Human 5–15 damage • AI damage depends on difficulty • 5 attacks unlock a 15-damage Power Strike",
            11,
            Font.PLAIN,
            new Color(109, 205, 158)
    );
    private final JTextArea logArea = new JTextArea();

    // Manual movement controls.
    private final DarkButton upButton = button("W  ↑", DarkButton.Style.NORMAL);
    private final DarkButton leftButton = button("A  ←", DarkButton.Style.NORMAL);
    private final DarkButton downButton = button("S  ↓", DarkButton.Style.NORMAL);
    private final DarkButton rightButton = button("D  →", DarkButton.Style.NORMAL);

    // Tactical actions.
    private final DarkButton attackButton = button("F  Attack", DarkButton.Style.DANGER);
    private final DarkButton powerStrikeButton = button("G  Power Strike (0/5)", DarkButton.Style.PRIMARY);
    private final DarkButton defendButton = button("E  Defend", DarkButton.Style.NORMAL);
    private final DarkButton approachButton = button("R  A* Move", DarkButton.Style.PRIMARY);
    private final DarkButton retreatButton = button("X  Retreat", DarkButton.Style.NORMAL);
    private final DarkButton holdButton = button("Space  Hold", DarkButton.Style.NORMAL);

    private final DarkButton newArenaButton = button("New Random Arena", DarkButton.Style.PRIMARY);
    private final DarkButton resetButton = button("Reset Match", DarkButton.Style.NORMAL);
    private int aiTurnCounter = 0;
    private boolean aiThinking = false;

    public GameFrame() {
        super("Seeker — A* / Minimax / Alpha-Beta");
        game = new DefaultGameApi(newSeed());
        state = game.state();
        boardPanel = new BoardPanel(state);

        setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
        setMinimumSize(new Dimension(1240, 820));
        setSize(1500, 940);
        setLocationRelativeTo(null);
        getContentPane().setBackground(BG);
        setLayout(new BorderLayout());

        add(buildHeader(), BorderLayout.NORTH);
        add(buildMain(), BorderLayout.CENTER);
        wireActions();
        // Space must only run the Hold action, even after clicking Reset Match.
        getRootPane().setDefaultButton(null);
        CsvRecorder.reset();
        refreshUi();
        appendLog("New arena generated automatically. Use W/A/S/D to move one tile per turn.");
        appendLog("Human attacks roll 5–15 damage; AI damage and search depth depend on the selected difficulty.");
        appendLog("Select Easy, Medium, or Hard before your first move; difficulty locks once a match begins.");
        appendLog("After 5 human attacks, press G for a guaranteed 15-damage Power Strike.");
    }

    private JPanel buildHeader() {
        JPanel header = new JPanel(new BorderLayout());
        header.setBackground(new Color(18, 24, 35));
        header.setBorder(new EmptyBorder(14, 20, 14, 20));

        JPanel titles = transparentPanel(new GridLayout(2, 1));
        titles.add(label("SEEKER", 24, Font.BOLD, new Color(244, 247, 252)));
        titles.add(label("A* Manhattan  •  Minimax vs Alpha-Beta  •  WASD tactical movement  •  randomized combat",
                12, Font.PLAIN, MUTED));

        JPanel tools = transparentPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        tools.add(resetButton);
        tools.add(newArenaButton);
        header.add(titles, BorderLayout.WEST);
        header.add(tools, BorderLayout.EAST);
        return header;
    }

    private JSplitPane buildMain() {
        JPanel left = new JPanel(new BorderLayout(10, 10));
        left.setBackground(BG);
        left.setBorder(new EmptyBorder(14, 14, 14, 7));
        left.add(boardPanel, BorderLayout.CENTER);
        left.add(buildActionBar(), BorderLayout.SOUTH);

        JScrollPane rightScroll = new JScrollPane(buildRightPanel());
        styleScrollPane(rightScroll);
        rightScroll.getVerticalScrollBar().setUnitIncrement(18);
        rightScroll.getViewport().setBackground(BG);

        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, left, rightScroll);
        split.setResizeWeight(0.56);
        split.setDividerLocation(0.56);
        split.setDividerSize(5);
        split.setBorder(null);
        split.setBackground(BG);
        return split;
    }

    private JPanel buildActionBar() {
        JPanel outer = cardPanel(new BorderLayout(12, 10));

        JPanel top = transparentPanel(new BorderLayout());
        JPanel labels = transparentPanel(new GridLayout(2, 1));
        labels.add(label("HUMAN CONTROLS", 11, Font.BOLD, MUTED));
        labels.add(tacticalHint);
        top.add(labels, BorderLayout.WEST);
        top.add(aStarLabel, BorderLayout.EAST);

        JPanel movement = transparentPanel(new GridLayout(3, 3, 5, 5));
        movement.setPreferredSize(new Dimension(215, 128));
        movement.add(blankCell());
        movement.add(upButton);
        movement.add(blankCell());
        movement.add(leftButton);
        JLabel wasd = label("WASD", 12, Font.BOLD, new Color(122, 132, 149));
        wasd.setHorizontalAlignment(SwingConstants.CENTER);
        movement.add(wasd);
        movement.add(rightButton);
        movement.add(blankCell());
        movement.add(downButton);
        movement.add(blankCell());

        JPanel tactics = transparentPanel(new GridLayout(2, 4, 7, 7));
        tactics.add(attackButton);
        tactics.add(powerStrikeButton);
        tactics.add(defendButton);
        tactics.add(approachButton);
        tactics.add(retreatButton);
        tactics.add(holdButton);
        JLabel turnHelp = label("5 attacks unlock Power Strike", 11, Font.PLAIN, MUTED);
        turnHelp.setHorizontalAlignment(SwingConstants.CENTER);
        tactics.add(turnHelp);
        tactics.add(blankCell());

        JPanel center = transparentPanel(new BorderLayout(12, 0));
        center.add(movement, BorderLayout.WEST);
        center.add(tactics, BorderLayout.CENTER);

        outer.add(top, BorderLayout.NORTH);
        outer.add(center, BorderLayout.CENTER);
        return outer;
    }

    private JPanel buildRightPanel() {
        JPanel right = new JPanel();
        right.setBackground(BG);
        right.setBorder(new EmptyBorder(14, 8, 20, 14));
        right.setLayout(new BoxLayout(right, BoxLayout.Y_AXIS));

        JPanel match = cardPanel(new BorderLayout(8, 8));
        JPanel matchLabels = transparentPanel(new GridLayout(2, 1));
        matchLabels.add(turnLabel);
        matchLabels.add(arenaLabel);
        match.add(matchLabels, BorderLayout.CENTER);
        match.setMaximumSize(new Dimension(Integer.MAX_VALUE, 72));
        addSection(right, match, 10);

        humanStatus.setMaximumSize(new Dimension(Integer.MAX_VALUE, 96));
        aiStatus.setMaximumSize(new Dimension(Integer.MAX_VALUE, 96));
        addSection(right, humanStatus, 8);
        addSection(right, aiStatus, 10);

        JPanel settings = cardPanel(new BorderLayout(10, 8));
        settings.add(label("DIFFICULTY SETTINGS", 11, Font.BOLD, MUTED), BorderLayout.WEST);

        JPanel difficultyControls = transparentPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        difficultyChoice.setSelectedItem(state.difficulty());
        UIStyle.styleDifficulty(difficultyChoice);
        difficultyControls.add(difficultyChoice);
        difficultyControls.add(depthLabel);
        settings.add(difficultyControls, BorderLayout.EAST);

        JPanel difficultyInfo = transparentPanel(new GridLayout(2, 1, 0, 4));
        difficultyInfo.add(difficultyHint);
        difficultyInfo.add(label("A*: Manhattan • Minimax and Alpha-Beta use identical search depth.",
                11, Font.PLAIN, MUTED));
        settings.add(difficultyInfo, BorderLayout.SOUTH);
        settings.setMaximumSize(new Dimension(Integer.MAX_VALUE, 108));
        addSection(right, settings, 10);

        JPanel comparison = cardPanel(new BorderLayout(8, 8));
        comparison.add(label("LIVE ALGORITHM COMPARISON", 11, Font.BOLD, MUTED), BorderLayout.NORTH);
        JPanel metrics = transparentPanel(new GridLayout(3, 1, 0, 4));
        metrics.add(minimaxStats);
        metrics.add(alphaStats);
        metrics.add(sameMoveLabel);
        comparison.add(metrics, BorderLayout.CENTER);
        comparison.setMaximumSize(new Dimension(Integer.MAX_VALUE, 116));
        addSection(right, comparison, 10);

        chartPanel.setMaximumSize(new Dimension(Integer.MAX_VALUE, 275));
        addSection(right, chartPanel, 10);

        JPanel defenseCard = cardPanel(new BorderLayout(8, 6));
        defenseCard.add(label("TACTICAL TIPS", 11, Font.BOLD, new Color(109, 205, 158)), BorderLayout.NORTH);
        JTextArea defenseText = new JTextArea(
                "1. Move around rocks with W/A/S/D or use R for A* movement.\n" +
                "2. Press E to defend and reduce incoming normal-attack damage.\n" +
                "3. Press Space to hold position and let the AI take its turn.\n" +
                "4. F attacks when the opponent is adjacent.\n" +
                "5. After five normal attacks, G uses a 15-damage Power Strike."
        );
        styleReadOnlyText(defenseText);
        defenseCard.add(defenseText, BorderLayout.CENTER);
        defenseCard.setMaximumSize(new Dimension(Integer.MAX_VALUE, 130));
        addSection(right, defenseCard, 10);

        JPanel logCard = cardPanel(new BorderLayout(8, 8));
        logCard.add(label("EVENT LOG", 11, Font.BOLD, MUTED), BorderLayout.NORTH);
        logArea.setEditable(false);
        logArea.setLineWrap(true);
        logArea.setWrapStyleWord(true);
        logArea.setRows(8);
        logArea.setBackground(new Color(18, 23, 33));
        logArea.setForeground(new Color(201, 209, 222));
        logArea.setCaretColor(new Color(226, 232, 240));
        logArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 11));
        JScrollPane logScroll = new JScrollPane(logArea);
        styleScrollPane(logScroll);
        logScroll.setBorder(BorderFactory.createLineBorder(new Color(58, 67, 83)));
        logCard.add(logScroll, BorderLayout.CENTER);
        logCard.setMaximumSize(new Dimension(Integer.MAX_VALUE, 220));
        right.add(logCard);
        return right;
    }

    private static void addSection(JPanel parent, JComponent section, int gap) {
        parent.add(section);
        parent.add(Box.createVerticalStrut(gap));
    }

    private void wireActions() {
        // Buttons and keyboard shortcuts use the same action.
        connect(upButton, KeyEvent.VK_W, "moveUp", () -> performHumanMove(-1, 0));
        connect(downButton, KeyEvent.VK_S, "moveDown", () -> performHumanMove(1, 0));
        connect(leftButton, KeyEvent.VK_A, "moveLeft", () -> performHumanMove(0, -1));
        connect(rightButton, KeyEvent.VK_D, "moveRight", () -> performHumanMove(0, 1));
        connect(attackButton, KeyEvent.VK_F, "attack", () -> performHumanAction(ActionType.ATTACK));
        connect(powerStrikeButton, KeyEvent.VK_G, "powerStrike", () -> performHumanAction(ActionType.POWER_STRIKE));
        connect(defendButton, KeyEvent.VK_E, "defend", () -> performHumanAction(ActionType.DEFEND));
        connect(approachButton, KeyEvent.VK_R, "approach", () -> performHumanAction(ActionType.APPROACH));
        connect(retreatButton, KeyEvent.VK_X, "retreat", () -> performHumanAction(ActionType.RETREAT));
        connect(holdButton, KeyEvent.VK_SPACE, "hold", () -> performHumanAction(ActionType.HOLD));

        difficultyChoice.addActionListener(e -> {
            Difficulty selected = (Difficulty) difficultyChoice.getSelectedItem();
            if (selected != null && selected != state.difficulty() && !aiThinking) {
                try {
                    game.setDifficulty(selected);
                    state = game.state();
                    resetUiForArena();
                    appendLog(selected + " difficulty selected before the match. "
                            + "AI damage: " + selected.minAiDamage() + "–" + selected.maxAiDamage()
                            + "; search depth: " + selected.searchDepth() + ".");
                } catch (IllegalStateException ex) {
                    // Restore the saved selection if this match has already started.
                    difficultyChoice.setSelectedItem(state.difficulty());
                    appendLog("Difficulty is locked during a match. Reset or start a new arena to change it.");
                }
            }
        });
        resetButton.addActionListener(e -> resetSameArena());
        newArenaButton.addActionListener(e -> newArena());
    }

    private void connect(JButton button, int key, String name, Runnable action) {
        button.addActionListener(e -> action.run());
        JRootPane root = getRootPane();
        root.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(key, 0), name);
        root.getActionMap().put(name, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                action.run();
            }
        });
    }

    private void performHumanMove(int dRow, int dCol) {
        if (!canHumanAct()) return;
        ActionOutcome outcome = game.moveHuman(dRow, dCol);
        if (outcome.state() == state) {
            Toolkit.getDefaultToolkit().beep();
            appendLog(outcome.description());
            return;
        }
        state = game.state();
        boardPanel.setPath(List.of());
        aStarLabel.setText("Manual movement: W/A/S/D");
        finishHumanTurn(outcome);
    }

    private void performHumanAction(ActionType type) {
        if (!canHumanAct()) return;
        if (!game.isLegal(type)) {
            Toolkit.getDefaultToolkit().beep();
            appendLog(type + " is not legal right now.");
            return;
        }

        ActionOutcome outcome = game.performHumanAction(type);
        state = game.state();
        showPath(outcome.pathResult());
        finishHumanTurn(outcome);
    }

    // Update the display before handing the turn to the AI.
    private void finishHumanTurn(ActionOutcome outcome) {
        appendLog(outcome.description());
        refreshUi();
        if (state.isTerminal()) finishGame();
        else runAiTurn();
    }

    private boolean canHumanAct() {
        if (aiThinking || state.turn() != Side.HUMAN) return false;
        if (state.isTerminal()) {
            JOptionPane.showMessageDialog(this, state.winnerText(), "Match finished", JOptionPane.INFORMATION_MESSAGE);
            return false;
        }
        return true;
    }

    private void runAiTurn() {
        aiThinking = true;
        setHumanControlsEnabled(false);
        int searchDepth = state.difficulty().searchDepth();
        int gameTurnBeforeAi = state.turnNumber();
        appendLog("AI is evaluating the same state with Minimax and Alpha-Beta at depth " + searchDepth + "...");

        SwingWorker<AiTurnResult, Void> worker = new SwingWorker<>() {
            @Override
            protected AiTurnResult doInBackground() {
                return game.runAiTurn();
            }

            @Override
            protected void done() {
                try {
                    AiTurnResult comparison = get();
                    state = game.state();
                    aiTurnCounter++;
                    ComparisonSample sample = new ComparisonSample(
                            aiTurnCounter,
                            gameTurnBeforeAi,
                            state.difficulty(),
                            comparison.minimax(),
                            comparison.alphaBeta()
                    );
                    samples.add(sample);
                    CsvRecorder.append(sample);
                    chartPanel.setSamples(samples);
                    showComparison(comparison);

                    DecisionResult chosen = comparison.alphaBeta();
                    ActionOutcome outcome = comparison.appliedOutcome();
                    if (chosen.action() == null || outcome == null) {
                        appendLog("AI had no legal action.");
                    } else {
                        showPath(outcome.pathResult());
                        appendLog("Alpha-Beta selected " + chosen.action().label() + ". " + outcome.description());
                    }
                    refreshUi();
                    if (state.isTerminal()) finishGame();
                } catch (Exception ex) {
                    ex.printStackTrace();
                    JOptionPane.showMessageDialog(GameFrame.this,
                            "AI search failed: " + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
                } finally {
                    aiThinking = false;
                    refreshUi();
                }
            }
        };
        worker.execute();
    }

    private void showComparison(AiTurnResult c) {
        DecisionResult mm = c.minimax();
        DecisionResult ab = c.alphaBeta();
        minimaxStats.setText(String.format(java.util.Locale.US,
                "Minimax       • action %-8s • nodes %,d • %.3f ms",
                actionName(mm), mm.nodesVisited(), mm.runtimeMillis()));
        alphaStats.setText(String.format(java.util.Locale.US,
                "Alpha-Beta    • action %-8s • nodes %,d • %.3f ms • cutoffs %,d",
                actionName(ab), ab.nodesVisited(), ab.runtimeMillis(), ab.cutoffs()));
        boolean same = mm.action() != null && ab.action() != null && mm.action().type() == ab.action().type();
        sameMoveLabel.setForeground(same ? new Color(91, 211, 145) : new Color(255, 187, 92));
        sameMoveLabel.setText(same
                ? "✓ Same decision — Alpha-Beta preserves the move with fewer/equal searched branches"
                : "⚠ Different tie/decision observed — inspect evaluation and search depth");
    }

    private String actionName(DecisionResult r) {
        return r.action() == null ? "NONE" : r.action().label();
    }

    private void showPath(PathResult path) {
        if (path == null) {
            boardPanel.setPath(List.of());
            return;
        }
        boardPanel.setPath(path.path());
        if (path.found()) {
            aStarLabel.setText(String.format(java.util.Locale.US,
                    "A* Manhattan: path %.0f • expanded %,d • %.3f ms",
                    path.pathCost(), path.nodesExpanded(), path.runtimeMillis()));
        } else {
            aStarLabel.setText("A*: no path found");
        }
    }

    private void refreshUi() {
        boardPanel.setState(state);
        humanStatus.setUnit(state.human(), state.turn() == Side.HUMAN && !aiThinking);
        aiStatus.setUnit(state.ai(), state.turn() == Side.AI || aiThinking);
        String turnText = state.turn() + " TURN  •  Turn " + state.turnNumber()
                + "/" + GameState.MAX_TURNS + "  •  Round " + ((state.turnNumber() + 1) / 2);
        turnLabel.setText(state.isTerminal() ? state.winnerText() : turnText);
        arenaLabel.setText("Arena seed " + state.arenaSeed() + "  •  ~20% auto obstacles  •  "
                + state.difficulty() + "  •  A* Manhattan");

        boolean humanTurn = !aiThinking && !state.isTerminal() && state.turn() == Side.HUMAN;
        setHumanControlsEnabled(humanTurn);
        attackButton.setEnabled(humanTurn && game.isLegal(ActionType.ATTACK));
        powerStrikeButton.setEnabled(humanTurn && game.isLegal(ActionType.POWER_STRIKE));
        powerStrikeButton.setText(state.powerStrikeReady()
                ? "G  Power Strike READY (15)"
                : "G  Power Strike (" + state.humanAttackCharge() + "/5)");
        approachButton.setEnabled(humanTurn && game.isLegal(ActionType.APPROACH));
        retreatButton.setEnabled(humanTurn && game.isLegal(ActionType.RETREAT));
        defendButton.setEnabled(humanTurn && game.isLegal(ActionType.DEFEND));
        holdButton.setEnabled(humanTurn && game.isLegal(ActionType.HOLD));
        boolean beforeFirstMove = state.turnNumber() == 1 && !aiThinking && !state.isTerminal();
        difficultyChoice.setEnabled(beforeFirstMove);
        if (difficultyChoice.getSelectedItem() != state.difficulty()) {
            difficultyChoice.setSelectedItem(state.difficulty());
        }
        depthLabel.setText("AI Depth: " + state.difficulty().searchDepth());
        difficultyHint.setText(beforeFirstMove
                ? "Choose difficulty before your first move. Locks once the game starts."
                : "Difficulty locked for this match; reset/new arena to change it.");
    }

    private void resetSameArena() {
        if (aiThinking) return;
        game.resetArena();
        state = game.state();
        resetUiForArena();
        appendLog("Match reset on the same generated arena.");
    }

    private void newArena() {
        if (aiThinking) return;
        game.newArena(newSeed());
        state = game.state();
        resetUiForArena();
        appendLog("Generated a new random arena. A reachable path between both units is guaranteed.");
    }

    private void resetUiForArena() {
        samples.clear();
        aiTurnCounter = 0;
        CsvRecorder.reset();
        chartPanel.setSamples(samples);
        boardPanel.setPath(List.of());
        minimaxStats.setText("Minimax: —");
        alphaStats.setText("Alpha-Beta: —");
        sameMoveLabel.setForeground(MUTED);
        sameMoveLabel.setText("Live comparison starts on the AI turn");
        aStarLabel.setText("A* Manhattan: waiting for a path");
        logArea.setText("");
        refreshUi();
    }

    private void finishGame() {
        setHumanControlsEnabled(false);
        appendLog("MATCH COMPLETE: " + state.winnerText());
        JOptionPane.showMessageDialog(this, state.winnerText(), "Match Complete", JOptionPane.INFORMATION_MESSAGE);
    }

    private void appendLog(String message) {
        String time = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss"));
        logArea.append("[" + time + "] " + message + "\n");
        logArea.setCaretPosition(logArea.getDocument().getLength());
    }

    private void setHumanControlsEnabled(boolean enabled) {
        for (JButton control : List.of(upButton, downButton, leftButton, rightButton,
                attackButton, powerStrikeButton, approachButton, retreatButton, defendButton, holdButton)) {
            control.setEnabled(enabled);
        }
    }

    private static long newSeed() {
        return ThreadLocalRandom.current().nextLong(100_000, 9_999_999);
    }

    private JPanel cardPanel(LayoutManager layout) {
        JPanel p = new JPanel(layout);
        p.setBackground(PANEL);
        p.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(57, 66, 81)),
                new EmptyBorder(11, 12, 11, 12)));
        return p;
    }

    private static JLabel label(String text, int size, int style, Color color) {
        JLabel label = new JLabel(text);
        label.setForeground(color);
        label.setFont(label.getFont().deriveFont(style, (float) size));
        return label;
    }

    private static DarkButton button(String text, DarkButton.Style style) {
        return new DarkButton(text, style);
    }

    private static JPanel transparentPanel(LayoutManager layout) {
        JPanel panel = new JPanel(layout);
        panel.setOpaque(false);
        return panel;
    }

    private static JPanel blankCell() {
        return transparentPanel(new FlowLayout());
    }

    private static void styleReadOnlyText(JTextArea area) {
        area.setEditable(false);
        area.setFocusable(false);
        area.setOpaque(false);
        area.setForeground(new Color(190, 198, 212));
        area.setFont(area.getFont().deriveFont(11.5f));
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setBorder(null);
    }

    private static void styleScrollPane(JScrollPane pane) {
        pane.setBorder(null);
        pane.setBackground(BG);
        pane.getViewport().setBackground(BG);
        pane.getVerticalScrollBar().setBackground(new Color(17, 22, 32));
        pane.getVerticalScrollBar().setUI(new BasicScrollBarUI() {
            @Override protected void configureScrollBarColors() {
                thumbColor = new Color(64, 74, 91);
                trackColor = new Color(17, 22, 32);
            }
            @Override protected JButton createDecreaseButton(int orientation) { return zeroButton(); }
            @Override protected JButton createIncreaseButton(int orientation) { return zeroButton(); }
            private JButton zeroButton() {
                JButton b = new JButton();
                b.setPreferredSize(new Dimension(0, 0));
                b.setMinimumSize(new Dimension(0, 0));
                b.setMaximumSize(new Dimension(0, 0));
                return b;
            }
        });
    }

    // Displays a unit name, current status and health.
    private static final class UnitStatusPanel extends JPanel {
        private final JLabel nameLabel = new JLabel();
        private final JLabel statusLabel = new JLabel();
        private final JProgressBar healthBar = new JProgressBar(0, 100);
        private final Side side;

        UnitStatusPanel(Side side) {
            this.side = side;
            setOpaque(true);
            setBackground(new Color(29, 35, 48));
            setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createLineBorder(new Color(67, 77, 96)),
                    new EmptyBorder(10, 12, 10, 12)));
            setLayout(new BorderLayout(8, 6));

            nameLabel.setForeground(new Color(235, 239, 246));
            nameLabel.setFont(nameLabel.getFont().deriveFont(Font.BOLD, 15f));
            statusLabel.setForeground(new Color(190, 198, 212));
            statusLabel.setFont(statusLabel.getFont().deriveFont(12f));

            healthBar.setStringPainted(true);
            healthBar.setBorderPainted(false);
            healthBar.setBackground(new Color(43, 50, 64));
            healthBar.setForeground(side == Side.HUMAN ? new Color(65, 150, 255) : new Color(236, 83, 83));
            healthBar.setUI(new BasicProgressBarUI() {
                @Override protected Color getSelectionBackground() { return new Color(242, 245, 250); }
                @Override protected Color getSelectionForeground() { return new Color(242, 245, 250); }
            });

            JPanel labels = new JPanel(new GridLayout(2, 1, 0, 2));
            labels.setOpaque(false);
            labels.add(nameLabel);
            labels.add(statusLabel);
            add(labels, BorderLayout.CENTER);
            add(healthBar, BorderLayout.SOUTH);
        }

        void setUnit(UnitState unit, boolean activeTurn) {
            nameLabel.setText((side == Side.HUMAN ? "HUMAN  •  " : "AI  •  ") + unit.name());
            String state = unit.defending() ? "Defending" : "Ready";
            if (activeTurn) state += "  •  ACTIVE TURN";
            statusLabel.setText(state + "  •  Tile " + unit.position().row() + "," + unit.position().col());
            statusLabel.setForeground(new Color(190, 198, 212));
            healthBar.setValue(unit.healthPercent());
            healthBar.setString(unit.health() + " / " + unit.maxHealth() + " HP");
        }
    }
}
