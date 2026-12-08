package chamamanager.presentation;

import chamamanager.dao.LoanDAO;
import chamamanager.dao.RepaymentDAO;
import chamamanager.logic.ContributionService;
import chamamanager.logic.LoanService;
import chamamanager.logic.LoanService.ArrearsEntry;
import chamamanager.model.Contribution;
import chamamanager.model.Contribution.Status;
import chamamanager.model.Loan;

import java.awt.*;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import javax.swing.*;
import javax.swing.table.DefaultTableModel;

/**
 * Screen 8: reports. Total savings, active loans and arrears, each viewable
 * and exportable (CSV / PDF). Talks to ContributionService and LoanService only.
 */
public class ReportsPanel extends JFrame {

    private static final String[] CONTRIB_COLS = {"ID", "Member", "Amount", "Date paid", "Period", "Status"};
    private static final String[] LOAN_COLS = {"Loan", "Member", "Principal", "Rate", "Total payable",
        "Outstanding", "Issued", "Due", "Status"};
    private static final String[] ARREARS_COLS = {"Loan", "Member", "Due date", "Days overdue",
        "Outstanding", "Status"};
    private static final String[] TAB_NAMES = {"contributions", "loans", "arrears"};

    private final ContributionService contributionService = new ContributionService();
    private final LoanService loanService = new LoanService(new LoanDAO(), new RepaymentDAO());

    private final DefaultTableModel contribModel = readOnlyModel(CONTRIB_COLS);
    private final DefaultTableModel loanModel = readOnlyModel(LOAN_COLS);
    private final DefaultTableModel arrearsModel = readOnlyModel(ARREARS_COLS);

    private final JComboBox<String> filterBox
            = new JComboBox<>(new String[]{"ALL", "PENDING", "CONFIRMED", "REJECTED"});
    private final JTabbedPane tabs = new JTabbedPane();

    private final JLabel savingsValue = new JLabel("-");
    private final JLabel activeValue = new JLabel("-");
    private final JLabel arrearsValue = new JLabel("-");
    private final JLabel messageLabel = new JLabel(" ");

    private List<Contribution> currentContributions = new ArrayList<>();
    private List<Loan> currentLoans = new ArrayList<>();
    private List<ArrearsEntry> currentArrears = new ArrayList<>();

    public ReportsPanel() {
        super("Reports");
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);

        // Summary cards
        JPanel cards = new JPanel(new GridLayout(1, 3, 12, 0));
        Theme.padPage(cards);
        cards.add(Theme.card("Total savings (confirmed)", savingsValue, Theme.GREEN));
        cards.add(Theme.card("Active loans", activeValue, Theme.BLUE));
        cards.add(Theme.card("Loans in arrears", arrearsValue, Theme.RED));

        JPanel north = new JPanel(new BorderLayout(0, 8));
        north.add(Theme.header("Reports"), BorderLayout.NORTH);
        north.add(cards, BorderLayout.CENTER);

        // Tab 1: contributions, with a status filter
        JPanel filterRow = new JPanel(new FlowLayout(FlowLayout.LEFT));
        filterRow.add(new JLabel("Status:"));
        filterRow.add(filterBox);
        JPanel contribTab = new JPanel(new BorderLayout());
        contribTab.add(filterRow, BorderLayout.NORTH);
        contribTab.add(Theme.tablePanel("Contributions", new JTable(contribModel), 5), BorderLayout.CENTER);

        tabs.addTab("Contributions", contribTab);
        tabs.addTab("Loans", Theme.tablePanel("All loans", new JTable(loanModel), 8));
        tabs.addTab("Arrears", Theme.tablePanel("Loans in arrears", new JTable(arrearsModel), 5));

        JPanel centre = new JPanel(new BorderLayout());
        Theme.padPage(centre);
        centre.add(tabs, BorderLayout.CENTER);

