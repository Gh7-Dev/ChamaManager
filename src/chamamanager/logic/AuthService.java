package chamamanager.logic;
import chamamanager.dao.MemberDAO;
import chamamanager.model.Member;
import chamamanager.exceptions.InvalidLoginException;
import chamamanager.util.PasswordHasher;

/**
 * Handles authentication-related operations.
 *
 * Validates login credentials and uses {@link InvalidLoginException} to signal
 * failed authentication.
 *
 * @author gh7
 */
public class AuthService {
    private MemberDAO memberDAO = new MemberDAO();

    /**
     * Validates a username/password pair.
     *
     * @param username the account username
     * @param password the plain-text password to verify
     * @return {@code true} if the credentials are valid
     * @throws InvalidLoginException if the credentials are not valid
     */
    
public Member login(String username, String password)
        throws InvalidLoginException {

    Member member = memberDAO.findByUsername(username);

    if (member == null) {
        throw new InvalidLoginException(
                "Invalid username or password"
        );
    }

    if (!verifyPassword(password, member.getPasswordHash())) {
        throw new InvalidLoginException(
                "Invalid username or password"
        );
    }

    if (Member.STATUS_PENDING.equals(member.getStatus())) {
        throw new InvalidLoginException(
                "Your registration is awaiting the treasurer's approval."
        );
    }

    return member;
}


    /**
     * Verifies a plain-text password against a stored hash.
     *
     * @param password the plain-text password
     * @param storedHash the stored password hash
     * @return {@code true} if the password matches the stored hash
     */
    public boolean verifyPassword(String password, String storedHash) {
        return PasswordHasher.verify(password, storedHash);
    }
        /**
     * Changes a member's password after checking the current one.
     *
     * @param memberId the member's identifier
     * @param currentPassword the plain-text current password
     * @param newPassword the plain-text new password
     * @throws InvalidLoginException if the current password is wrong
     */
    public void changePassword(int memberId, String currentPassword,
            String newPassword) throws InvalidLoginException {

        Member member = memberDAO.getById(memberId);

        if (member == null
                || !verifyPassword(currentPassword, member.getPasswordHash())) {
            throw new InvalidLoginException("Current password is incorrect");
        }

        memberDAO.updatePassword(memberId, PasswordHasher.hash(newPassword));
    }
}