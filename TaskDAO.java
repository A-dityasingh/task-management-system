package in.ctrlplussubmit.dao;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import in.ctrlplussubmit.model.Task;
import in.ctrlplussubmit.util.DBConnection;

public class TaskDAO {

    // ── CREATE ──────────────────────────────────────────────────────────────
    // BUG FIX: removed assign_type, batch_id, student_id from INSERT —
    //          those columns no longer exist on the tasks table.
    public boolean create(Task task) {
        String sql = """
            INSERT INTO tasks
                (title, description, faculty_id, deadline,
                 attach_file_path, attach_file_name,
                 max_marks, is_active)
            VALUES (?, ?, ?, ?, ?, ?, ?, 1)
            """;

        try (PreparedStatement ps = DBConnection.getConnection()
                .prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {

            ps.setString(1, task.getTitle());
            ps.setString(2, task.getDescription());
            ps.setInt(3, task.getFacultyId());
            ps.setTimestamp(4, Timestamp.valueOf(task.getDeadline()));
            ps.setString(5, task.getAttachFilePath());
            ps.setString(6, task.getAttachFileName());
            ps.setInt(7, task.getMaxMarks());

            if (ps.executeUpdate() > 0) {
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    if (keys.next()) {
						task.setId(keys.getInt(1));
					}
                }
                return true;
            }

        } catch (SQLException e) {
            System.err.println("[TaskDAO] create error: " + e.getMessage());
        }
        return false;
    }