        // Footer: message left, primary actions right, Refresh last
        JButton csvBtn = new JButton("Export CSV");
        JButton pdfBtn = new JButton("Export PDF");
        JButton refreshBtn = new JButton("Refresh");
        messageLabel.setForeground(Theme.MUTED);

        add(north, BorderLayout.NORTH);
        add(centre, BorderLayout.CENTER);
        add(Theme.footer(messageLabel, csvBtn, pdfBtn, refreshBtn), BorderLayout.SOUTH);

        filterBox.addActionListener(e -> loadContributions());
        refreshBtn.addActionListener(e -> load());
        csvBtn.addActionListener(e -> export(true));
        pdfBtn.addActionListener(e -> export(false));

        setSize(960, 600);
        setLocationRelativeTo(null);
        load();
    }

    // ------------------------------------------------------------ loading
    private void load() {
        try {
            loanService.refreshLoanStatuses(); // marks long-overdue loans DEFAULTED first
            loadContributions();
            loadLoans();
            loadArrears();
            savingsValue.setText(kes(contributionService.getApprovedTotal()));
            showMessage("Report data refreshed.", Theme.MUTED);
        } catch (RuntimeException ex) {
            showMessage("Database error: " + ex.getMessage(), Theme.RED);
        }
    }

    private void loadContributions() {
        try {
            String f = (String) filterBox.getSelectedItem();
            currentContributions = "ALL".equals(f)
                    ? contributionService.getAll()
                    : contributionService.getByStatus(Status.valueOf(f));
            contribModel.setRowCount(0);
            for (Contribution c : currentContributions) {
                contribModel.addRow(new Object[]{c.getId(), c.getMemberId(), kes(c.getAmount()),
                    text(c.getContributionDate()), text(c.getPeriod()),
                    c.getStatus() == null ? "-" : c.getStatus().name()});
            }
        } catch (RuntimeException ex) {
            showMessage("Database error: " + ex.getMessage(), Theme.RED);
        }
    }

    private void loadLoans() {
        currentLoans = loanService.getAllLoans();
        loanModel.setRowCount(0);
        int active = 0;
        for (Loan l : currentLoans) {
            loanModel.addRow(loanCells(l, true));
            if (LoanService.STATUS_ACTIVE.equals(l.getStatus())) {
                active++;
            }
        }
        activeValue.setText(String.valueOf(active));
    }

    private void loadArrears() {
        currentArrears = loanService.getArrears();
        arrearsModel.setRowCount(0);
        for (ArrearsEntry e : currentArrears) {
            arrearsModel.addRow(arrearsCells(e, true));
        }
        arrearsValue.setText(String.valueOf(currentArrears.size()));
    }

    // ------------------------------------------------------------ row builders
    // display = true gives "KES 1,234.00"; false gives plain numbers for files.
    private String[] loanCells(Loan l, boolean display) {
        BigDecimal principal = BigDecimal.valueOf(l.getPrincipal());
        BigDecimal payable = loanService.getTotalPayable(l);
        BigDecimal outstanding = loanService.getOutstandingBalance(l);
        double ratePct = l.getInterestRate() * 100;
        return new String[]{
            String.valueOf(l.getId()),
            String.valueOf(l.getMemberId()),
            display ? kes(principal) : plain(principal),
            display ? String.format("%.1f%%", ratePct) : plain(BigDecimal.valueOf(ratePct)),
            display ? kes(payable) : plain(payable),
            display ? kes(outstanding) : plain(outstanding),
            text(l.getDateIssued()),
            text(l.getDueDate()),
            text(l.getStatus())
        };
    }

    private String[] arrearsCells(ArrearsEntry e, boolean display) {
        Loan l = e.getLoan();
        return new String[]{
            String.valueOf(l.getId()),
            String.valueOf(l.getMemberId()),
            text(l.getDueDate()),
            String.valueOf(e.getDaysOverdue()),
            display ? kes(e.getOutstanding()) : plain(e.getOutstanding()),
            text(l.getStatus())
        };
    }

    // ------------------------------------------------------------ export
    private void export(boolean csv) {
        int tab = tabs.getSelectedIndex();
        int count = tab == 0 ? currentContributions.size()
                : tab == 1 ? currentLoans.size() : currentArrears.size();
        if (count == 0) {
            showMessage("Nothing to export on this tab.", Theme.AMBER);
            return;
        }
        JFileChooser fc = new JFileChooser();
        fc.setSelectedFile(new File(TAB_NAMES[tab] + (csv ? ".csv" : ".pdf")));
        if (fc.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        File file = fc.getSelectedFile();
        try {
            if (tab == 0) {
                if (csv) {
                    contributionService.exportCSV(currentContributions, file);
                } else {
                    contributionService.exportPDF(currentContributions, file);
                }
            } else if (tab == 1) {
                List<String[]> rows = new ArrayList<>();
                for (Loan l : currentLoans) {
                    rows.add(loanCells(l, false));
                }
                if (csv) {
                    writeCSV(file, LOAN_COLS, rows);
                } else {
                    writePDF(file, "CHAMA MANAGER - LOANS REPORT", LOAN_COLS, rows,
                            "Loans: " + rows.size());
                }
            } else {
                List<String[]> rows = new ArrayList<>();
                BigDecimal total = BigDecimal.ZERO;
                for (ArrearsEntry e : currentArrears) {
                    rows.add(arrearsCells(e, false));
                    total = total.add(e.getOutstanding());
                }
                if (csv) {
                    writeCSV(file, ARREARS_COLS, rows);
                } else {
                    writePDF(file, "CHAMA MANAGER - ARREARS REPORT", ARREARS_COLS, rows,
                            "Loans in arrears: " + rows.size() + "   Outstanding: " + plain(total));
                }
            }
            showMessage("Exported to " + file.getName(), Theme.GREEN);
        } catch (Exception ex) {
            showMessage("Export failed: " + ex.getMessage(), Theme.RED);
        }
    }

    // ------------------------------------------------------------ small helpers
    private static DefaultTableModel readOnlyModel(String[] columns) {
        return new DefaultTableModel(columns, 0) {
            @Override
            public boolean isCellEditable(int r, int c) {
                return false;
            }
        };
    }

    private static String kes(Number v) {
        return v == null ? "-" : String.format("KES %,.2f", v);
    }

    private static String plain(BigDecimal v) {
        return v.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    private static String text(Object o) {
        return o == null || o.toString().trim().isEmpty() ? "-" : o.toString();
    }

    private void showMessage(String msg, Color colour) {
        messageLabel.setForeground(colour);
        messageLabel.setText(msg);
    }

    // ------------------------------------------------------------ file writing (CSV / PDF for loans and arrears)

    /** Writes a header row and data rows as UTF-8 CSV. */
    private static void writeCSV(File file, String[] header, List<String[]> rows) throws IOException {
        try (PrintWriter out = new PrintWriter(file, "UTF-8")) {
            out.println(csvLine(header));
            for (String[] row : rows) {
                out.println(csvLine(row));
            }
        }
    }

    /** Writes a simple multi-page A4 PDF: title, aligned table, summary line. */
    private static void writePDF(File file, String title, String[] header,
            List<String[]> rows, String summary) throws IOException {
        int[] widths = new int[header.length];
        for (int i = 0; i < header.length; i++) {
            widths[i] = header[i].length();
        }
        for (String[] row : rows) {
            for (int i = 0; i < row.length && i < widths.length; i++) {
                widths[i] = Math.max(widths[i], safe(row[i]).length());
            }
        }
        int total = widths.length - 1;
        for (int w : widths) {
            total += w;
        }
        String rule = new String(new char[total]).replace('\0', '-');

        List<String> lines = new ArrayList<>();
        lines.add(title);
        lines.add("");
        lines.add(padRow(header, widths));
        lines.add(rule);
        for (String[] row : rows) {
            lines.add(padRow(row, widths));
        }
        lines.add(rule);
        lines.add(summary);
        writeSimplePdf(lines, file);
    }

    // ----- helpers -----

    private static String csvLine(String[] cells) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < cells.length; i++) {
            if (i > 0) {
                b.append(',');
            }
            String c = safe(cells[i]);
            if (c.contains(",") || c.contains("\"") || c.contains("\n")) {
                c = "\"" + c.replace("\"", "\"\"") + "\"";
            }
            b.append(c);
        }
        return b.toString();
    }

    private static String padRow(String[] cells, int[] widths) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < widths.length; i++) {
            if (i > 0) {
                b.append(' ');
            }
            String c = i < cells.length ? safe(cells[i]) : "";
            b.append(c);
            for (int k = c.length(); k < widths[i]; k++) {
                b.append(' ');
            }
        }
        return b.toString();
    }

    private static String safe(String s) {
        return s == null ? "" : s;
    }

    /** Minimal PDF writer: Courier 9pt, A4, 60 lines per page. */
    private static void writeSimplePdf(List<String> lines, File file) throws IOException {
        final int perPage = 60;
        int pages = Math.max(1, (lines.size() + perPage - 1) / perPage);

        // Objects: 1 catalog, 2 page tree, 3 font, then for each page i: page = 4+2i, content = 5+2i
        List<String> objs = new ArrayList<>();
        objs.add("<< /Type /Catalog /Pages 2 0 R >>");
        StringBuilder kids = new StringBuilder();
        for (int i = 0; i < pages; i++) {
            kids.append(4 + 2 * i).append(" 0 R ");
        }
        objs.add("<< /Type /Pages /Kids [" + kids + "] /Count " + pages + " >>");
        objs.add("<< /Type /Font /Subtype /Type1 /BaseFont /Courier >>");

        for (int i = 0; i < pages; i++) {
            StringBuilder content = new StringBuilder("BT\n/F1 9 Tf\n12 TL\n40 800 Td\n");
            int from = i * perPage;
            int to = Math.min(lines.size(), from + perPage);
            for (int k = from; k < to; k++) {
                content.append('(').append(pdfEscape(lines.get(k))).append(") Tj\nT*\n");
            }
            content.append("ET");
            objs.add("<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] "
                    + "/Resources << /Font << /F1 3 0 R >> >> /Contents " + (5 + 2 * i) + " 0 R >>");
            objs.add("<< /Length " + content.length() + " >>\nstream\n" + content + "\nendstream");
        }

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write("%PDF-1.4\n".getBytes(StandardCharsets.ISO_8859_1));
        int[] offsets = new int[objs.size()];
        for (int i = 0; i < objs.size(); i++) {
            offsets[i] = out.size();
            out.write(((i + 1) + " 0 obj\n" + objs.get(i) + "\nendobj\n")
                    .getBytes(StandardCharsets.ISO_8859_1));
        }
        int xref = out.size();
        StringBuilder x = new StringBuilder("xref\n0 " + (objs.size() + 1) + "\n");
        x.append("0000000000 65535 f \n");
        for (int off : offsets) {
            x.append(String.format("%010d 00000 n \n", off));
        }
        x.append("trailer\n<< /Size ").append(objs.size() + 1).append(" /Root 1 0 R >>\n")
                .append("startxref\n").append(xref).append("\n%%EOF\n");
        out.write(x.toString().getBytes(StandardCharsets.ISO_8859_1));

        try (FileOutputStream fos = new FileOutputStream(file)) {
            out.writeTo(fos);
        }
    }

    /** Escapes text for a PDF string and replaces characters the built-in font cannot show. */
    private static String pdfEscape(String s) {
        StringBuilder b = new StringBuilder();
        for (char ch : s.toCharArray()) {
            if (ch == '\\' || ch == '(' || ch == ')') {
                b.append('\\').append(ch);
            } else if (ch < 32 || ch > 126) {
                b.append('?');
            } else {
                b.append(ch);
            }
        }
        return b.toString();
    }
}