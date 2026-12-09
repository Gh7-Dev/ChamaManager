package chamamanager.presentation;

import chamamanager.exceptions.DataAccessException;
import chamamanager.exceptions.DuplicateContributionException;
import chamamanager.logic.ContributionService;
import chamamanager.model.Contribution;
import java.awt.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.Date;
import javax.swing.*;

/**
 * Screen 1: record a contribution. Talks to ContributionService only.
 */
public class RecordContributionPanel extends JFrame {

    private static final String HINT = "New contributions stay PENDING until the Treasurer approves them.";
    private static final int MESSAGE_WIDTH = 440;  // footer message area, wraps inside this
    private static final int MAX_MESSAGE_CHARS = 140; // longer text is shortened (full text in tooltip)

    private final ContributionService service = new ContributionService();
    private final JTextField memberIdField = new JTextField(15);
    private final JTextField amountField = new JTextField(15);
    private final JTextField dateField = new JTextField(LocalDate.now().toString(), 15);
    private final JSpinner periodPicker = new JSpinner(new SpinnerDateModel());
    private final JLabel messageLabel = new JLabel();

    public RecordContributionPanel() {
        super("Record Contribution");
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);

        // Month picker: shows and edits yyyy-MM only
        periodPicker.setEditor(new JSpinner.DateEditor(periodPicker, "yyyy-MM"));
        periodPicker.setValue(new Date());

        JPanel form = new JPanel(new GridBagLayout());
        Theme.padPage(form);
        GridBagConstraints g = new GridBagConstraints();
        g.insets = new Insets(6, 6, 6, 6);
        g.anchor = GridBagConstraints.WEST;

        addRow(form, g, 0, "Member ID:", memberIdField);
        addRow(form, g, 1, "Amount (KES):", amountField);
        addRow(form, g, 2, "Date paid (yyyy-MM-dd):", dateField);
        addRow(form, g, 3, "Period (YYYY-MM):", periodPicker);

        JButton saveBtn = new JButton("Submit for Approval");
        JButton clearBtn = new JButton("Clear");
        saveBtn.addActionListener(e -> save());
        clearBtn.addActionListener(e -> clear());

        // Room for two wrapped lines so a long message is never cut off
        messageLabel.setVerticalAlignment(SwingConstants.TOP);
        int lineHeight = messageLabel.getFontMetrics(messageLabel.getFont()).getHeight();
        messageLabel.setPreferredSize(new Dimension(MESSAGE_WIDTH, lineHeight * 2));
        showMessage(HINT, Theme.MUTED);

        add(Theme.header("Record Contribution"), BorderLayout.NORTH);
        add(form, BorderLayout.CENTER);
        // Primary action on the right, secondary to its left
        add(Theme.footer(messageLabel, clearBtn, saveBtn), BorderLayout.SOUTH);

        pack();
        setLocationRelativeTo(null);
    }

    public RecordContributionPanel(int fixedmemberId) {
        this();
        memberIdField.setText(String.valueOf(fixedmemberId));
        memberIdField.setEditable(false);
    }

    private void addRow(JPanel p, GridBagConstraints g, int row, String label, JComponent field) {
        g.gridx = 0;
        g.gridy = row;
        p.add(new JLabel(label), g);
        g.gridx = 1;
        p.add(field, g);
    }

    /**
     * Reads the picker as YYYY-MM, e.g. 2026-10.
     */
    private String selectedPeriod() {
        Date d = (Date) periodPicker.getValue();
        return YearMonth.from(d.toInstant().atZone(ZoneId.systemDefault())).toString();
    }

    private void save() {
        try {
            int memberId = Integer.parseInt(memberIdField.getText().trim());
            BigDecimal amount = new BigDecimal(amountField.getText().trim());
            LocalDate date = LocalDate.parse(dateField.getText().trim());
            Contribution c = new Contribution(memberId, amount, date, selectedPeriod());

            if (service.record(c)) {
                clear();
                showMessage("Saved. Status: PENDING Treasurer approval.", Theme.GREEN);
            }
        } catch (NumberFormatException ex) {
            error("Member ID and amount must be valid numbers.");
        } catch (DateTimeParseException ex) {
            error("Date must look like 2026-10-10.");
        } catch (DuplicateContributionException ex) {
            error(ex.getMessage());
        } catch (IllegalArgumentException ex) {
            error(ex.getMessage());
        } catch (DataAccessException ex) {
            error("Database error: " + ex.getMessage());
        }
    }

    private void clear() {
        // Keep the member ID when it is locked (opened from the member dashboard)
        if (memberIdField.isEditable()) {
            memberIdField.setText("");
        }
        amountField.setText("");
        dateField.setText(LocalDate.now().toString());
        periodPicker.setValue(new Date());
    }

    private void showMessage(String msg, Color colour) {
        String text = msg == null ? "" : msg;
        String shown = text.length() > MAX_MESSAGE_CHARS
                ? text.substring(0, MAX_MESSAGE_CHARS - 3) + "..." : text;
        messageLabel.setForeground(colour);
        messageLabel.setText("<html><body style='width:" + (MESSAGE_WIDTH - 10) + "px'>"
                + shown.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                + "</body></html>");
        messageLabel.setToolTipText(text); // full text on hover
    }

    private void error(String msg) {
        showMessage(msg, Theme.RED);
    }
}