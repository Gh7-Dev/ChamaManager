package chamamanager.presentation;

import chamamanager.exceptions.InvalidLoginException;
import chamamanager.exceptions.DataAccessException;
import chamamanager.logic.AuthService;
import chamamanager.model.Member;
import java.awt.*;
import javax.swing.*;

public class LoginFrame extends JFrame {

    private static final int MIN_PASSWORD_LENGTH = 8;
    private static final String CARD_LANDING = "LANDING";
    private static final String CARD_LOGIN = "LOGIN";

    private final CardLayout cards = new CardLayout();
    private final JPanel cardPanel = new JPanel(cards);

    private final JTextField txtUsername = new JTextField(16);
    private final JPasswordField txtPassword = new JPasswordField(16);
    private final JButton btnLogin = new JButton("Login");
    private final JButton btnStart = new JButton("Get Started");
    private final JButton btnBack = new JButton("Back");

    private final AuthService authService = new AuthService();

    public LoginFrame() {

        setTitle("Chama Manager");
        setSize(560, 420);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLocationRelativeTo(null);

        cardPanel.add(buildLandingPage(), CARD_LANDING);
        cardPanel.add(buildLoginPage(), CARD_LOGIN);
        add(cardPanel);

        btnStart.addActionListener(e -> showCard(CARD_LOGIN));
        btnBack.addActionListener(e -> showCard(CARD_LANDING));
        btnLogin.addActionListener(e -> login());

        showCard(CARD_LANDING);
    }

    /** Switches between the landing page and the login form. */
    private void showCard(String name) {
        cards.show(cardPanel, name);
        // Enter key triggers the main button of whichever page is showing
        getRootPane().setDefaultButton(CARD_LOGIN.equals(name) ? btnLogin : btnStart);
    }