    // ── READ — Faculty views ─────────────────────────────────────────────────
    public List<Task> findByFaculty(int facultyId) {
        List<Task> list = new ArrayList<>();
        String sql = """
            SELECT t.*,
                   u.full_name AS faculty_name,
                   COUNT(DISTINCT s.student_id)  AS total_assigned,
                   SUM(CASE WHEN s.status IN ('SUBMITTED','LATE','REVIEWED',
                       'APPROVED','NEEDS_IMPROVEMENT','REJECTED') THEN 1 ELSE 0 END)
                       AS total_submitted,
                   SUM(CASE WHEN s.status IN ('SUBMITTED','LATE') THEN 1 ELSE 0 END)
                       AS pending_review
            FROM tasks t
            LEFT JOIN users u       ON t.faculty_id = u.id
            LEFT JOIN submissions s ON t.id = s.task_id
            WHERE t.faculty_id = ? AND t.is_active = 1
            GROUP BY t.id, u.full_name
            ORDER BY t.deadline ASC
            """;
        try (PreparedStatement ps = DBConnection.getConnection().prepareStatement(sql)) {
            ps.setInt(1, facultyId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
					list.add(mapRow(rs, true));
				}
            }
        } catch (SQLException e) {
            System.err.println("[TaskDAO] findByFaculty error: " + e.getMessage());
        }
        return list;
    }

    public Task findById(int taskId, int facultyId) {
        boolean checkOwnership = facultyId > 0;

        // FIX: was splitting across two text blocks with + "..." + which loses the
        // newline before GROUP BY. String.formatted() keeps everything in one block.
        String sql = """
            SELECT t.*, u.full_name AS faculty_name,
                   COUNT(DISTINCT s.student_id)  AS total_assigned,
                   SUM(CASE WHEN s.status NOT IN ('PENDING') THEN 1 ELSE 0 END)
                       AS total_submitted,
                   SUM(CASE WHEN s.status IN ('SUBMITTED','LATE') THEN 1 ELSE 0 END)
                       AS pending_review
            FROM tasks t
            LEFT JOIN users u       ON t.faculty_id = u.id
            LEFT JOIN submissions s ON t.id = s.task_id
            WHERE t.id = ?
            %s
            GROUP BY t.id, u.full_name
            LIMIT 1
            """.formatted(checkOwnership ? "AND t.faculty_id = ?" : "");

        try (PreparedStatement ps = DBConnection.getConnection().prepareStatement(sql)) {
            ps.setInt(1, taskId);
            if (checkOwnership) {
				ps.setInt(2, facultyId);
			}
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
					return mapRow(rs, true);
				}
            }
        } catch (SQLException e) {
            System.err.println("[TaskDAO] findById error: " + e.getMessage());
        }
        return null;
    }

    // ── READ — Student views ─────────────────────────────────────────────────
    // BUG FIX: was filtering on tasks.assign_type / tasks.student_id (columns
    //          no longer on the tasks table). Now correctly JOINs through
    //          task_assignments to find tasks assigned to this student —
    //          either directly (INDIVIDUAL) or via a batch they belong to (BATCH).
    public List<Task> findAssignedToStudent(int studentId) {
        List<Task> list = new ArrayList<>();
        String sql = """
            SELECT DISTINCT t.*,
                   u.full_name AS faculty_name,
                   s.status    AS submission_status
            FROM tasks t
            JOIN  users u       ON t.faculty_id = u.id
            LEFT JOIN submissions s ON s.task_id = t.id AND s.student_id = ?
            WHERE t.is_active = 1
              AND (
                    EXISTS (
                        SELECT 1 FROM task_assignments ta
                        WHERE  ta.task_id         = t.id
                          AND  ta.assignment_type = 'INDIVIDUAL'
                          AND  ta.student_id      = ?
                    )
                    OR
                    EXISTS (
                        SELECT 1 FROM task_assignments ta
                        JOIN   batch_students bs ON bs.batch_id = ta.batch_id
                        WHERE  ta.task_id         = t.id
                          AND  ta.assignment_type = 'BATCH'
                          AND  bs.student_id      = ?
                    )
              )
            ORDER BY t.deadline ASC
            """;

        try (PreparedStatement ps = DBConnection.getConnection().prepareStatement(sql)) {
            ps.setInt(1, studentId);
            ps.setInt(2, studentId);
            ps.setInt(3, studentId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
					list.add(mapRow(rs, false));
				}
            }
        } catch (SQLException e) {
            System.err.println("[TaskDAO] findAssignedToStudent error: " + e.getMessage());
        }
        return list;
    }

    // ── UPDATE ───────────────────────────────────────────────────────────────
    public boolean update(Task task) {
        String sql = """
            UPDATE tasks
            SET title = ?, description = ?, deadline = ?, max_marks = ?,
                attach_file_path = COALESCE(?, attach_file_path),
                attach_file_name = COALESCE(?, attach_file_name)
            WHERE id = ? AND faculty_id = ?
            """;
        try (PreparedStatement ps = DBConnection.getConnection().prepareStatement(sql)) {
            ps.setString(1, task.getTitle());
            ps.setString(2, task.getDescription());
            ps.setTimestamp(3, Timestamp.valueOf(task.getDeadline()));
            ps.setInt(4, task.getMaxMarks());
            ps.setString(5, task.getAttachFilePath());
            ps.setString(6, task.getAttachFileName());
            ps.setInt(7, task.getId());
            ps.setInt(8, task.getFacultyId());
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            System.err.println("[TaskDAO] update error: " + e.getMessage());
        }
        return false;
    }

    // ── SOFT DELETE ──────────────────────────────────────────────────────────
    public boolean softDelete(int taskId, int facultyId) {
        String sql = "UPDATE tasks SET is_active = 0 WHERE id = ? AND faculty_id = ?";
        try (PreparedStatement ps = DBConnection.getConnection().prepareStatement(sql)) {
            ps.setInt(1, taskId);
            ps.setInt(2, facultyId);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            System.err.println("[TaskDAO] softDelete error: " + e.getMessage());
        }
        return false;
    }

    // ── STATS ────────────────────────────────────────────────────────────────
    public int countByFaculty(int facultyId) {
        String sql = "SELECT COUNT(*) FROM tasks WHERE faculty_id = ? AND is_active = 1";
        try (PreparedStatement ps = DBConnection.getConnection().prepareStatement(sql)) {
            ps.setInt(1, facultyId);
            try (ResultSet rs = ps.executeQuery()) { if (rs.next()) {
				return rs.getInt(1);
			} }
        } catch (SQLException e) {
            System.err.println("[TaskDAO] countByFaculty error: " + e.getMessage());
        }
        return 0;
    }

    public int countPendingReview(int facultyId) {
        String sql = """
            SELECT COUNT(*) FROM submissions s
            JOIN tasks t ON s.task_id = t.id
            WHERE t.faculty_id = ? AND s.status IN ('SUBMITTED', 'LATE')
            """;
        try (PreparedStatement ps = DBConnection.getConnection().prepareStatement(sql)) {
            ps.setInt(1, facultyId);
            try (ResultSet rs = ps.executeQuery()) { if (rs.next()) {
				return rs.getInt(1);
			} }
        } catch (SQLException e) {
            System.err.println("[TaskDAO] countPendingReview error: " + e.getMessage());
        }
        return 0;
    }

    public int countReviewed(int facultyId) {
        String sql = """
            SELECT COUNT(*) FROM submissions s
            JOIN tasks t ON s.task_id = t.id
            WHERE t.faculty_id = ?
              AND s.status IN ('REVIEWED','APPROVED','NEEDS_IMPROVEMENT','REJECTED')
            """;
        try (PreparedStatement ps = DBConnection.getConnection().prepareStatement(sql)) {
            ps.setInt(1, facultyId);
            try (ResultSet rs = ps.executeQuery()) { if (rs.next()) {
				return rs.getInt(1);
			} }
        } catch (SQLException e) {
            System.err.println("[TaskDAO] countReviewed error: " + e.getMessage());
        }
        return 0;
    }

    // ── PRIVATE HELPERS ──────────────────────────────────────────────────────
    // BUG FIX: removed rs.getString("assign_type"), getBatchId, getStudentId —
    //          those columns no longer exist on the tasks table.
    private Task mapRow(ResultSet rs, boolean includeStats) throws SQLException {
        Task t = new Task();
        t.setId(rs.getInt("id"));
        t.setTitle(rs.getString("title"));
        t.setDescription(rs.getString("description"));
        t.setFacultyId(rs.getInt("faculty_id"));
        t.setMaxMarks(rs.getInt("max_marks"));
        t.setActive(rs.getBoolean("is_active"));
        t.setAttachFilePath(rs.getString("attach_file_path"));
        t.setAttachFileName(rs.getString("attach_file_name"));

        Timestamp deadline = rs.getTimestamp("deadline");
        if (deadline != null) {
			t.setDeadline(deadline.toLocalDateTime());
		}

        Timestamp createdAt = rs.getTimestamp("created_at");
        if (createdAt != null) {
			t.setCreatedAt(createdAt.toLocalDateTime());
		}

        Timestamp updatedAt = rs.getTimestamp("updated_at");
        if (updatedAt != null) {
			t.setUpdatedAt(updatedAt.toLocalDateTime());
		}

        try { t.setFacultyName(rs.getString("faculty_name")); } catch (SQLException ignored) {}

        if (includeStats) {
            try { t.setTotalAssigned(rs.getInt("total_assigned"));   } catch (SQLException ignored) {}
            try { t.setTotalSubmitted(rs.getInt("total_submitted")); } catch (SQLException ignored) {}
            try { t.setPendingReview(rs.getInt("pending_review"));   } catch (SQLException ignored) {}
        }

        if (t.getDeadline() != null) {
            LocalDateTime now = LocalDateTime.now();
            if (now.isAfter(t.getDeadline())) {
                t.setDeadlineStatus("OVERDUE");
            } else if (now.toLocalDate().equals(t.getDeadline().toLocalDate())) {
                t.setDeadlineStatus("TODAY");
            } else {
                t.setDeadlineStatus("UPCOMING");
            }
        }

        return t;
    }
}