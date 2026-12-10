import java.awt.Color;
import java.awt.Cursor;
import java.awt.Font;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.border.EmptyBorder;
import javax.swing.plaf.basic.BasicButtonUI;

public final class Theme {
    private Theme() {}

    public static final Color BG = new Color(245, 247, 251);
    public static final Color SURFACE = Color.WHITE;
    public static final Color NAVY = new Color(25, 35, 58);
    public static final Color NAVY_LIGHT = new Color(38, 52, 82);
    public static final Color ORANGE = new Color(244, 125, 54);
    public static final Color ORANGE_DARK = new Color(222, 99, 34);
    public static final Color ORANGE_TINT = new Color(255, 245, 236);
    public static final Color TEXT = new Color(38, 47, 63);
    public static final Color MUTED = new Color(115, 125, 143);
    public static final Color WHITE = Color.WHITE;
    public static final Color GREEN = new Color(39, 153, 104);
    public static final Color GREEN_TINT = new Color(232, 248, 241);
    public static final Color RED = new Color(207, 75, 75);
    public static final Color RED_TINT = new Color(253, 238, 238);
    public static final Color BLUE = new Color(47, 111, 219);
    public static final Color BLUE_TINT = new Color(235, 243, 255);
    public static final Color PURPLE = new Color(118, 75, 189);
    public static final Color PURPLE_TINT = new Color(243, 237, 255);
    public static final Color AMBER = new Color(194, 116, 0);
    public static final Color AMBER_TINT = new Color(255, 244, 224);
    public static final Color BORDER = new Color(229, 233, 240);

    public static Font font(int size, boolean bold) {
        return new Font("SansSerif", bold ? Font.BOLD : Font.PLAIN, size);
    }

    public static void styleButton(JButton button, Color color) {
        button.setUI(new BasicButtonUI());
        button.setFont(font(13, true));
        button.setForeground(Color.WHITE);
        button.setBackground(color);
        button.setFocusPainted(false);
        button.setBorderPainted(false);
        button.setBorder(new EmptyBorder(10, 16, 10, 16));
        button.setOpaque(true);
        button.setContentAreaFilled(true);
        button.setCursor(new Cursor(Cursor.HAND_CURSOR));
    }

    public static void styleSecondaryButton(JButton button) {
        button.setUI(new BasicButtonUI());
        button.setFont(font(12, true));
        button.setForeground(TEXT);
        button.setBackground(new Color(238, 242, 248));
        button.setFocusPainted(false);
        button.setBorderPainted(true);
        button.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(BORDER),
            new EmptyBorder(8, 13, 8, 13)
        ));
        button.setOpaque(true);
        button.setContentAreaFilled(true);
        button.setCursor(new Cursor(Cursor.HAND_CURSOR));
    }

    public static void styleInput(JComponent component) {
        component.setFont(font(13, false));
        component.setForeground(TEXT);
        component.setBackground(Color.WHITE);
        component.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(BORDER),
            new EmptyBorder(8, 10, 8, 10)
        ));
    }

    public static void styleStatusPill(JLabel label, Color fg, Color bg) {
        label.setFont(font(11, true));
        label.setForeground(fg);
        label.setBackground(bg);
        label.setOpaque(true);
        label.setBorder(new EmptyBorder(5, 11, 5, 11));
    }
}
