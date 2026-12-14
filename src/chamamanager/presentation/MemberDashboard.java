package chamamanager.presentation;

import chamamanager.dao.LoanDAO;
import chamamanager.dao.RepaymentDAO;
import chamamanager.logic.ContributionService;
import chamamanager.logic.LoanService;
import chamamanager.model.Contribution;
import chamamanager.model.Loan;
import chamamanager.model.Member;
import java.awt.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.math.BigDecimal;
import java.util.List;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.border.TitledBorder;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;

public class MemberDashboard extends JFrame {

    private final Member member;
    private final ContributionService contributionService = new ContributionService();
    private final LoanService loanService = new LoanService(new LoanDAO(), new RepaymentDAO());

    private final JLabel lblSavings = new JLabel("KES ...");
    private final JLabel lblPending = new JLabel("...");
    private final JLabel lblMessage = new JLabel(" ");

    private final DefaultTableModel contribModel = new DefaultTableModel(
            new String[]{"Date recorded", "Period", "Amount", "Status"}, 0) {
        @Override
        public boolean isCellEditable(int r, int c) {
            return false;
        }
    };
    private final DefaultTableModel loanModel = new DefaultTableModel(
            new String[]{"Principal", "Interest", "Date issued", "Due date", "Status", "Outstanding"}, 0) {
        @Override
        public boolean isCellEditable(int r, int c) {
            return false;
        }
    };

    public MemberDashboard(Member member) {
        this.member = member;

        setTitle("Chama Manager - Member Dashboard");
        setSize(820, 620);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLocationRelativeTo(null);
        setLayout(new BorderLayout(0, 8));

        add(buildHeader(), BorderLayout.NORTH);

        JPanel center = new JPanel(new GridLayout(2, 1, 0, 10));
        center.setBorder(new EmptyBorder(0, 16, 0, 16));
        center.add(buildTablePanel("My Contributions", contribModel, 3));
        center.add(buildTablePanel("My Loans", loanModel, 4));
        add(center, BorderLayout.CENTER);

        JButton refreshBtn = new JButton("Refresh");
        refreshBtn.addActionListener(e -> refresh());
        JButton contribBtn = new JButton("Submit Contribution");
        contribBtn.addActionListener(e -> new RecordContributionPanel(member.getId()).setVisible(true));
        JButton loanBtn = new JButton("Loans / Apply");
        loanBtn.addActionListener(e -> openLoans());
        JButton passwordBtn = new JButton("Change Password");
        passwordBtn.addActionListener(e -> LoginFrame.promptChangePassword(this, member));
        JButton logoutBtn = new JButton("Logout");
        logoutBtn.addActionListener(e -> LoginFrame.logout(this));
        add(Theme.footer(lblMessage, logoutBtn,passwordBtn,contribBtn, loanBtn, refreshBtn), BorderLayout.SOUTH);

        refresh();
    }

