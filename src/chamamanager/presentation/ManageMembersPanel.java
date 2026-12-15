package chamamanager.presentation;

import chamamanager.dao.MemberDAO;
import chamamanager.exceptions.DataAccessException;
import chamamanager.logic.MemberService;
import chamamanager.model.Member;
import chamamanager.util.PasswordHasher;
import java.awt.*;
import java.sql.SQLException;
import java.sql.SQLIntegrityConstraintViolationException;
import java.time.LocalDate;
import java.util.List;
import javax.swing.*;
import javax.swing.border.TitledBorder;
import javax.swing.table.DefaultTableModel;

public class ManageMembersPanel extends JPanel {

    private static final String[] COLUMNS = {"ID", "Full Name", "Username", "Phone", "Role", "Joined"};

    private final JTextField txtName = new JTextField(18);
    private final JTextField txtUsername = new JTextField(18);
    private final JTextField txtPhone = new JTextField(18);
    private final JPasswordField txtPassword = new JPasswordField(18);
    private final JTextField txtSearch = new JTextField(20);

    private final JButton btnSave = new JButton("Save");
    private final JButton btnUpdate = new JButton("Update");
    private final JButton btnDelete = new JButton("Delete");
    private final JButton btnClear = new JButton("Clear");
    private final JButton btnSearch = new JButton("Search");
    private final JButton btnRefresh = new JButton("Refresh");

