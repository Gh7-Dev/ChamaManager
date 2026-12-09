package chamamanager.presentation;

import chamamanager.dao.LoanDAO;
import chamamanager.dao.MemberDAO;
import chamamanager.dao.RepaymentDAO;
import chamamanager.logic.ContributionService;
import chamamanager.logic.LoanService;
import chamamanager.logic.LoanService.ArrearsEntry;
import chamamanager.logic.MemberService;
import chamamanager.model.Contribution;
import chamamanager.model.Contribution.Status;
import chamamanager.model.Loan;
import chamamanager.model.Member;

import java.awt.*;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.PrintWriter;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import javax.swing.*;
import javax.swing.table.DefaultTableModel;

/**
 * Screen 8: reports. Total savings, active loans and arrears, each viewable
 * and exportable (CSV / PDF). Talks to ContributionService, LoanService and
 * MemberService only.
 *
 * Every table starts with Member ID, Member Name, then the record's own ID.
 * The status column is always last; its index is taken from the column array
 * so the colours and the columns cannot drift apart. CSV and PDF exports use
 * exactly the same columns, in the same order, as the table on screen.
 */
public class ReportsPanel extends JFrame {

    private static final String[] CONTRIB_COLS = {"Member ID", "Member Name", "Contribution ID",
        "Amount", "Date paid", "Period", "Status"};
    private static final String[] LOAN_COLS = {"Member ID", "Member Name", "Loan ID", "Principal",
        "Rate", "Total payable", "Outstanding", "Issued", "Due", "Status"};
    private static final String[] ARREARS_COLS = {"Member ID", "Member Name", "Loan ID", "Due date",
        "Days overdue", "Outstanding", "Status"};
    private static final String[] TAB_NAMES = {"contributions", "loans", "arrears"};

    /** Columns shown right-aligned in the PDF (numbers). */
    private static final Set<String> RIGHT_ALIGNED = new HashSet<>(Arrays.asList(
            "Amount", "Principal", "Rate", "Total payable", "Outstanding", "Days overdue"));

    private final ContributionService contributionService = new ContributionService();
    private final LoanService loanService = new LoanService(new LoanDAO(), new RepaymentDAO());
    private final MemberService memberService = new MemberService(new MemberDAO());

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

    /** member id -> full name, loaded once per refresh. */
    private final Map<Integer, String> memberNames = new HashMap<>();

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
        contribTab.add(Theme.tablePanel("Contributions", new JTable(contribModel),
                CONTRIB_COLS.length - 1), BorderLayout.CENTER);

        tabs.addTab("Contributions", contribTab);
        tabs.addTab("Loans", Theme.tablePanel("All loans", new JTable(loanModel),
                LOAN_COLS.length - 1));
        tabs.addTab("Arrears", Theme.tablePanel("Loans in arrears", new JTable(arrearsModel),
                ARREARS_COLS.length - 1));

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

