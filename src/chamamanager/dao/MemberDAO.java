/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */
package chamamanager.dao;

import chamamanager.exceptions.DataAccessException;
import chamamanager.model.Member;
import chamamanager.model.Treasurer;
import chamamanager.util.DBConnection;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Handles persistence operations for {@link Member} via JDBC.
 *
 * @author gh7
 */
public class MemberDAO implements CrudOperations<Member> {

    @Override
 
    public void create(Member item) {
        String sql = "INSERT INTO members "
                + "(full_name, username, password_hash, phone, date_joined, role, status) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?)";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setString(1, item.getFullName());
            ps.setString(2, item.getUsername());
            ps.setString(3, item.getPasswordHash());
            ps.setString(4, item.getPhone());
            ps.setDate(5, Date.valueOf(item.getDateJoined()));
            ps.setString(6, item.getRole());
            ps.setString(7, item.getStatus());

            ps.executeUpdate();

        } catch (SQLException ex) {
            throw new DataAccessException("Could not add new member", ex);
        }
    }


    @Override
    public Member getById(int id) {
        String sql = "SELECT * FROM members WHERE member_id = ?";
        try (Connection conn = DBConnection.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return mapRow(rs);
                }
            }
        } catch (SQLException ex) {
            throw new DataAccessException("Could not find new member", ex);
        }
        return null;
    }

    @Override
    public List<Member> getAll() {
        List<Member> members = new ArrayList<>();
        String sql = "SELECT * FROM members WHERE status = 'APPROVED'";
        try (Connection conn = DBConnection.getConnection(); Statement st = conn.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) {
                members.add(mapRow(rs));
            }
        } catch (SQLException ex) {
            throw new DataAccessException("Could not retieve the members", ex);
        }
        return members;
    }

        @Override
    public void update(Member item) {
        String sql = "UPDATE members SET full_name = ?, username = ?, "
                + "password_hash = ?, phone = ?, date_joined = ?, role = ? "
                + "WHERE member_id = ?";
        try (Connection conn = DBConnection.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, item.getFullName());
            ps.setString(2, item.getUsername());
            ps.setString(3, item.getPasswordHash());
            ps.setString(4, item.getPhone());
            LocalDate joined = item.getDateJoined();
            ps.setDate(5, joined == null ? null : Date.valueOf(joined));
            ps.setString(6, item.getRole());
            ps.setInt(7, item.getId());
            ps.executeUpdate();
        } catch (SQLException ex) {
            throw new DataAccessException("Could not update the member details", ex);
        }
    }

    @Override
    public void delete(int id) {
        String sql = "DELETE FROM members WHERE member_id = ?";
        try (Connection conn = DBConnection.getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            ps.executeUpdate();
        } catch (SQLException ex) {
            throw new DataAccessException("Could not delete a member", ex);
        }
    }

    
    private Member mapRow(ResultSet rs) throws SQLException {
    String role = rs.getString("role");

    Member member;

    if ("TREASURER".equalsIgnoreCase(role)) {
        member = new Treasurer();
    } else {
        member = new Member();
    }

    member.setId(rs.getInt("member_id"));
    member.setFullName(rs.getString("full_name"));
    member.setUsername(rs.getString("username"));
    member.setPasswordHash(rs.getString("password_hash"));
    member.setPhone(rs.getString("phone"));
    member.setStatus(rs.getString("status"));

    java.sql.Date date = rs.getDate("date_joined");
    if (date != null) {
        member.setDateJoined(date.toLocalDate());
    }

    return member;
}

    
public Member findByUsername(String username) {
    String sql = "SELECT * FROM members WHERE username = ?";

    try (Connection conn = DBConnection.getConnection();
            PreparedStatement ps = conn.prepareStatement(sql)) {

        ps.setString(1, username);

        try (ResultSet rs = ps.executeQuery()) {
            if (rs.next()) {
                return mapRow(rs);
            }
        }

    } catch (SQLException ex) {
        throw new DataAccessException(
                "Could not find member by username", ex
        );
    }

    return null;
}
    /** Registrations waiting for the treasurer, oldest first. */
    public List<Member> getPending() {
        List<Member> members = new ArrayList<>();
        String sql = "SELECT * FROM members WHERE status = 'PENDING' ORDER BY member_id";
        try (Connection conn = DBConnection.getConnection();
                PreparedStatement ps = conn.prepareStatement(sql);
                ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                members.add(mapRow(rs));
            }
        } catch (SQLException ex) {
            throw new DataAccessException("Could not list pending registrations", ex);
        }
        return members;
    }

    /** Approves a pending registration; the join date becomes the approval date. */
    public boolean approve(int id, LocalDate joined) {
        String sql = "UPDATE members SET status = 'APPROVED', date_joined = ? "
                + "WHERE member_id = ? AND status = 'PENDING'";
        try (Connection conn = DBConnection.getConnection();
                PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setDate(1, Date.valueOf(joined));
            ps.setInt(2, id);
            return ps.executeUpdate() == 1;
        } catch (SQLException ex) {
            throw new DataAccessException("Could not approve the registration", ex);
        }
    }

    /** Deletes a registration, but only while it is still pending. */
    public boolean deletePending(int id) {
        String sql = "DELETE FROM members WHERE member_id = ? AND status = 'PENDING'";
        try (Connection conn = DBConnection.getConnection();
                PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            return ps.executeUpdate() == 1;
        } catch (SQLException ex) {
            throw new DataAccessException("Could not reject the registration", ex);
        }
    }

    public void updatePassword(int id, String passwordHash) {
        String sql = "UPDATE members SET password_hash = ? WHERE member_id = ?";
        try (Connection conn = DBConnection.getConnection();
                PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, passwordHash);
            ps.setInt(2, id);
            ps.executeUpdate();
        } catch (SQLException ex) {
            throw new DataAccessException("Could not update the password", ex);
        }
    }

    
public List<Member> searchByName(String name) {
    List<Member> members = new ArrayList<>();

    String sql = "SELECT * FROM members WHERE full_name LIKE ? AND status = 'APPROVED'";

    try (Connection conn = DBConnection.getConnection();
            PreparedStatement ps = conn.prepareStatement(sql)) {

        ps.setString(1, "%" + name + "%");

        try (ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                members.add(mapRow(rs));
            }
        }

    } catch (SQLException ex) {
        throw new DataAccessException(
                "Could not search members by name", ex
        );
    }
    return members;     
}
            /**
     * Finds members whose name contains the text, or whose ID equals it
     * (when the text is a whole number).
     */
     public List<Member> searchByNameOrId(String term) {
        List<Member> members = new ArrayList<>();
        String sql = "SELECT * FROM members WHERE (full_name LIKE ? OR member_id = ?) AND status = 'APPROVED'";

        int id = -1; // -1 never matches a real member ID
        try {
            id = Integer.parseInt(term.trim());
        } catch (NumberFormatException ignored) {
            // not a number: search by name only
        }

        try (Connection conn = DBConnection.getConnection();
                PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setString(1, "%" + term.trim() + "%");
            ps.setInt(2, id);

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    members.add(mapRow(rs));
                }
            }

        } catch (SQLException ex) {
            throw new DataAccessException(
                    "Could not search members by name or ID", ex
            );
        }

        return members;
    
    }

    
}
    // Additional lookup methods pending — to be added once finalized.
