package in.ctrlplussubmit.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

import in.ctrlplussubmit.util.DBConnection;

public class SubmissionHistoryDAO {
	public static int count(String sql) throws SQLException {
		Connection conn = DBConnection.getConnection();
        try (PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            if (rs.next()) {
				return rs.getInt(1);
			}
            return 0;
        }
    }
}