    private final DefaultTableModel tableModel = new DefaultTableModel(COLUMNS, 0) {
        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }
    };
    private final JTable memberTable = new JTable(tableModel);
    private final JLabel lblMessage = new JLabel(" ");

    private final MemberService memberService;

    public ManageMembersPanel() {

        memberService = new MemberService(new MemberDAO());

        setLayout(new BorderLayout(0, 8));
        add(Theme.header("Manage Members"), BorderLayout.NORTH);

        JPanel center = new JPanel(new BorderLayout(0, 8));
        Theme.padPage(center);
        center.add(buildForm(), BorderLayout.NORTH);
        center.add(buildTablePanel(), BorderLayout.CENTER);
        add(center, BorderLayout.CENTER);

        // Primary actions on the right, Refresh last
        add(Theme.footer(lblMessage, btnClear, btnDelete, btnUpdate, btnSave, btnRefresh),
                BorderLayout.SOUTH);

        memberTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        memberTable.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                fillFormFromSelection();
            }
        });

        btnSave.addActionListener(e -> saveMember());
        btnUpdate.addActionListener(e -> updateMember());
        btnDelete.addActionListener(e -> deleteMember());
        btnClear.addActionListener(e -> clearForm());
        btnSearch.addActionListener(e -> loadMembers());
        txtSearch.addActionListener(e -> loadMembers());
        btnRefresh.addActionListener(e -> loadMembers());

        loadMembers();
    }

    // ---------- layout ----------

    private JPanel buildForm() {
        JPanel form = new JPanel(new GridBagLayout());
        form.setBorder(new TitledBorder("Member details"));
        addField(form, "Full name:", txtName, 0, 0);
        addField(form, "Username:", txtUsername, 2, 0);
        addField(form, "Phone:", txtPhone, 0, 1);
        addField(form, "Password:", txtPassword, 2, 1);
        txtPassword.setToolTipText("When updating, leave blank to keep the current password");
        return form;
    }

    private void addField(JPanel form, String caption, JComponent field, int col, int row) {
        GridBagConstraints c = new GridBagConstraints();
        c.gridy = row;
        c.insets = new Insets(4, 8, 4, 8);

        c.gridx = col;
        c.anchor = GridBagConstraints.WEST;
        form.add(new JLabel(caption), c);

        c.gridx = col + 1;
        c.weightx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        form.add(field, c);
    }

    private JPanel buildTablePanel() {
        JPanel searchBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));
        searchBar.add(new JLabel("Search by name or ID:"));
        searchBar.add(txtSearch);
        searchBar.add(btnSearch);

        JPanel panel = Theme.tablePanel("Members", memberTable, -1);
        panel.add(searchBar, BorderLayout.NORTH);
        return panel;
    }

    // ---------- actions ----------

    private void saveMember() {

        String name = txtName.getText().trim();
        String username = txtUsername.getText().trim();
        String phone = txtPhone.getText().trim();
        String password = new String(txtPassword.getPassword());

        if (name.isEmpty() || username.isEmpty() || phone.isEmpty() || password.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Please fill in all fields.");
            return;
        }

        try {
            if (memberService.usernameExists(username)) {
                JOptionPane.showMessageDialog(
                        this,
                        "That username is already taken. Choose another.",
                        "Duplicate Username",
                        JOptionPane.WARNING_MESSAGE
                );
                return;
            }

            Member member = new Member();
            member.setFullName(name);
            member.setUsername(username);
            member.setPhone(phone);
            member.setPasswordHash(PasswordHasher.hash(password));
            member.setDateJoined(LocalDate.now());

            memberService.registerMember(member);

            clearForm();
            loadMembers();
            setMessage("Member saved successfully.", Theme.GREEN);

        } catch (DataAccessException ex) {
            showDatabaseError(ex);
        }
    }

    private void updateMember() {

        int row = memberTable.getSelectedRow();
        if (row < 0) {
            JOptionPane.showMessageDialog(this, "Select a member in the table first.");
            return;
        }
        int id = (int) tableModel.getValueAt(row, 0);

        String name = txtName.getText().trim();
        String username = txtUsername.getText().trim();
        String phone = txtPhone.getText().trim();
        String password = new String(txtPassword.getPassword());

        if (name.isEmpty() || username.isEmpty() || phone.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Name, username and phone are required.");
            return;
        }

        try {
            // Load the stored member so the hash, join date and role are kept
            Member member = memberService.getMember(id);
            if (member == null) {
                JOptionPane.showMessageDialog(this, "That member no longer exists.");
                loadMembers();
                return;
            }

            if (!username.equals(member.getUsername()) && memberService.usernameExists(username)) {
                JOptionPane.showMessageDialog(
                        this,
                        "That username is already taken. Choose another.",
                        "Duplicate Username",
                        JOptionPane.WARNING_MESSAGE
                );
                return;
            }

            member.setFullName(name);
            member.setUsername(username);
            member.setPhone(phone);
            if (!password.isEmpty()) { // blank = keep the current password
                member.setPasswordHash(PasswordHasher.hash(password));
            }

            memberService.updateMember(member);

            clearForm();
            loadMembers();
            setMessage("Member updated.", Theme.GREEN);

        } catch (DataAccessException ex) {
            showDatabaseError(ex);
        }
    }

    private void deleteMember() {

        int row = memberTable.getSelectedRow();
        if (row < 0) {
            JOptionPane.showMessageDialog(this, "Select a member in the table first.");
            return;
        }
        int id = (int) tableModel.getValueAt(row, 0);
        String name = String.valueOf(tableModel.getValueAt(row, 1));

        int choice = JOptionPane.showConfirmDialog(
                this,
                "Delete " + name + "? This cannot be undone.",
                "Confirm Delete",
                JOptionPane.YES_NO_OPTION,
                JOptionPane.WARNING_MESSAGE
        );
        if (choice != JOptionPane.YES_OPTION) {
            return;
        }

        try {
            memberService.removeMember(id);
            clearForm();
            loadMembers();
            setMessage("Member deleted.", Theme.GREEN);

        } catch (DataAccessException ex) {
            if (isForeignKeyViolation(ex)) {
                JOptionPane.showMessageDialog(
                        this,
                        name + " cannot be deleted because they have contributions or loans on record.",
                        "Cannot Delete Member",
                        JOptionPane.WARNING_MESSAGE
                );
            } else {
                showDatabaseError(ex);
            }
        }
    }

    // ---------- helpers ----------

    private void loadMembers() {
        try {
            List<Member> members = memberService.searchMembersByNameOrId(txtSearch.getText().trim());
            tableModel.setRowCount(0);
            for (Member m : members) {
                tableModel.addRow(new Object[]{
                    m.getId(),
                    orDash(m.getFullName()),
                    orDash(m.getUsername()),
                    orDash(m.getPhone()),
                    orDash(m.getRole()),
                    m.getDateJoined() == null ? "-" : m.getDateJoined().toString()
                });
            }
            setMessage(members.size() + " member(s) shown.", Theme.MUTED);
        } catch (DataAccessException ex) {
            showDatabaseError(ex);
        }
    }

    private void fillFormFromSelection() {
        int row = memberTable.getSelectedRow();
        if (row < 0) {
            return;
        }
        txtName.setText(fromDash(tableModel.getValueAt(row, 1)));
        txtUsername.setText(fromDash(tableModel.getValueAt(row, 2)));
        txtPhone.setText(fromDash(tableModel.getValueAt(row, 3)));
        txtPassword.setText("");
        setMessage("Editing member #" + tableModel.getValueAt(row, 0)
                + " - leave password blank to keep it.", Theme.MUTED);
    }

    private void clearForm() {
        txtName.setText("");
        txtUsername.setText("");
        txtPhone.setText("");
        txtPassword.setText("");
        memberTable.clearSelection();
    }

    private void setMessage(String text, Color colour) {
        lblMessage.setText(text);
        lblMessage.setForeground(colour);
    }

    private void showDatabaseError(DataAccessException ex) {
        JOptionPane.showMessageDialog(
                this,
                "A database error occurred: " + ex.getMessage(),
                "Database Error",
                JOptionPane.ERROR_MESSAGE
        );
    }

    /** True if the exception (or any cause) is a foreign-key / integrity failure. */
    private static boolean isForeignKeyViolation(Throwable ex) {
        for (Throwable t = ex; t != null; t = t.getCause()) {
            if (t instanceof SQLIntegrityConstraintViolationException) {
                return true;
            }
            if (t instanceof SQLException && ((SQLException) t).getErrorCode() == 1451) {
                return true; // MySQL: cannot delete or update a parent row
            }
        }
        return false;
    }

    private static String orDash(String s) {
        return (s == null || s.trim().isEmpty()) ? "-" : s;
    }

    private static String fromDash(Object value) {
        String s = value == null ? "" : value.toString();
        return "-".equals(s) ? "" : s;
    }
}