        setSize(1040, 600);
        setLocationRelativeTo(null);
        load();
    }

    // ------------------------------------------------------------ loading
    private void load() {
        try {
            loanService.refreshLoanStatuses(); // marks long-overdue loans DEFAULTED first
            loadMemberNames();
            loadContributions();
            loadLoans();
            loadArrears();
            savingsValue.setText(kes(contributionService.getApprovedTotal()));
            showMessage("Report data refreshed.", Theme.MUTED);
        } catch (RuntimeException ex) {
            showMessage("Database error: " + ex.getMessage(), Theme.RED);
        }
    }

    /** Loads every member once; rows then look their name up in the map. */
    private void loadMemberNames() {
        memberNames.clear();
        try {
            List<Member> members = memberService.getAllMembers();
            if (members != null) {
                for (Member m : members) {
                    memberNames.put(m.getId(), m.getFullName());
                }
            }
        } catch (RuntimeException ex) {
            // names stay empty; rows show "-" instead of breaking the report
        }
    }

    private String nameOf(int memberId) {
        String name = memberNames.get(memberId);
        return name == null || name.trim().isEmpty() ? "-" : name.trim();
    }

    private void loadContributions() {
        try {
            String f = (String) filterBox.getSelectedItem();
            currentContributions = "ALL".equals(f)
                    ? contributionService.getAll()
                    : contributionService.getByStatus(Status.valueOf(f));
            contribModel.setRowCount(0);
            for (Contribution c : currentContributions) {
                contribModel.addRow(contributionCells(c, true));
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
    // The cell order here MUST match the *_COLS arrays above.
    // display = true gives "KES 1,234.00"; false gives plain numbers for files.
    private String[] contributionCells(Contribution c, boolean display) {
        return new String[]{
            String.valueOf(c.getMemberId()),
            nameOf(c.getMemberId()),
            String.valueOf(c.getId()),
            money(c.getAmount(), display),
            text(c.getContributionDate()),
            text(c.getPeriod()),
            c.getStatus() == null ? "-" : c.getStatus().name()
        };
    }

    private String[] loanCells(Loan l, boolean display) {
        BigDecimal principal = BigDecimal.valueOf(l.getPrincipal());
        BigDecimal payable = loanService.getTotalPayable(l);
        BigDecimal outstanding = loanService.getOutstandingBalance(l);
        double ratePct = l.getInterestRate() * 100;
        return new String[]{
            String.valueOf(l.getMemberId()),
            nameOf(l.getMemberId()),
            String.valueOf(l.getId()),
            money(principal, display),
            display ? String.format("%.1f%%", ratePct) : plain(BigDecimal.valueOf(ratePct)),
            money(payable, display),
            money(outstanding, display),
            text(l.getDateIssued()),
            text(l.getDueDate()),
            text(l.getStatus())
        };
    }

    private String[] arrearsCells(ArrearsEntry e, boolean display) {
        Loan l = e.getLoan();
        return new String[]{
            String.valueOf(l.getMemberId()),
            nameOf(l.getMemberId()),
            String.valueOf(l.getId()),
            text(l.getDueDate()),
            String.valueOf(e.getDaysOverdue()),
            money(e.getOutstanding(), display),
            text(l.getStatus())
        };
    }

    // ------------------------------------------------------------ export
    private void export(boolean csv) {
        int tab = tabs.getSelectedIndex();
        String[] header;
        String title;
        String summary;
        List<String[]> rows = new ArrayList<>();

        if (tab == 0) {
            header = CONTRIB_COLS;
            title = "CHAMA MANAGER - CONTRIBUTIONS REPORT";
            BigDecimal confirmed = BigDecimal.ZERO;
            for (Contribution c : currentContributions) {
                rows.add(contributionCells(c, false));
                if (c.getStatus() == Status.CONFIRMED && c.getAmount() != null) {
                    confirmed = confirmed.add(c.getAmount());
                }
            }
            summary = "Records: " + rows.size() + "    Confirmed total: KES " + plain(confirmed);
        } else if (tab == 1) {
            header = LOAN_COLS;
            title = "CHAMA MANAGER - LOANS REPORT";
            for (Loan l : currentLoans) {
                rows.add(loanCells(l, false));
            }
            summary = "Loans: " + rows.size();
        } else {
            header = ARREARS_COLS;
            title = "CHAMA MANAGER - ARREARS REPORT";
            BigDecimal total = BigDecimal.ZERO;
            for (ArrearsEntry e : currentArrears) {
                rows.add(arrearsCells(e, false));
                total = total.add(e.getOutstanding());
            }
            summary = "Loans in arrears: " + rows.size() + "    Outstanding: KES " + plain(total);
        }

        // An empty report is still exported (header only)
        JFileChooser fc = new JFileChooser();
        fc.setSelectedFile(new File(TAB_NAMES[tab] + (csv ? ".csv" : ".pdf")));
        if (fc.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        File file = fc.getSelectedFile();
        try {
            if (csv) {
                writeCSV(file, header, rows);
            } else {
                writePDF(file, title, header, rows, summary);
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

    /** Money for the screen ("KES 1,234.00") or for a file (1234.00). */
    private static String money(BigDecimal v, boolean display) {
        if (v == null) {
            return display ? "-" : "";
        }
        return display ? kes(v) : plain(v);
    }

    private static String text(Object o) {
        return o == null || o.toString().trim().isEmpty() ? "-" : o.toString();
    }

    private void showMessage(String msg, Color colour) {
        messageLabel.setForeground(colour);
        messageLabel.setText(msg);
    }

    // ------------------------------------------------------------ CSV
    private static void writeCSV(File file, String[] header, List<String[]> rows) throws IOException {
        try (PrintWriter out = new PrintWriter(file, "UTF-8")) {
            out.println(csvLine(header));
            for (String[] row : rows) {
                out.println(csvLine(row));
            }
        }
    }

    private static String csvLine(String[] cells) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < cells.length; i++) {
            if (i > 0) {
                b.append(',');
            }
            String c = cells[i] == null ? "" : cells[i];
            if (c.contains(",") || c.contains("\"") || c.contains("\n")) {
                c = "\"" + c.replace("\"", "\"\"") + "\"";
            }
            b.append(c);
        }
        return b.toString();
    }

    // ------------------------------------------------------------ PDF
    // Landscape A4, Helvetica (bold for the title and column headings). Each
    // column is as wide as its widest text and sits at its own x position.
    // If a table is too wide for the page the font shrinks to fit.
    private static final double PDF_W = 842;
    private static final double PDF_H = 595;
    private static final double PDF_MARGIN = 36;
    private static final double PDF_FONT = 9;
    private static final double PDF_COL_GAP = 14;

    // Helvetica character widths (per 1000 units) for ASCII 32..126.
    private static final int[] HELV_W = {
        278, 278, 355, 556, 556, 889, 667, 222, 333, 333, 389, 584,
        278, 333, 278, 278, 556, 556, 556, 556, 556, 556, 556, 556,
        556, 556, 278, 278, 584, 584, 584, 556, 1015, 667, 667, 722,
        722, 667, 611, 778, 722, 278, 500, 667, 556, 833, 722, 778,
        667, 778, 722, 667, 611, 722, 667, 944, 667, 667, 611, 278,
        278, 278, 469, 556, 222, 556, 556, 500, 556, 556, 278, 556,
        556, 222, 222, 500, 222, 833, 556, 556, 556, 556, 333, 500,
        278, 556, 500, 722, 500, 500, 500, 334, 260, 334, 584
    };

    private static final int[] HELV_BOLD_W = {
        278, 333, 474, 556, 556, 889, 722, 278, 333, 333, 389, 584,
        278, 333, 278, 278, 556, 556, 556, 556, 556, 556, 556, 556,
        556, 556, 333, 333, 584, 584, 584, 611, 975, 722, 722, 722,
        722, 667, 611, 778, 722, 278, 556, 722, 611, 833, 722, 778,
        667, 778, 722, 667, 611, 722, 667, 944, 667, 667, 611, 333,
        278, 333, 584, 556, 278, 556, 611, 556, 611, 556, 333, 611,
        611, 278, 278, 556, 278, 889, 611, 611, 611, 611, 389, 556,
        333, 611, 556, 778, 556, 556, 500, 389, 280, 389, 584
    };
    private static void writePDF(File file, String title, String[] header, List<String[]> rows,
            String summary) throws IOException {
        int n = header.length;
        double[] textW = new double[n]; // widest text per column, for a 1pt font
        for (int i = 0; i < n; i++) {
            textW[i] = pdfWidth(header[i], true);
        }
        for (String[] row : rows) {
            for (int i = 0; i < n && i < row.length; i++) {
                textW[i] = Math.max(textW[i], pdfWidth(row[i], false));
            }
        }
        double sumText = 0;
        for (double w : textW) {
            sumText += w;
        }
        double avail = PDF_W - 2 * PDF_MARGIN - PDF_COL_GAP * (n - 1);
        double size = Math.max(5, Math.min(PDF_FONT, avail / sumText));

        double[] colX = new double[n];
        double[] colW = new double[n];
        boolean[] right = new boolean[n];
        double cx = PDF_MARGIN;
        for (int i = 0; i < n; i++) {
            colW[i] = textW[i] * size;
            colX[i] = cx;
            right[i] = RIGHT_ALIGNED.contains(header[i]);
            cx += colW[i] + PDF_COL_GAP;
        }
        double tableRight = cx - PDF_COL_GAP;
        double rowH = size * 1.7;

        List<String> contents = new ArrayList<>();
        int next = 0;
        boolean first = true;
        do {
            StringBuilder c = new StringBuilder();
            double y = PDF_H - PDF_MARGIN;
            if (first) {
                pdfText(c, true, 14, PDF_MARGIN, y, title);
                y -= 18;
                pdfText(c, false, PDF_FONT, PDF_MARGIN, y, "Generated " + LocalDate.now());
                y -= 28;
                first = false;
            }
            for (int i = 0; i < n; i++) {
                pdfCell(c, true, size, colX[i], colW[i], right[i], y, header[i]);
            }
            pdfRule(c, y - 4, tableRight);
            y -= rowH;
            // keep three rows of room at the bottom for the summary line
            while (next < rows.size() && y >= PDF_MARGIN + 3 * rowH) {
                String[] row = rows.get(next++);
                for (int i = 0; i < n && i < row.length; i++) {
                    pdfCell(c, false, size, colX[i], colW[i], right[i], y, row[i]);
                }
                y -= rowH;
            }
            if (next >= rows.size()) {
                double lastBaseline = y + rowH;
                pdfRule(c, lastBaseline - 5, tableRight);
                pdfText(c, true, size, PDF_MARGIN, lastBaseline - 5 - rowH * 0.9, summary);
            }
            contents.add(c.toString());
        } while (next < rows.size());

        // Objects: 1 catalog, 2 page tree, 3 Helvetica, 4 Helvetica-Bold,
        // then for each page i: page = 5+2i, content = 6+2i
        int pages = contents.size();
        List<String> objs = new ArrayList<>();
        objs.add("<< /Type /Catalog /Pages 2 0 R >>");
        StringBuilder kids = new StringBuilder();
        for (int i = 0; i < pages; i++) {
            kids.append(5 + 2 * i).append(" 0 R ");
        }
        objs.add("<< /Type /Pages /Kids [" + kids + "] /Count " + pages + " >>");
        objs.add("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>");
        objs.add("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica-Bold /Encoding /WinAnsiEncoding >>");
        for (int i = 0; i < pages; i++) {
            String content = contents.get(i);
            objs.add("<< /Type /Page /Parent 2 0 R /MediaBox [0 0 " + (int) PDF_W + " " + (int) PDF_H + "] "
                    + "/Resources << /Font << /F1 3 0 R /F2 4 0 R >> >> /Contents " + (6 + 2 * i) + " 0 R >>");
            objs.add("<< /Length " + content.length() + " >>\nstream\n" + content + "endstream");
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

    /** Width of a string in a 1pt font (multiply by the font size). */
    private static double pdfWidth(String s, boolean bold) {
        int[] w = bold ? HELV_BOLD_W : HELV_W;
        double total = 0;
        for (char ch : (s == null ? "" : s).toCharArray()) {
            int code = (ch < 32 || ch > 126) ? '?' : ch; // same replacement pdfEscape makes
            total += w[code - 32];
        }
        return total / 1000.0;
    }

    private static void pdfText(StringBuilder c, boolean bold, double size, double x, double y, String s) {
        if (s == null || s.isEmpty()) {
            return;
        }
        c.append("BT /").append(bold ? "F2" : "F1").append(' ').append(num(size)).append(" Tf ")
                .append(num(x)).append(' ').append(num(y)).append(" Td (")
                .append(pdfEscape(s)).append(") Tj ET\n");
    }

    /** Draws one cell, left- or right-aligned inside its column. */
    private static void pdfCell(StringBuilder c, boolean bold, double size, double colX, double colW,
            boolean right, double y, String s) {
        double x = right ? colX + colW - pdfWidth(s, bold) * size : colX;
        pdfText(c, bold, size, x, y, s);
    }

    private static void pdfRule(StringBuilder c, double y, double rightEdge) {
        c.append("0.5 w ").append(num(PDF_MARGIN)).append(' ').append(num(y)).append(" m ")
                .append(num(rightEdge)).append(' ').append(num(y)).append(" l S\n");
    }

    private static String num(double v) {
        return String.format(Locale.ROOT, "%.2f", v);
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