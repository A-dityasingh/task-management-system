package in.ctrlplussubmit.dao;


import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;

import in.ctrlplussubmit.model.TaskAssignment;
import in.ctrlplussubmit.util.DBConnection;

/**
 * TaskAssignmentDAO — DAO for `task_assignments` table
 *
 * Key responsibilities:
 *   1. Record the assignment (STUDENT or BATCH) in task_assignments
 *   2. Auto-create submission rows for every affected student
 *      so each student immediately sees the task in their dashboard
 *
 * This two-step write (assignment + submissions) ensures the
 * submissions table always has a row per student per task,
 * starting with status = 'PENDING'.
 */
public class TaskAssignmentDAO {

    // =====================================================
    //  ASSIGN TO STUDENT
    // =====================================================

    /**
     * Assigns a task to a single student and creates their submission row.
     *
     * @param taskId    the task being assigned
     * @param studentId the target student
     * @return          true if assignment and submission row were created
     */
    public boolean assignToStudent(int taskId, int studentId) {
    	Connection conn=null;
        try {
        	conn = DBConnection.getConnection();
            conn.setAutoCommit(false);

            // Step 1: Insert into task_assignments
            String assignSql = """
                INSERT IGNORE INTO task_assignments
                    (task_id, assignment_type, student_id)
                VALUES (?, 'INDIVIDUAL', ?)
                """;
            try (PreparedStatement ps = conn.prepareStatement(assignSql)) {
                ps.setInt(1, taskId);
                ps.setInt(2, studentId);
                ps.executeUpdate();
            }

            // Step 2: Create a PENDING submission row for this student
            createSubmissionRow(conn, taskId, studentId);

            conn.commit();
            return true;

        } catch (SQLException e) {
            System.err.println("[TaskAssignmentDAO] assignToStudent error: " + e.getMessage());
            try { conn.rollback(); } catch (SQLException ex) { /* ignore */ }
        } finally {
            try { conn.setAutoCommit(true); } catch (SQLException ex) { /* ignore */ }
        }
        return false;
    }

    // =====================================================
    //  ASSIGN TO BATCH
    // =====================================================

    /**
     * Assigns a task to an entire batch.
     * Records one task_assignment row (type=BATCH), then expands it by
     * creating individual submission rows for every student in that batch.
     *
     * @param taskId  the task being assigned
     * @param batchId the target batch
     * @return        number of students enrolled (submission rows created)
     */
    public int assignToBatch(int taskId, int batchId) {
        Connection conn = null;
        int count = 0;
        try {
        	conn = DBConnection.getConnection();
            conn.setAutoCommit(false);

            // Step 1: Record the batch assignment
            String assignSql = """
                INSERT IGNORE INTO task_assignments
                    (task_id, assignment_type, batch_id)
                VALUES (?, 'BATCH', ?)
                """;
            try (PreparedStatement ps = conn.prepareStatement(assignSql)) {
                ps.setInt(1, taskId);
                ps.setInt(2, batchId);
                ps.executeUpdate();
            }

            // Step 2: Fetch all students in the batch
            List<Integer> studentIds = getStudentIdsInBatch(conn, batchId);

            // Step 3: Create PENDING submission rows for each student
            for (int studentId : studentIds) {
                createSubmissionRow(conn, taskId, studentId);
                count++;
            }

            conn.commit();

        } catch (SQLException e) {
            System.err.println("[TaskAssignmentDAO] assignToBatch error: " + e.getMessage());
            try { conn.rollback(); } catch (SQLException ex) { /* ignore */ }
            return 0;
        } finally {
            try { conn.setAutoCommit(true); } catch (SQLException ex) { /* ignore */ }
        }
        return count;
    }

    // =====================================================
    //  READ
    // =====================================================

    /**
     * Returns all assignments for a given task (with joined names).
     * Used on the task detail page to show who it's assigned to.
     */
    public List<TaskAssignment> getAssignmentsForTask(int taskId) {
        List<TaskAssignment> list = new ArrayList<>();
        String sql = """
            SELECT ta.*,
                   u.full_name  AS student_name,
                   b.batch_name AS batch_name
            FROM task_assignments ta
            LEFT JOIN users u  ON ta.student_id = u.id
            LEFT JOIN batches b ON ta.batch_id  = b.id
            WHERE ta.task_id = ?
            ORDER BY ta.assigned_at DESC
            """;
        try (PreparedStatement ps = DBConnection.getConnection().prepareStatement(sql)) {
            ps.setInt(1, taskId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    TaskAssignment ta = new TaskAssignment();
                    ta.setId(rs.getInt("id"));
                    ta.setTaskId(rs.getInt("task_id"));
                    ta.setAssignmentType(rs.getString("assignment_type"));
                    ta.setStudentId(rs.getInt("student_id"));
                    ta.setBatchId(rs.getInt("batch_id"));
                    try { ta.setStudentName(rs.getString("student_name")); } catch (SQLException ignored) {}
                    try { ta.setBatchName(rs.getString("batch_name"));     } catch (SQLException ignored) {}
                    Timestamp assignedAt = rs.getTimestamp("assigned_at");
                    if (assignedAt != null) {
						ta.setAssignedAt(assignedAt.toLocalDateTime());
					}
                    list.add(ta);
                }
            }
        } catch (SQLException e) {
            System.err.println("[TaskAssignmentDAO] getAssignmentsForTask error: " + e.getMessage());
        }
        return list;
    }

    /**
     * Checks whether a task has already been assigned to a student
     * (either directly or via a batch they belong to).
     */
    public boolean isAlreadyAssigned(int taskId, int studentId) {
        String sql = """
            SELECT COUNT(*) FROM task_assignments ta
            WHERE ta.task_id = ?
              AND (
                (ta.assignment_type = 'INDIVIDUAL' AND ta.student_id = ?)
                OR
                (ta.assignment_type = 'BATCH' AND ta.batch_id IN (
                    SELECT batch_id FROM batch_students WHERE student_id = ?
                ))
              )
            """;
        try (PreparedStatement ps = DBConnection.getConnection().prepareStatement(sql)) {
            ps.setInt(1, taskId);
            ps.setInt(2, studentId);
            ps.setInt(3, studentId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
					return rs.getInt(1) > 0;
				}
            }
        } catch (SQLException e) {
            System.err.println("[TaskAssignmentDAO] isAlreadyAssigned error: " + e.getMessage());
        }
        return false;
    }

    // =====================================================
    //  PRIVATE HELPERS
    // =====================================================

    /**
     * Creates a PENDING submission row for a student+task pair.
     * Uses INSERT IGNORE to safely handle duplicates (idempotent).
     */
    private void createSubmissionRow(Connection conn,
                                     int taskId, int studentId) throws SQLException {
        String sql = """
            INSERT IGNORE INTO submissions
                (task_id, student_id, status)
            VALUES (?, ?, 'PENDING')
            """;
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, taskId);
            ps.setInt(2, studentId);
            ps.executeUpdate();
        }
    }

    /**
     * Returns all student IDs enrolled in a batch.
     * Used during batch assignment expansion.
     */
    private List<Integer> getStudentIdsInBatch(Connection conn,
                                                int batchId) throws SQLException {
        List<Integer> ids = new ArrayList<>();
        String sql = "SELECT student_id FROM batch_students WHERE batch_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, batchId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
					ids.add(rs.getInt("student_id"));
				}
            }
        }
        return ids;
    }
}

