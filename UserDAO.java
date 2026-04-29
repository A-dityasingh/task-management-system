package in.ctrlplussubmit.dao;


import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;

import in.ctrlplussubmit.model.User;
import in.ctrlplussubmit.util.DBConnection;

/**
 * UserDAO — Data Access Object for the `users` table
 *
 * Contains all SQL operations related to users:
 *   - Authentication (findByEmail)
 *   - CRUD (save, update, deactivate)
 *   - Listing (findAll, findByRole)
 *
 * Every method gets a fresh connection via DBConnection.getConnection().
 * Uses PreparedStatements throughout — no string concatenation (SQL injection safe).
 */
public class UserDAO {

    // -------------------------------------------------------
    //  FIND / READ
    // -------------------------------------------------------

    /**
     * Finds a user by email address.
     * Used during login to fetch the user and verify password.
     *
     * @param email  the email typed in the login form
     * @return       User object if found, null otherwise
     */
    public User findByEmail(String email) {
        String sql = "SELECT * FROM users WHERE email = ?";
        try (PreparedStatement ps = DBConnection.getConnection().prepareStatement(sql)) {
            ps.setString(1, email);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
					return mapRow(rs);
				}
            }
        } catch (SQLException e) {
            System.err.println("[UserDAO] findByEmail error: " + e.getMessage());
        }
        return null;
    }

    /**
     * Finds a user by their primary key ID.
     *
     * @param id  user's numeric ID
     * @return    User object if found, null otherwise
     */
    public User findById(int id) {
        String sql = "SELECT * FROM users WHERE id = ? LIMIT 1";
        try (PreparedStatement ps = DBConnection.getConnection().prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
					return mapRow(rs);
				}
            }
        } catch (SQLException e) {
            System.err.println("[UserDAO] findById error: " + e.getMessage());
        }
        return null;
    }

    /**
     * Returns all users in the system (for Admin user management panel).
     */
    public List<User> findAll() {
        List<User> users = new ArrayList<>();
        String sql = "SELECT * FROM users ORDER BY created_at DESC";
        try (PreparedStatement ps = DBConnection.getConnection().prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
				users.add(mapRow(rs));
			}
        } catch (SQLException e) {
            System.err.println("[UserDAO] findAll error: " + e.getMessage());
        }
        return users;
    }

    /**
     * Returns all users with a specific role.
     *
     * @param role  "ADMIN", "FACULTY", or "STUDENT"
     */
    public List<User> findByRole(String role) {
        List<User> users = new ArrayList<>();
        String sql = "SELECT * FROM users WHERE role = ? ORDER BY full_name ASC";
        try (PreparedStatement ps = DBConnection.getConnection().prepareStatement(sql)) {
            ps.setString(1, role);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
					users.add(mapRow(rs));
				}
            }
        } catch (SQLException e) {
            System.err.println("[UserDAO] findByRole error: " + e.getMessage());
        }
        return users;
    }

    /**
     * Searches users by name or email (for Admin search box).
     *
     * @param keyword  search string (partial match)
     */
    public List<User> search(String keyword) {
        List<User> users = new ArrayList<>();
        String sql = "SELECT * FROM users " +
                     "WHERE full_name LIKE ? OR email LIKE ? " +
                     "ORDER BY full_name ASC";
        String pattern = "%" + keyword + "%";
        try (PreparedStatement ps = DBConnection.getConnection().prepareStatement(sql)) {
            ps.setString(1, pattern);
            ps.setString(2, pattern);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
					users.add(mapRow(rs));
				}
            }
        } catch (SQLException e) {
            System.err.println("[UserDAO] search error: " + e.getMessage());
        }
        return users;
    }

    /**
     * Checks whether an email already exists in the database.
     * Used during registration / account creation to prevent duplicates.
     */
    public boolean emailExists(String email) {
        String sql = "SELECT COUNT(*) FROM users WHERE email = ?";
        try (PreparedStatement ps = DBConnection.getConnection().prepareStatement(sql)) {
            ps.setString(1, email);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
					return rs.getInt(1) > 0;
				}
            }
        } catch (SQLException e) {
            System.err.println("[UserDAO] emailExists error: " + e.getMessage());
        }
        return false;
    }

    // -------------------------------------------------------
    //  CREATE
    // -------------------------------------------------------

    /**
     * Inserts a new user into the database.
     * The generated ID is set back on the User object.
     *
     * @param user  User object with fullName, email, passwordHash, role set
     * @return      true if inserted successfully
     */
    public boolean save(User user) {
        String sql = "INSERT INTO users (full_name, email, password, role, is_active) " +
                     "VALUES (?, ?, ?, ?, ?)";
        try (PreparedStatement ps = DBConnection.getConnection().prepareStatement(
                sql, Statement.RETURN_GENERATED_KEYS)) {

            ps.setString(1, user.getFullName());
            ps.setString(2, user.getEmail());
            ps.setString(3, user.getPasswordHash());
            ps.setString(4, user.getRole());
            ps.setBoolean(5, user.isActive());

            int rows = ps.executeUpdate();
            if (rows > 0) {
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    if (keys.next()) {
						user.setId(keys.getInt(1));
					}
                }
                return true;
            }
        } catch (SQLException e) {
            System.err.println("[UserDAO] save error: " + e.getMessage());
        }
        return false;
    }

    // -------------------------------------------------------
    //  UPDATE
    // -------------------------------------------------------

    /**
     * Updates an existing user's profile fields.
     * Does NOT update password or role (use dedicated methods for those).
     *
     * @param user  User object with updated fullName, email, profilePic
     * @return      true if updated successfully
     */
    public boolean update(User user) {
        String sql = "UPDATE users SET full_name = ?, email = ?, profile_picture = ? " +
                     "WHERE id = ?";
        try (PreparedStatement ps = DBConnection.getConnection().prepareStatement(sql)) {
            ps.setString(1, user.getFullName());
            ps.setString(2, user.getEmail());
            ps.setString(3, user.getProfilePic());
            ps.setInt(4, user.getId());
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            System.err.println("[UserDAO] update error: " + e.getMessage());
        }
        return false;
    }

    /**
     * Updates a user's password hash (for password change feature).
     */
    public boolean updatePassword(int userId, String newPasswordHash) {
        String sql = "UPDATE users SET password = ? WHERE id = ?";
        try (PreparedStatement ps = DBConnection.getConnection().prepareStatement(sql)) {
            ps.setString(1, newPasswordHash);
            ps.setInt(2, userId);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            System.err.println("[UserDAO] updatePassword error: " + e.getMessage());
        }
        return false;
    }

    /**
     * Updates a user's role (Admin function).
     */
    public boolean updateRole(int userId, String newRole) {
        String sql = "UPDATE users SET role = ? WHERE id = ?";
        try (PreparedStatement ps = DBConnection.getConnection().prepareStatement(sql)) {
            ps.setString(1, newRole);
            ps.setInt(2, userId);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            System.err.println("[UserDAO] updateRole error: " + e.getMessage());
        }
        return false;
    }

    // -------------------------------------------------------
    //  ACTIVATE / DEACTIVATE
    // -------------------------------------------------------

    /**
     * Toggles a user's active status.
     * Deactivated users cannot log in (checked in LoginServlet).
     *
     * @param userId    the user's ID
     * @param isActive  true = activate, false = deactivate
     */
    public boolean setActiveStatus(int userId, boolean isActive) {
        String sql = "UPDATE users SET is_active = ? WHERE id = ?";
        try (PreparedStatement ps = DBConnection.getConnection().prepareStatement(sql)) {
            ps.setBoolean(1, isActive);
            ps.setInt(2, userId);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            System.err.println("[UserDAO] setActiveStatus error: " + e.getMessage());
        }
        return false;
    }

    // -------------------------------------------------------
    //  STATS — for Admin Dashboard
    // -------------------------------------------------------

    /** Returns the total count of users with a specific role. */
    public int countByRole(String role) {
        String sql = "SELECT COUNT(*) FROM users WHERE role = ?";
        try (PreparedStatement ps = DBConnection.getConnection().prepareStatement(sql)) {
            ps.setString(1, role);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
					return rs.getInt(1);
				}
            }
        } catch (SQLException e) {
            System.err.println("[UserDAO] countByRole error: " + e.getMessage());
        }
        return 0;
    }

    // -------------------------------------------------------
    //  PRIVATE HELPER — map ResultSet row → User object
    // -------------------------------------------------------

    /**
     * Maps the current row of a ResultSet to a User object.
     * Call this inside a while(rs.next()) loop.
     */
    private User mapRow(ResultSet rs) throws SQLException {
        User user = new User();
        user.setId(rs.getInt("id"));
        user.setFullName(rs.getString("full_name"));
        user.setEmail(rs.getString("email"));
        user.setPasswordHash(rs.getString("password"));
        user.setRole(rs.getString("role"));
        user.setActive(rs.getBoolean("is_active"));
        user.setProfilePic(rs.getString("profile_picture"));

        Timestamp createdAt = rs.getTimestamp("created_at");
        if (createdAt != null) {
			user.setCreatedAt(createdAt.toLocalDateTime());
		}

        Timestamp updatedAt = rs.getTimestamp("updated_at");
        if (updatedAt != null) {
			user.setUpdatedAt(updatedAt.toLocalDateTime());
		}

        return user;
    }
}