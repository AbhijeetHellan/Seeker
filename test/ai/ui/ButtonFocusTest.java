package ai.ui;

import ai.models.Difficulty;
import ai.ui.UIStyle.DarkButton;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import javax.swing.JComboBox;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

// Checks the Swing focus regression that caused Space to activate Reset Match.
public final class ButtonFocusTest {
    private ButtonFocusTest() {
    }

    public static void main(String[] args) throws Exception {
        SwingUtilities.invokeAndWait(ButtonFocusTest::checkControls);
    }

    private static void checkControls() {
        DarkButton reset = new DarkButton("Reset Match", DarkButton.Style.NORMAL);
        if (reset.isFocusable() || reset.isRequestFocusEnabled()) {
            throw new AssertionError("Game buttons must not steal Space from the Hold shortcut.");
        }
        checkDifficultyColors();
        System.out.println("Button focus and dark difficulty tests passed.");
    }

    private static void checkDifficultyColors() {
        for (String look : new String[] {UIManager.getCrossPlatformLookAndFeelClassName(),
                "javax.swing.plaf.nimbus.NimbusLookAndFeel"}) {
            try {
                UIManager.setLookAndFeel(look);
            } catch (Exception ex) {
                throw new AssertionError(ex);
            }
            JComboBox<Difficulty> box = new JComboBox<>(Difficulty.values());
            UIStyle.styleDifficulty(box);
            box.setSelectedItem(Difficulty.MEDIUM);
            box.setSize(120, 32);
            box.doLayout();
            for (boolean enabled : new boolean[] {true, false, true}) {
                box.setEnabled(enabled);
                BufferedImage image = new BufferedImage(120, 32, BufferedImage.TYPE_INT_RGB);
                Graphics2D graphics = image.createGraphics();
                box.paint(graphics);
                graphics.dispose();
                Color bg = new Color(image.getRGB(5, 5));
                if (bg.getRed() > 80 || bg.getGreen() > 80 || bg.getBlue() > 90) {
                    throw new AssertionError("Difficulty field must stay dark when enabled or disabled: " + bg);
                }
                int lightPixels = 0;
                for (int y = 5; y < 27; y++) {
                    for (int x = 8; x < 75; x++) {
                        Color pixel = new Color(image.getRGB(x, y));
                        if (pixel.getRed() > 140 && pixel.getGreen() > 140 && pixel.getBlue() > 140) {
                            lightPixels++;
                        }
                    }
                }
                if (lightPixels < 10 || lightPixels > 600) {
                    throw new AssertionError("Difficulty text must be visible on a dark background.");
                }
            }
        }
    }
}
