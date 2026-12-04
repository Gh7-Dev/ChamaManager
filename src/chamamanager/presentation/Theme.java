package chamamanager.presentation;

import java.awt.*;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.border.TitledBorder;
import javax.swing.table.DefaultTableCellRenderer;

/**
 * Shared look-and-feel for every Chama Manager screen. Extracted from the
 * redesigned MemberDashboard. Do NOT hard-code colours, fonts or paddings in
 * screens: call these helpers instead.
 */
public final class Theme {

    private Theme() {
    }

    // ---- palette (same hex values the MemberDashboard already uses) ----
    public static final Color GREEN = new Color(0x1B7F3B); // CONFIRMED, PAID, positive money
    public static final Color AMBER = new Color(0xB26A00); // PENDING, waiting on someone
    public static final Color RED = new Color(0xB00020); // REJECTED, DEFAULTED, errors
    public static final Color BLUE = new Color(0x1565C0); // ACTIVE, neutral info
    public static final Color BORDER = new Color(0xCCCCCC); // card / panel outlines
    public static final Color MUTED = Color.DARK_GRAY;     // card captions, hints

    // ---- typography ----
    public static final Font TITLE = new Font("SansSerif", Font.BOLD, 22);
    public static final Font CARD_VALUE = new Font("SansSerif", Font.BOLD, 20);

    // ---- spacing ----
    public static final int PAGE_PAD = 16;  // left/right padding of a screen
    public static final int ROW_HEIGHT = 24; // table rows

    /**
     * Screen title row: big bold text, 14/16/6/16 padding.
     */
    public static JPanel header(String text) {
        JPanel header = new JPanel(new BorderLayout());
        header.setBorder(new EmptyBorder(14, PAGE_PAD, 6, PAGE_PAD));
        JLabel title = new JLabel(text);
        title.setFont(TITLE);
        header.add(title, BorderLayout.NORTH);
        return header;
    }

    /**
     * Summary card: grey caption on top, big coloured value below.
     */
    public static JPanel card(String caption, JLabel value, Color valueColor) {
        JPanel card = new JPanel(new BorderLayout());
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER),
                new EmptyBorder(8, 12, 8, 12)));
        JLabel t = new JLabel(caption);
        t.setForeground(MUTED);
        value.setFont(CARD_VALUE);
        value.setForeground(valueColor);
        card.add(t, BorderLayout.NORTH);
        card.add(value, BorderLayout.CENTER);
        return card;
    }

    /**
     * Applies the standard table look. Pass statusCol = -1 if it has no status
     * column.
     */
    public static void styleTable(JTable table, int statusCol) {
        table.setRowHeight(ROW_HEIGHT);
        table.setFillsViewportHeight(true);
        table.getTableHeader().setReorderingAllowed(false);
        if (statusCol >= 0) {
            table.getColumnModel().getColumn(statusCol).setCellRenderer(new StatusRenderer());
        }
    }

    /**
     * Titled, scrollable table block (the "My Contributions" look).
     */
    public static JPanel tablePanel(String title, JTable table, int statusCol) {
        styleTable(table, statusCol);
        JPanel p = new JPanel(new BorderLayout());
        p.setBorder(new TitledBorder(title));
        p.add(new JScrollPane(table), BorderLayout.CENTER);
        return p;
    }

    /**
     * Bottom bar: message/hint on the left, buttons on the right.
     */
    public static JPanel footer(JComponent left, JComponent... buttons) {
        JPanel south = new JPanel(new BorderLayout());
        south.setBorder(new EmptyBorder(6, PAGE_PAD, 10, PAGE_PAD));
        south.add(left, BorderLayout.CENTER);
        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        for (JComponent b : buttons) {
            right.add(b);
        }
        south.add(right, BorderLayout.EAST);
        return south;
    }

    /**
     * Pads a whole screen/panel the standard amount.
     */
    public static void padPage(JComponent c) {
        c.setBorder(new EmptyBorder(0, PAGE_PAD, 0, PAGE_PAD));
    }

    /**
     * Colours a status column and bolds it.
     */
    public static class StatusRenderer extends DefaultTableCellRenderer {

        @Override
        public Component getTableCellRendererComponent(JTable t, Object v, boolean sel,
                boolean focus, int r, int c) {
            Component comp = super.getTableCellRendererComponent(t, v, sel, focus, r, c);
            String s = v == null ? "" : v.toString();
            if (!sel) {
                switch (s) {
                    case "CONFIRMED":
                    case "PAID":
                        comp.setForeground(GREEN);
                        break;
                    case "PENDING":
                        comp.setForeground(AMBER);
                        break;
                    case "REJECTED":
                    case "DEFAULTED":
                        comp.setForeground(RED);
                        break;
                    case "ACTIVE":
                        comp.setForeground(BLUE);
                        break;
                    default:
                        comp.setForeground(Color.BLACK);
                }
            }
            comp.setFont(comp.getFont().deriveFont(Font.BOLD));
            return comp;
        }
    }
}
