/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */
package chamamanager.logic;

import chamamanager.dao.MemberDAO;
import chamamanager.model.Member;
import chamamanager.util.PasswordHasher;
import java.time.LocalDate;
import java.util.List;

/**
 * Handles member-related business operations.
 *
 * Coordinates member operations with {@link MemberDAO}.
 *
 * @author gh7
 */
public class MemberService {

    private final MemberDAO memberDAO;

    public MemberService(MemberDAO memberDAO) {
        this.memberDAO = memberDAO;
    }
    /**
     * Saves a self-registration as a PENDING member.
     *
     * @throws IllegalArgumentException with a message for the user if a
     * field is invalid or the username is taken
     */
    public void registerPending(String fullName, String username, String phone,
            String password) {
        String name = fullName.trim();
        String user = username.trim();
        String tel = phone.trim();

        if (name.isEmpty() || user.isEmpty() || tel.isEmpty() || password.isEmpty()) {
            throw new IllegalArgumentException("Please fill in all fields.");
        }
        if (name.length() > 100 || user.length() > 50 || tel.length() > 20) {
            throw new IllegalArgumentException(
                    "Name, username or phone number is too long.");
        }
        if (password.length() < 8) {
            throw new IllegalArgumentException(
                    "Password must be at least 8 characters.");
        }
        if (usernameExists(user)) {
            throw new IllegalArgumentException(
                    "That username is already taken. Choose another.");
        }

        Member member = new Member(); // self-registration is never TREASURER
        member.setFullName(name);
        member.setUsername(user);
        member.setPhone(tel);
        member.setPasswordHash(PasswordHasher.hash(password));
        member.setDateJoined(LocalDate.now());
        member.setStatus(Member.STATUS_PENDING);
        memberDAO.create(member);
    }

    public List<Member> getPendingMembers() {
        return memberDAO.getPending();
    }

    /** @return false if the registration is no longer pending */
    public boolean approveMember(int id) {
        return memberDAO.approve(id, LocalDate.now());
    }

    /** @return false if the registration is no longer pending */
    public boolean rejectMember(int id) {
        return memberDAO.deletePending(id);
    }

    //Checck whetther the username exist
    public boolean usernameExists(String username) {
        return memberDAO.findByUsername(username) != null;
    }


    /**
     * Registers a new member.
     *
     * @param member the member to register
     */
    public void registerMember(Member member) {
        memberDAO.create(member);
    }
        /**
     * Updates an existing member's details.
     *
     * @param member the member with updated values
     */
    public void updateMember(Member member) {
        memberDAO.update(member);
    }

    /**
     * Retrieves a member by identifier.
     *
     * @param id the member identifier
     * @return the matching member, or {@code null}
     */
    public Member getMember(int id) {
        return memberDAO.getById(id);
    }

    /**
     * Lists all members.
     *
     * @return a list of all members
     */
    public List<Member> getAllMembers() {
        return memberDAO.getAll();
    }
    
public List<Member> searchMembers(String name) {
    return memberDAO.searchByName(name);
}
    public List<Member> searchMembersByNameOrId(String term) {
        return memberDAO.searchByNameOrId(term);
    }

    /**
     * Removes a member by identifier.
     *
     * @param id the member identifier
     */
    public void removeMember(int id) {
        memberDAO.delete(id);
    }
}