package in.ctrlplussubmit.dao;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import in.ctrlplussubmit.model.Submission;
import in.ctrlplussubmit.util.DBConnection;

/**
 * SubmissionDAO — Data Access Object for the `submissions` table
 *
 * Operations used by Faculty:
 *   - findByTask()        : all submissions for a specific task
 *   - findByFaculty()     : all submissions across all of faculty's tasks
 *   - review()            : set marks, remarks, status
 *
 * Operations used by Student:
 *   - findByStudent()     : student's own submission history
 *   - findByTaskAndStudent: one submission for a specific task
 *   - submit()            : upload file and mark as submitted
 *   - resubmit()          : replace file before deadline
 */
public class SubmissionDAO {

    // =====================================================
    //  READ — Faculty views
    // =====================================================

    /**
     * Returns all submissions for a specific task, with student info joined.
     * Used on the submissions review page filtered by task.
     */
    public List<Submission> findByTask(int taskId) {
        List<Submission> list = new ArrayList<>();
        String sql = """
            SELECT s.*,
                   u.full_name  AS student_name,
                   u.email      AS student_email,
                   t.title      AS task_title,
                   t.deadline   AS task_deadline,
                   t.max_marks  AS max_marks
            FROM submissions s
            JOIN users u ON s.student_id = u.id
            JOIN tasks t ON s.task_id    = t.id
            WHERE s.task_id = ?
            ORDER BY s.submitted_at DESC, u.full_name ASC
            """;
        try (PreparedStatement ps = DBConnection.getConnection().prepareStatement(sql)) {
            ps.setInt(1, taskId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
					list.add(mapRow(rs));
				}
            }
        } catch (SQLException e) {
            System.err.println("[SubmissionDAO] findByTask error: " + e.getMessage());
        }
        return list;
    }

    /**
     * Returns ALL submissions for all tasks owned by a faculty member.
     * Optionally filtered by status.
     *
     * @param facultyId   the faculty's user ID
     * @param statusFilter e.g. "SUBMITTED" to show only pending reviews — null for all
     */
    public List<Submission> findByFaculty(int facultyId, String statusFilter) {
        List<Submission> list = new ArrayList<>();
        String sql = """
            SELECT s.*,
                   u.full_name  AS student_name,
                   u.email      AS student_email,
                   t.title      AS task_title,
                   t.deadline   AS task_deadline,
                   t.max_marks  AS max_marks
            FROM submissions s
            JOIN users u ON s.student_id = u.id
            JOIN tasks t ON s.task_id    = t.id
            WHERE t.faculty_id = ?
            """ + (statusFilter != null ? " AND s.status = ?" : "") + """

            ORDER BY s.submitted_at DESC
            """;
        try (PreparedStatement ps = DBConnection.getConnection().prepareStatement(sql)) {
            ps.setInt(1, facultyId);
            if (statusFilter != null) {
				ps.setString(2, statusFilter);
			}
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
					list.add(mapRow(rs));
				}
            }
        } catch (SQLException e) {
            System.err.println("[SubmissionDAO] findByFaculty error: " + e.getMessage());
        }
        return list;
    }

    // =====================================================
    //  READ — Student views
    // =====================================================

    /**
     * Returns all of a student's submissions with task info joined.
     */
    public List<Submission> findByStudent(int studentId) {
        List<Submission> list = new ArrayList<>();
        String sql = """
            SELECT s.*,
                   u.full_name AS student_name,
                   u.email     AS student_email,
                   t.title     AS task_title,
                   t.deadline  AS task_deadline,
                   t.max_marks AS max_marks
            FROM submissions s
            JOIN users u ON s.student_id = u.id
            JOIN tasks t ON s.task_id    = t.id
            WHERE s.student_id = ?
            ORDER BY s.updated_at DESC
            """;
        try (PreparedStatement ps = DBConnection.getConnection().prepareStatement(sql)) {
            ps.setInt(1, studentId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
					list.add(mapRow(rs));
				}
            }
        } catch (SQLException e) {
            System.err.println("[SubmissionDAO] findByStudent error: " + e.getMessage());
        }
        return list;
    }

    /**
     * Returns the single submission row for a specific student + task.
     * Returns null if the student is not assigned this task.
     */
    public Submission findByTaskAndStudent(int taskId, int studentId) {
        String sql = """
            SELECT s.*,
                   u.full_name AS student_name,
                   u.email     AS student_email,
                   t.title     AS task_title,
                   t.deadline  AS task_deadline,
                   t.max_marks AS max_marks
            FROM submissions s
            JOIN users u ON s.student_id = u.id
            JOIN tasks t ON s.task_id    = t.id
            WHERE s.task_id = ? AND s.student_id = ?
            LIMIT 1
            """;
        try (PreparedStatement ps = DBConnection.getConnection().prepareStatement(sql)) {
            ps.setInt(1, taskId);
            ps.setInt(2, studentId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
					return mapRow(rs);
				}
            }
        } catch (SQLException e) {
            System.err.println("[SubmissionDAO] findByTaskAndStudent error: " + e.getMessage());
        }
        return null;
    }

    // =====================================================
    //  STUDENT SUBMIT / RESUBMIT
    // =====================================================

    /**
     * Records a student's submission: sets file info, comments, status, and timestamp.
     * If submission is after the task deadline → status = 'LATE'.
     *
     * @param submission  Submission object with taskId, studentId, filePath,
     *                    fileName, fileType, fileSizeKB, comments set
     * @param taskDeadline  the task's deadline to determine LATE status
     */
    public boolean submit(Submission submission, LocalDateTime taskDeadline) {
        boolean isLate = LocalDateTime.now().isAfter(taskDeadline);
        String status  = isLate ? "LATE" : "SUBMITTED";

        String sql = """
            UPDATE submissions
            SET file_path       = ?,
                file_name       = ?,
                file_size_kb    = ?,
                file_type       = ?,
                comments        = ?,
                status          = ?,
                submitted_at    = NOW()
            WHERE task_id = ? AND student_id = ?
            """;
        try (PreparedStatement ps = DBConnection.getConnection().prepareStatement(sql)) {
            ps.setString(1, submission.getFilePath());
            ps.setString(2, submission.getFileName());
            ps.setInt(3, submission.getFileSizeKB());
            ps.setString(4, submission.getFileType());
            ps.setString(5, submission.getComments());
            ps.setString(6, status);
            ps.setInt(7, submission.getTaskId());
            ps.setInt(8, submission.getStudentId());
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            System.err.println("[SubmissionDAO] submit error: " + e.getMessage());
        }
        return false;
    }

    /**
     * Resubmits a file — replaces the existing file info and increments resubmit_count.
     * Status reverts to SUBMITTED (or LATE if past deadline).
     */
    public boolean resubmit(Submission submission, LocalDateTime taskDeadline) {
        boolean isLate = LocalDateTime.now().isAfter(taskDeadline);
        String status  = isLate ? "LATE" : "SUBMITTED";

        String sql = """
            UPDATE submissions
            SET file_path       = ?,
                file_name       = ?,
                file_size_kb    = ?,
                file_type       = ?,
                comments        = ?,
                status          = ?,
                submitted_at    = NOW(),
                resubmit_count  = resubmit_count + 1,
                marks           = NULL,
                faculty_remarks = NULL,
                reviewed_at     = NULL,
                reviewed_by     = NULL
            WHERE task_id = ? AND student_id = ?
            """;
        try (PreparedStatement ps = DBConnection.getConnection().prepareStatement(sql)) {
            ps.setString(1, submission.getFilePath());
            ps.setString(2, submission.getFileName());
            ps.setInt(3, submission.getFileSizeKB());
            ps.setString(4, submission.getFileType());
            ps.setString(5, submission.getComments());
            ps.setString(6, status);
            ps.setInt(7, submission.getTaskId());
            ps.setInt(8, submission.getStudentId());
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            System.err.println("[SubmissionDAO] resubmit error: " + e.getMessage());
        }
        return false;
    }

    // =====================================================
    //  FACULTY REVIEW
    // =====================================================

    /**
     * Records the faculty's review: marks, remarks, and new status.
     * Status must be one of: APPROVED | NEEDS_IMPROVEMENT | REJECTED | REVIEWED
     *
     * @param submissionId  the submission being reviewed
     * @param marks         score (0 to maxMarks)
     * @param remarks       faculty feedback text
     * @param newStatus     the review outcome status
     * @param reviewerId    the faculty's user ID
     */
    public boolean review(int submissionId, Integer marks, String remarks,
                          String newStatus, int reviewerId) {

        // Validate status
        List<String> validStatuses = List.of(
            "REVIEWED", "APPROVED", "NEEDS_IMPROVEMENT", "REJECTED");
        if (!validStatuses.contains(newStatus)) {
            System.err.println("[SubmissionDAO] Invalid review status: " + newStatus);
            return false;
        }

        String sql = """
            UPDATE submissions
            SET marks           = ?,
                faculty_remarks = ?,
                status          = ?,
                reviewed_by     = ?,
                reviewed_at     = NOW()
            WHERE id = ?
            """;
        try (PreparedStatement ps = DBConnection.getConnection().prepareStatement(sql)) {
            if (marks != null) {
				ps.setInt(1, marks);
			} else {
				ps.setNull(1, Types.INTEGER);
			}
            ps.setString(2, remarks);
            ps.setString(3, newStatus);
            ps.setInt(4, reviewerId);
            ps.setInt(5, submissionId);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            System.err.println("[SubmissionDAO] review error: " + e.getMessage());
        }
        return false;
    }

    // =====================================================
    //  PRIVATE HELPERS
    // =====================================================

    private Submission mapRow(ResultSet rs) throws SQLException {
        Submission s = new Submission();
        s.setId(rs.getInt("id"));
        s.setTaskId(rs.getInt("task_id"));
        s.setStudentId(rs.getInt("student_id"));
        s.setFilePath(rs.getString("file_path"));
        s.setFileName(rs.getString("file_name"));
        s.setFileSizeKB(rs.getInt("file_size_kb"));
        s.setFileType(rs.getString("file_type"));
        s.setComments(rs.getString("comments"));
        s.setStatus(rs.getString("status"));
        s.setResubmitCount(rs.getInt("resubmit_count"));
        s.setReviewedBy(rs.getInt("reviewed_by"));

        // Nullable Integer marks
        int marks = rs.getInt("marks");
        if (!rs.wasNull()) {
			s.setMarks(marks);
		}

        s.setFacultyRemarks(rs.getString("faculty_remarks"));

        Timestamp submittedAt = rs.getTimestamp("submitted_at");
        if (submittedAt != null) {
			s.setSubmittedAt(submittedAt.toLocalDateTime());
		}

        Timestamp reviewedAt = rs.getTimestamp("reviewed_at");
        if (reviewedAt != null) {
			s.setReviewedAt(reviewedAt.toLocalDateTime());
		}

        Timestamp createdAt = rs.getTimestamp("created_at");
        if (createdAt != null) {
			s.setCreatedAt(createdAt.toLocalDateTime());
		}

        Timestamp updatedAt = rs.getTimestamp("updated_at");
        if (updatedAt != null) {
			s.setUpdatedAt(updatedAt.toLocalDateTime());
		}

        // Joined fields — safe get
        try { s.setStudentName(rs.getString("student_name")); } catch (SQLException ignored) {}
        try { s.setStudentEmail(rs.getString("student_email")); } catch (SQLException ignored) {}
        try { s.setTaskTitle(rs.getString("task_title")); } catch (SQLException ignored) {}
        try { s.setMaxMarks(rs.getInt("max_marks")); } catch (SQLException ignored) {}
        try {
            Timestamp taskDeadline = rs.getTimestamp("task_deadline");
            if (taskDeadline != null) {
				s.setTaskDeadline(taskDeadline.toLocalDateTime());
			}
        } catch (SQLException ignored) {}

        return s;
    }
}
