package in.ctrlplussubmit.dao;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;

import in.ctrlplussubmit.model.Notification;
import in.ctrlplussubmit.util.DBConnection;

/**
 * NotificationDAO — Data Access Object for the `notifications` table
 *
 * Operations:
 *   create()       : Insert a new notification (called when task assigned, reviewed, etc.)
 *   getAll()       : All notifications for a user (newest first)
 *   getUnread()    : Only unread notifications (for badge count)
 *   markRead()     : Mark a single notification as read
 *   markAllRead()  : Mark all of a user's notifications as read
 *   countUnread()  : Fast count for navbar badge
 */
public class NotificationDAO {

    // =====================================================
    //  CREATE
    // =====================================================

    /**
     * Inserts a new notification row.
     * Called from TaskAssignmentDAO (TASK_ASSIGNED) and
     * SubmissionReviewServlet (SUBMISSION_REVIEWED).
     *
     * @param notif  Notification with userId, title, message, type, relatedTaskId set
     * @return       true if inserted successfully
     */
    public boolean create(Notification notif) {
        String sql = """
            INSERT INTO notifications
                (user_id, title, message, type, is_read, related_task_id)
            VALUES (?, ?, ?, ?, 0, ?)
            """;
        try (PreparedStatement ps = DBConnection.getConnection().prepareStatement(
                sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, notif.getUserId());
            ps.setString(2, notif.getTitle());
            ps.setString(3, notif.getMessage());
            ps.setString(4, notif.getType());
            if (notif.getRelatedTaskId() != null) {
				ps.setInt(5, notif.getRelatedTaskId());
			} else {
				ps.setNull(5, Types.INTEGER);
			}

            if (ps.executeUpdate() > 0) {
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    if (keys.next()) {
						notif.setId(keys.getInt(1));
					}
                }
                return true;
            }
        } catch (SQLException e) {
            System.err.println("[NotificationDAO] create error: " + e.getMessage());
        }
        return false;
    }

    /**
     * Convenience factory — creates and inserts a notification in one call.
     */
    public boolean notify(int userId, String title, String message,
                          String type, Integer relatedTaskId) {
        return create(new Notification(userId, title, message, type, relatedTaskId));
    }

    // =====================================================
    //  READ
    // =====================================================

    /**
     * Returns all notifications for a user, newest first.
     * Used on the full notifications page.
     */
    public List<Notification> getAll(int userId) {
        List<Notification> list = new ArrayList<>();
        String sql = """
            SELECT * FROM notifications
            WHERE user_id = ?
            ORDER BY created_at DESC
            """;
        try (PreparedStatement ps = DBConnection.getConnection().prepareStatement(sql)) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
					list.add(mapRow(rs));
				}
            }
        } catch (SQLException e) {
            System.err.println("[NotificationDAO] getAll error: " + e.getMessage());
        }
        return list;
    }

    /**
     * Returns only unread notifications for a user.
     * Used when loading the notification badge count on page load.
     */
    public List<Notification> getUnread(int userId) {
        List<Notification> list = new ArrayList<>();
        String sql = """
            SELECT * FROM notifications
            WHERE user_id = ? AND is_read = 0
            ORDER BY created_at DESC
            """;
        try (PreparedStatement ps = DBConnection.getConnection().prepareStatement(sql)) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
					list.add(mapRow(rs));
				}
            }
        } catch (SQLException e) {
            System.err.println("[NotificationDAO] getUnread error: " + e.getMessage());
        }
        return list;
    }

    /**
     * Returns the count of unread notifications (fast — for badge display).
     */
    public int countUnread(int userId) {
        String sql = "SELECT COUNT(*) FROM notifications WHERE user_id = ? AND is_read = 0";
        try (PreparedStatement ps = DBConnection.getConnection().prepareStatement(sql)) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
					return rs.getInt(1);
				}
            }
        } catch (SQLException e) {
            System.err.println("[NotificationDAO] countUnread error: " + e.getMessage());
        }
        return 0;
    }

    // =====================================================
    //  MARK READ
    // =====================================================

    /**
     * Marks a single notification as read.
     * Called when the student clicks on a notification.
     *
     * @param notifId   the notification's ID
     * @param userId    the student's ID (ownership check — can't mark others' notifications)
     */
    public boolean markRead(int notifId, int userId) {
        String sql = "UPDATE notifications SET is_read = 1 WHERE id = ? AND user_id = ?";
        try (PreparedStatement ps = DBConnection.getConnection().prepareStatement(sql)) {
            ps.setInt(1, notifId);
            ps.setInt(2, userId);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            System.err.println("[NotificationDAO] markRead error: " + e.getMessage());
        }
        return false;
    }

    /**
     * Marks ALL notifications as read for a user.
     * Called when student clicks "Mark all as read".
     */
    public boolean markAllRead(int userId) {
        String sql = "UPDATE notifications SET is_read = 1 WHERE user_id = ? AND is_read = 0";
        try (PreparedStatement ps = DBConnection.getConnection().prepareStatement(sql)) {
            ps.setInt(1, userId);
            ps.executeUpdate();
            return true;
        } catch (SQLException e) {
            System.err.println("[NotificationDAO] markAllRead error: " + e.getMessage());
        }
        return false;
    }

    // =====================================================
    //  PRIVATE HELPERS
    // =====================================================

    private Notification mapRow(ResultSet rs) throws SQLException {
        Notification n = new Notification();
        n.setId(rs.getInt("id"));
        n.setUserId(rs.getInt("user_id"));
        n.setTitle(rs.getString("title"));
        n.setMessage(rs.getString("message"));
        n.setType(rs.getString("type"));
        n.setRead(rs.getBoolean("is_read"));

        int taskId = rs.getInt("related_task_id");
        if (!rs.wasNull()) {
			n.setRelatedTaskId(taskId);
		}

        Timestamp createdAt = rs.getTimestamp("created_at");
        if (createdAt != null) {
			n.setCreatedAt(createdAt.toLocalDateTime());
		}

        return n;
    }
}