    private JPanel buildForm() {
        JPanel form = new JPanel(new GridBagLayout());
        addRow(form, "Username:", txtUsername, 0);
        addRow(form, "Password:", txtPassword, 1);
        return form;
    }
        private JPanel buildLandingPage() {
        JPanel page = new JPanel(new BorderLayout(0, 8));
        page.add(Theme.header("Welcome to Chama Manager"), BorderLayout.NORTH);

        JPanel body = new JPanel();
        body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS));
        Theme.padPage(body);

        JLabel tagline = new JLabel(
                "Manage your chama's members, savings and loans in one place.");
        tagline.setForeground(Theme.MUTED);
        tagline.setAlignmentX(Component.LEFT_ALIGNMENT);
        body.add(tagline);
        body.add(Box.createVerticalStrut(20));

        String[] points = {
            "\u2022  Record and approve monthly contributions",
            "\u2022  Apply for, approve and repay loans",
            "\u2022  Track members, savings and reports"
        };
        for (String point : points) {
            JLabel line = new JLabel(point);
            line.setAlignmentX(Component.LEFT_ALIGNMENT);
            body.add(line);
            body.add(Box.createVerticalStrut(10));
        }
        page.add(body, BorderLayout.CENTER);

        JLabel hint = new JLabel("Members and the treasurer log in to continue.");
        hint.setForeground(Theme.MUTED);
        page.add(Theme.footer(hint, btnStart), BorderLayout.SOUTH);
        return page;
    }

    private JPanel buildLoginPage() {
        JPanel page = new JPanel(new BorderLayout(0, 8));
        page.add(Theme.header("Chama Manager - Login"), BorderLayout.NORTH);

        JPanel form = buildForm();
        Theme.padPage(form);
        page.add(form, BorderLayout.CENTER);

        JLabel hint = new JLabel("Enter your username and password.");
        hint.setForeground(Theme.MUTED);
        page.add(Theme.footer(hint, btnBack, btnLogin), BorderLayout.SOUTH);
        return page;
    }

    private static void addRow(JPanel form, String caption, JComponent field, int row) {
        GridBagConstraints c = new GridBagConstraints();
        c.gridy = row;
        c.insets = new Insets(8, 8, 8, 8);

        c.gridx = 0;
        c.anchor = GridBagConstraints.WEST;
        form.add(new JLabel(caption), c);

        c.gridx = 1;
        c.weightx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        form.add(field, c);
    }

    private void login() {

        String username = txtUsername.getText().trim();
        String password = new String(txtPassword.getPassword());

        if (username.isEmpty() || password.isEmpty()) {
            JOptionPane.showMessageDialog(
                    this,
                    "Please enter username and password.",
                    "Missing Information",
                    JOptionPane.WARNING_MESSAGE
            );
            return;
        }

        try {
            Member member = authService.login(username, password);

            // Route using the role retrieved from the database
            if ("TREASURER".equalsIgnoreCase(member.getRole())) {
                JOptionPane.showMessageDialog(
                        this,
                        "Welcome, Treasurer!",
                        "Login Successful",
                        JOptionPane.INFORMATION_MESSAGE
                );

                new TreasurerDashboard(member).setVisible(true);

                this.dispose();

            } else {

                MemberDashboard dashboard = new MemberDashboard(member);

                dashboard.setVisible(true);
                this.dispose();
            }

        } catch (InvalidLoginException ex) {

            JOptionPane.showMessageDialog(
                    this,
                    ex.getMessage(),
                    "Login Failed",
                    JOptionPane.ERROR_MESSAGE
            );

        } catch (chamamanager.exceptions.DataAccessException ex) {

            JOptionPane.showMessageDialog(
                    this,
                    "A database error occurred. Please try again.",
                    "Database Error",
                    JOptionPane.ERROR_MESSAGE
            );
        }
    }

    /**
     * Shows the change-password form for a logged-in user. Used by the member
     * and treasurer dashboards.
     *
     * @return true if the password was changed
     */
    public static boolean promptChangePassword(Component parent, Member member) {

        JPasswordField txtCurrent = new JPasswordField(16);
        JPasswordField txtNew = new JPasswordField(16);
        JPasswordField txtConfirm = new JPasswordField(16);

        JPanel form = new JPanel(new GridBagLayout());
        addRow(form, "Current password:", txtCurrent, 0);
        addRow(form, "New password:", txtNew, 1);
        addRow(form, "Confirm new password:", txtConfirm, 2);

        AuthService service = new AuthService();

        while (true) {
            int choice = JOptionPane.showConfirmDialog(
                    parent,
                    form,
                    "Change Password",
                    JOptionPane.OK_CANCEL_OPTION,
                    JOptionPane.PLAIN_MESSAGE
            );
            if (choice != JOptionPane.OK_OPTION) {
                return false;
            }

            String current = new String(txtCurrent.getPassword());
            String newPass = new String(txtNew.getPassword());
            String confirm = new String(txtConfirm.getPassword());

            String problem = null;
            if (current.isEmpty() || newPass.isEmpty() || confirm.isEmpty()) {
                problem = "Please fill in all fields.";
            } else if (newPass.length() < MIN_PASSWORD_LENGTH) {
                problem = "New password must be at least "
                        + MIN_PASSWORD_LENGTH + " characters.";
            } else if (!newPass.equals(confirm)) {
                problem = "New password and confirmation do not match.";
            } else if (newPass.equals(current)) {
                problem = "New password must be different from the current one.";
            }

            if (problem != null) {
                JOptionPane.showMessageDialog(parent, problem,
                        "Change Password", JOptionPane.WARNING_MESSAGE);
                continue; // show the form again
            }

            try {
                service.changePassword(member.getId(), current, newPass);
                JOptionPane.showMessageDialog(parent,
                        "Your password has been changed.",
                        "Password Changed", JOptionPane.INFORMATION_MESSAGE);
                return true;

            } catch (InvalidLoginException ex) {
                JOptionPane.showMessageDialog(parent, ex.getMessage(),
                        "Change Password", JOptionPane.WARNING_MESSAGE);
                txtCurrent.setText("");

            } catch (DataAccessException ex) {
                JOptionPane.showMessageDialog(parent,
                        "A database error occurred. Please try again.",
                        "Database Error", JOptionPane.ERROR_MESSAGE);
                return false;
            }
            
        }
    }
                /**
     * Logs the current user out: closes the dashboard and every screen opened
     * from it, then shows a fresh login screen. Used by the member and
     * treasurer dashboards.
     */
    public static void logout(Component parent) {
        int choice = JOptionPane.showConfirmDialog(
                parent,
                "Are you sure you want to log out?",
                "Log Out",
                JOptionPane.YES_NO_OPTION
        );
        if (choice != JOptionPane.YES_OPTION) {
            return;
        }

        LoginFrame login = new LoginFrame();
        login.setVisible(true);

        // Close the dashboard and any other window left open (such as the
        // Record Contribution and Reports windows), so a logged-out user
        // cannot keep using them.
        for (Window w : Window.getWindows()) {
            if (w != login && w.isVisible()) {
                w.dispose();
            }
        }
    }
        

    
}