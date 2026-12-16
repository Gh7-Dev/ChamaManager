package chamamanager.presentation;

import chamamanager.dao.LoanDAO;
import chamamanager.dao.RepaymentDAO;
import chamamanager.exceptions.DataAccessException;
import chamamanager.logic.ContributionService;
import chamamanager.logic.LoanService;
import chamamanager.model.Contribution;
import chamamanager.model.Member;
import chamamanager.dao.MemberDAO;
import chamamanager.logic.MemberService;
import java.util.List;
import java.awt.*;
import javax.swing.*;
import javax.swing.table.DefaultTableModel;

/**
 * Screen 3: Treasurer dashboard. Hosts contributions, members, loans and
 * repayments as tabs. Styled with {@link Theme}.
 */
public class TreasurerDashboard extends JFrame {

    private final Member treasurer;
    private final ContributionService service = new ContributionService();
    private final LoanService loanService = new LoanService(new LoanDAO(), new RepaymentDAO());

    private final DefaultTableModel contribModel = new DefaultTableModel(
            new String[]{"ID", "Member", "Amount", "Date paid", "Period", "Status"}, 0) {
        @Override
        public boolean isCellEditable(int r, int c) {
            return false;
        }
    };
    private final JTable contribTable = new JTable(contribModel);
    private final JLabel totalLabel = new JLabel(" ");

    private final MemberService memberService = new MemberService(new MemberDAO());
    private final DefaultTableModel regModel = new DefaultTableModel(
            new String[]{"ID", "Full name", "Username", "Phone", "Requested", "Status"}, 0) {
        @Override
        public boolean isCellEditable(int r, int c) {
            return false;
        }
    };
    private final JTable regTable = new JTable(regModel);
    private ManageMembersPanel manageMembersPanel;

    private LoanPanel loanPanel;
    private RecordRepaymentPanel repaymentPanel;

    public TreasurerDashboard(Member treasurer) {
        super("Chama Manager - Treasurer Dashboard");
        this.treasurer = treasurer;
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setSize(1000, 600);
        setLocationRelativeTo(null);
        setLayout(new BorderLayout(0, 8));

        add(Theme.header("Welcome, " + treasurer.getFullName()), BorderLayout.NORTH);

        loanPanel = new LoanPanel(loanService, treasurer.getId(), treasurer);
        repaymentPanel = new RecordRepaymentPanel(loanService, treasurer);

        JTabbedPane tabs = new JTabbedPane();
        tabs.addTab("Pending Contributions", buildPendingPanel());
        tabs.addTab("Pending Registrations", buildRegistrationPanel());
        manageMembersPanel = new ManageMembersPanel();
        tabs.addTab("Manage Members", manageMembersPanel);
        tabs.addTab("Loans", loanPanel);
        tabs.addTab("Repayments", repaymentPanel);
        // Reload loan data whenever the treasurer switches tabs, so an approval
        // made on "Loans" shows up on "Repayments" straight away.
        tabs.addChangeListener(e -> {
            loanPanel.refresh();
            repaymentPanel.refresh();
            refreshRegistrations();
        });

        JPanel center = new JPanel(new BorderLayout());
        Theme.padPage(center);
        center.add(tabs, BorderLayout.CENTER);
        add(center, BorderLayout.CENTER);

                JButton recordBtn = new JButton("Record Contribution");
        JButton reportsBtn = new JButton("Reports");
        JButton passwordBtn = new JButton("Change Password");
        JButton logoutBtn = new JButton("Logout");
        JButton viewMembersBtn = new JButton("Registered Members");   // <-- new

        recordBtn.addActionListener(e -> new RecordContributionPanel().setVisible(true));
        reportsBtn.addActionListener(e -> new ReportsPanel().setVisible(true));
        passwordBtn.addActionListener(e -> LoginFrame.promptChangePassword(this, treasurer));
        logoutBtn.addActionListener(e -> LoginFrame.logout(this));
        viewMembersBtn.addActionListener(e -> showRegisteredMembers()); // <-- new

        add(Theme.footer(totalLabel, logoutBtn, passwordBtn, viewMembersBtn, recordBtn, reportsBtn), BorderLayout.SOUTH);  // <-- changed

        refresh();
        refreshRegistrations();
    }

    private JPanel buildRegistrationPanel() {
        JButton approve = new JButton("Approve");
        JButton reject = new JButton("Reject");
        approve.addActionListener(e -> decideRegistration(true));
        reject.addActionListener(e -> decideRegistration(false));

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        buttons.add(approve);
        buttons.add(reject);

        JPanel p = new JPanel(new BorderLayout());
        p.add(Theme.tablePanel("Registrations awaiting approval", regTable, 5), BorderLayout.CENTER);
        p.add(buttons, BorderLayout.SOUTH);
        return p;
    }