    private void openLoans() {
        JFrame f = new JFrame("My Loans");
        f.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        f.add(new LoanPanel(loanService, member.getId(), member.getRole()));
        f.setSize(860, 440);
        f.setLocationRelativeTo(this);
        f.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosed(WindowEvent e) {
                refresh();
            }
        });
        f.setVisible(true);
    }

    private JPanel buildHeader() {
        JPanel header = new JPanel(new BorderLayout());
        header.setBorder(new EmptyBorder(14, 16, 6, 16));

        JLabel welcome = new JLabel("Welcome, " + member.getFullName());
        welcome.setFont(new Font("SansSerif", Font.BOLD, 22));
        header.add(welcome, BorderLayout.NORTH);

        JPanel cards = new JPanel(new GridLayout(1, 2, 12, 0));
        cards.setBorder(new EmptyBorder(10, 0, 0, 0));
        cards.add(buildCard("Confirmed savings", lblSavings, new Color(0x1B7F3B)));
        cards.add(buildCard("Contributions awaiting confirmation", lblPending, new Color(0xB26A00)));
        header.add(cards, BorderLayout.CENTER);
        return header;
    }

    private JPanel buildCard(String title, JLabel value, Color color) {
        JPanel card = new JPanel(new BorderLayout());
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(0xCCCCCC)),
                new EmptyBorder(8, 12, 8, 12)));
        JLabel t = new JLabel(title);
        t.setForeground(Color.DARK_GRAY);
        value.setFont(new Font("SansSerif", Font.BOLD, 20));
        value.setForeground(color);
        card.add(t, BorderLayout.NORTH);
        card.add(value, BorderLayout.CENTER);
        return card;
    }

    private JPanel buildTablePanel(String title, DefaultTableModel model, int statusCol) {
        JTable table = new JTable(model);
        table.setRowHeight(24);
        table.setFillsViewportHeight(true);
        table.getTableHeader().setReorderingAllowed(false);
        table.getColumnModel().getColumn(statusCol).setCellRenderer(new StatusRenderer());

        JPanel p = new JPanel(new BorderLayout());
        p.setBorder(new TitledBorder(title));
        p.add(new JScrollPane(table), BorderLayout.CENTER);
        return p;
    }

    private void refresh() {
        lblMessage.setText(" ");
        contribModel.setRowCount(0);
        loanModel.setRowCount(0);
        int id = member.getId();

        try {
            List<Contribution> list = contributionService.getByMember(id);
            int pending = 0;
            for (Contribution c : list) {
                String status = fmt(c.getStatus());
                if (status.equals("PENDING")) {
                    pending++;
                }
                contribModel.addRow(new Object[]{
                    fmt(c.getContributionDate()), fmt(c.getPeriod()), money(c.getAmount()), status});
            }
            BigDecimal confirmed = contributionService.getConfirmedTotalByMember(id);
            lblSavings.setText("KES " + String.format("%,.2f", confirmed));
            lblPending.setText(String.valueOf(pending));
        } catch (Exception ex) {
            ex.printStackTrace();
            lblMessage.setText("Could not load contributions: " + ex);
        }

        try {
            List<Loan> loans = loanService.getLoansByMember(id);
            for (Loan l : loans) {
                String status = fmt(l.getStatus());
                String outstanding = "-";
                if (status.equals("ACTIVE") || status.equals("DEFAULTED")) {
                    outstanding = money(loanService.getOutstandingBalance(l));
                }
                loanModel.addRow(new Object[]{
                    money(l.getPrincipal()), percent(l.getInterestRate()),
                    fmt(l.getDateIssued()), fmt(l.getDueDate()), status, outstanding});
            }
        } catch (Exception ex) {
            ex.printStackTrace();
            lblMessage.setText("Could not load loans: " + ex);
        }
    }

    private static String fmt(Object o) {
        return o == null ? "-" : o.toString();
    }

    private static String money(Object o) {
        if (o instanceof Number) {
            return String.format("KES %,.2f", ((Number) o).doubleValue());
        }
        return fmt(o);
    }

    private static String percent(Object o) {
        if (o instanceof Number) {
            return String.format("%.1f%%", ((Number) o).doubleValue() * 100);
        }
        return fmt(o);
    }

    /**
     * Colours the status column.
     */
    private static class StatusRenderer extends DefaultTableCellRenderer {

        @Override
        public Component getTableCellRendererComponent(JTable t, Object v, boolean sel,
                boolean focus, int r, int c) {
            Component comp = super.getTableCellRendererComponent(t, v, sel, focus, r, c);
            String s = v == null ? "" : v.toString();
            if (!sel) {
                switch (s) {
                    case "CONFIRMED":
                    case "PAID":
                        comp.setForeground(new Color(0x1B7F3B));
                        break;
                    case "PENDING":
                        comp.setForeground(new Color(0xB26A00));
                        break;
                    case "REJECTED":
                    case "DEFAULTED":
                        comp.setForeground(new Color(0xB00020));
                        break;
                    case "ACTIVE":
                        comp.setForeground(new Color(0x1565C0));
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