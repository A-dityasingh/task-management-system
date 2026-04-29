package in.ctrlplussubmit.dao;


import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;

import in.ctrlplussubmit.model.AccountRequest;
import in.ctrlplussubmit.util.DBConnection;

/**
 * AccountRequestDAO — Data Access Object for `account_requests` table
 *
 * Operations:
 *   - save()       : Insert a new request (from public request form)
 *   - getPending() : Fetch all pending requests (Admin Panel)
 *   - approve()    : Mark APPROVED (Admin action — also triggers user creation)
 *   - reject()     : Mark REJECTED (Admin action)
 *   - emailExists(): Prevent duplicate requests for same email
 */
public class AccountRequestDAO {

    // -------------------------------------------------------
    //  CREATE
    // -------------------------------------------------------

    /**
     * Saves a new account request submitted from the public form.
     * The generated ID is set back on the object.
     *
     * @param req  AccountRequest with fullName, email, requestedRole, message
     * @return     true if saved successfully
     */
    public boolean save(AccountRequest req) {
        String sql = "INSERT INTO account_requests " +
                     "(full_name, email, requested_role, message, status) " +
                     "VALUES (?, ?, ?, ?, 'PENDING')";
        try (PreparedStatement ps = DBConnection.getConnection().prepareStatement(
                sql, Statement.RETURN_GENERATED_KEYS)) {

            ps.setString(1, req.getFullName());
            ps.setString(2, req.getEmail());
            ps.setString(3, req.getRequestedRole());
            ps.setString(4, req.getMessage());

            int rows = ps.executeUpdate();
            if (rows > 0) {
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    if (keys.next()) {
						req.setId(keys.getInt(1));
					}
                }
                return true;
            }
        } catch (SQLException e) {
            System.err.println("[AccountRequestDAO] save error: " + e.getMessage());
        }
        return false;
    }

    // -------------------------------------------------------
    //  READ
    // -------------------------------------------------------

    /**
     * Returns all PENDING account requests for the Admin approval panel.
     */
    public List<AccountRequest> getPending() {
        return findByStatus("PENDING");
    }

    /**
     * Returns all requests regardless of status (full history view).
     */
    public List<AccountRequest> findAll() {
        List<AccountRequest> list = new ArrayList<>();
        String sql = "SELECT * FROM account_requests ORDER BY requested_at DESC";
        try (PreparedStatement ps = DBConnection.getConnection().prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
				list.add(mapRow(rs));
			}
        } catch (SQLException e) {
            System.err.println("[AccountRequestDAO] findAll error: " + e.getMessage());
        }
        return list;
    }

    /**
     * Finds a single request by its ID.
     */
    public AccountRequest findById(int id) {
        String sql = "SELECT * FROM account_requests WHERE id = ? LIMIT 1";
        try (PreparedStatement ps = DBConnection.getConnection().prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
					return mapRow(rs);
				}
            }
        } catch (SQLException e) {
            System.err.println("[AccountRequestDAO] findById error: " + e.getMessage());
        }
        return null;
    }

    /**
     * Checks whether a PENDING request already exists for a given email.
     * Prevents the same person from spamming the request form.
     */
    public boolean pendingExistsForEmail(String email) {
        String sql = "SELECT COUNT(*) FROM account_requests " +
                     "WHERE email = ? AND status = 'PENDING'";
        try (PreparedStatement ps = DBConnection.getConnection().prepareStatement(sql)) {
            ps.setString(1, email);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
					return rs.getInt(1) > 0;
				}
            }
        } catch (SQLException e) {
            System.err.println("[AccountRequestDAO] pendingExistsForEmail error: " + e.getMessage());
        }
        return false;
    }

    // -------------------------------------------------------
    //  UPDATE — Admin approval actions
    // -------------------------------------------------------

    /**
     * Marks a request as APPROVED.
     * Called after the Admin successfully creates the user account.
     *
     * @param requestId   ID of the account request
     * @param adminId     ID of the Admin who approved
     */
    public boolean approve(int requestId, int adminId) {
        return updateStatus(requestId, "APPROVED", adminId);
    }

    /**
     * Marks a request as REJECTED by the Admin.
     *
     * @param requestId   ID of the account request
     * @param adminId     ID of the Admin who rejected
     */
    public boolean reject(int requestId, int adminId) {
        return updateStatus(requestId, "REJECTED", adminId);
    }

    // -------------------------------------------------------
    //  STATS — for Admin Dashboard badge / counter
    // -------------------------------------------------------

    /** Returns count of pending requests (shown as a badge in Admin panel). */
    public int countPending() {
        String sql = "SELECT COUNT(*) FROM account_requests WHERE status = 'PENDING'";
        try (PreparedStatement ps = DBConnection.getConnection().prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            if (rs.next()) {
				return rs.getInt(1);
			}
        } catch (SQLException e) {
            System.err.println("[AccountRequestDAO] countPending error: " + e.getMessage());
        }
        return 0;
    }

    // -------------------------------------------------------
    //  PRIVATE HELPERS
    // -------------------------------------------------------

    private List<AccountRequest> findByStatus(String status) {
        List<AccountRequest> list = new ArrayList<>();
        String sql = "SELECT * FROM account_requests WHERE status = ? ORDER BY requested_at DESC";
        try (PreparedStatement ps = DBConnection.getConnection().prepareStatement(sql)) {
            ps.setString(1, status);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
					list.add(mapRow(rs));
				}
            }
        } catch (SQLException e) {
            System.err.println("[AccountRequestDAO] findByStatus error: " + e.getMessage());
        }
        return list;
    }

    private boolean updateStatus(int requestId, String status, int adminId) {
        String sql = "UPDATE account_requests " +
                     "SET status = ?, reviewed_by = ?, reviewed_at = NOW() " +
                     "WHERE id = ?";
        try (PreparedStatement ps = DBConnection.getConnection().prepareStatement(sql)) {
            ps.setString(1, status);
            ps.setInt(2, adminId);
            ps.setInt(3, requestId);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            System.err.println("[AccountRequestDAO] updateStatus error: " + e.getMessage());
        }
        return false;
    }

    /** Maps a ResultSet row to an AccountRequest object. */
    private AccountRequest mapRow(ResultSet rs) throws SQLException {
        AccountRequest req = new AccountRequest();
        req.setId(rs.getInt("id"));
        req.setFullName(rs.getString("full_name"));
        req.setEmail(rs.getString("email"));
        req.setRequestedRole(rs.getString("requested_role"));
        req.setMessage(rs.getString("message"));
        req.setStatus(rs.getString("status"));
        req.setReviewedBy(rs.getInt("reviewed_by"));

        Timestamp reviewedAt = rs.getTimestamp("reviewed_at");
        if (reviewedAt != null) {
			req.setReviewedAt(reviewedAt.toLocalDateTime());
		}

        Timestamp requestedAt = rs.getTimestamp("requested_at");
        if (requestedAt != null) {
			req.setRequestedAt(requestedAt.toLocalDateTime());
		}

        return req;
    }
}