    private void decideRegistration(boolean approve) {
        int row = regTable.getSelectedRow();
        if (row < 0) {
            JOptionPane.showMessageDialog(this, "Select a row first.");
            return;
        }
        int id = (int) regTable.getValueAt(row, 0);
        String name = String.valueOf(regTable.getValueAt(row, 1));
        String question = approve
                ? "Approve " + name + " as a member?"
                : "Reject and delete the registration from " + name + "?";
        if (JOptionPane.showConfirmDialog(this, question, "Confirm",
                JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) {
            return;
        }
        try {
            boolean ok = approve ? memberService.approveMember(id) : memberService.rejectMember(id);
            if (!ok) {
                JOptionPane.showMessageDialog(this, "That registration is no longer pending.");
            }
            refreshRegistrations();
            manageMembersPanel.loadMembers();
        } catch (DataAccessException ex) {
            JOptionPane.showMessageDialog(this, "Database error: " + ex.getMessage());
        }
    }

    private void refreshRegistrations() {
        try {
            regModel.setRowCount(0);
            for (Member m : memberService.getPendingMembers()) {
                regModel.addRow(new Object[]{m.getId(), m.getFullName(), m.getUsername(),
                    m.getPhone(), m.getDateJoined(), m.getStatus()});
            }
        } catch (DataAccessException ex) {
            JOptionPane.showMessageDialog(this, "Database error: " + ex.getMessage());
        }
    }

    private JPanel buildPendingPanel() {
        JButton approve = new JButton("Approve");
        JButton reject = new JButton("Reject");
        approve.addActionListener(e -> decide(true));
        reject.addActionListener(e -> decide(false));

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        buttons.add(approve);
        buttons.add(reject);

        JPanel p = new JPanel(new BorderLayout());
        p.add(Theme.tablePanel("Contributions awaiting confirmation", contribTable, 5), BorderLayout.CENTER);
        p.add(buttons, BorderLayout.SOUTH);
        return p;
    }

    private void decide(boolean approve) {
        int row = contribTable.getSelectedRow();
        if (row < 0) {
            JOptionPane.showMessageDialog(this, "Select a row first.");
            return;
        }
        int id = (int) contribTable.getValueAt(row, 0);
        String verb = approve ? "approve" : "reject";
        if (JOptionPane.showConfirmDialog(this, "Do you want to " + verb + " #" + id + "?",
                "Confirm", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) {
            return;
        }
        try {
            boolean ok = approve ? service.approveContribution(id) : service.rejectContribution(id);
            if (!ok) {
                JOptionPane.showMessageDialog(this, "That record is no longer pending.");
            }
            refresh();
        } catch (DataAccessException ex) {
            JOptionPane.showMessageDialog(this, "Database error: " + ex.getMessage());
        }
    }

    private void refresh() {
        try {
            contribModel.setRowCount(0);
            for (Contribution c : service.getPending()) {
                contribModel.addRow(new Object[]{c.getId(), c.getMemberId(), c.getAmount(),
                    c.getContributionDate(), c.getPeriod(), c.getStatus()});
            }
            totalLabel.setText("Approved contributions total: KES "
                    + String.format("%,.2f", service.getApprovedTotal()));
        } catch (DataAccessException ex) {
            JOptionPane.showMessageDialog(this, "Database error: " + ex.getMessage());
        }
    }
        /** Opens a read-only table of every registered member. */
    private void showRegisteredMembers() {
        DefaultTableModel model = new DefaultTableModel(
                new String[]{"ID", "Full Name", "Username", "Phone", "Role", "Date Joined"}, 0) {
            @Override
            public boolean isCellEditable(int r, int c) {
                return false;
            }
        };
        JTable table = new JTable(model);

        try {
            List<Member> members = new MemberService(new MemberDAO()).getAllMembers();
            for (Member m : members) {
                model.addRow(new Object[]{
                    m.getId(),
                    orDash(m.getFullName()),
                    orDash(m.getUsername()),
                    orDash(m.getPhone()),
                    orDash(m.getRole()),
                    m.getDateJoined() == null ? "-" : m.getDateJoined().toString()
                });
            }

            JDialog dialog = new JDialog(this, "Registered Members", true);
            dialog.setLayout(new BorderLayout(0, 8));
            dialog.add(Theme.header("Registered Members"), BorderLayout.NORTH);

            JPanel center = new JPanel(new BorderLayout());
            Theme.padPage(center);
            center.add(Theme.tablePanel("All registered members", table, -1), BorderLayout.CENTER);
            table.getColumnModel().getColumn(0).setMaxWidth(60); // narrow ID column
            dialog.add(center, BorderLayout.CENTER);

            JLabel count = new JLabel(members.size() + " member(s) registered");
            count.setForeground(Theme.MUTED);
            JButton closeBtn = new JButton("Close");
            closeBtn.addActionListener(e -> dialog.dispose());
            dialog.add(Theme.footer(count, closeBtn), BorderLayout.SOUTH);

            dialog.setSize(760, 420);
            dialog.setLocationRelativeTo(this);
            dialog.setVisible(true);

        } catch (DataAccessException ex) {
            JOptionPane.showMessageDialog(this, "Database error: " + ex.getMessage());
        }
    }

    private static String orDash(String s) {
        return (s == null || s.trim().isEmpty()) ? "-" : s;
    }
}