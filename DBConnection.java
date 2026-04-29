package in.ctrlplussubmit.util;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

/**
 * DBConnection — Singleton JDBC Connection Manager
 *
 * Provides a single shared Connection to MySQL.
 * Call DBConnection.getConnection() from any DAO.
 *
 * NOTE: For production, replace with a connection pool (HikariCP).
 *       For this academic project, a singleton is sufficient.
 */
public class DBConnection {

    // -------------------------------------------------------
    // Database credentials — update these before running
    // -------------------------------------------------------
    private static final String DB_URL      = "jdbc:mysql://localhost:3306/ctrl_plus_submit";
    private static final String DB_USER     = "root";          // your MySQL username
    private static final String DB_PASSWORD = "Root@23769"; // your MySQL password
    private static final String DRIVER      = "com.mysql.cj.jdbc.Driver";

    // -------------------------------------------------------
    // Singleton instance
    // -------------------------------------------------------
    private static Connection connection = null;

    // Private constructor — prevents instantiation
    private DBConnection() {}

    /**
     * Returns the singleton Connection.
     * Re-opens the connection automatically if it was closed.
     *
     * @return  active java.sql.Connection
     * @throws  RuntimeException if the driver is missing or connection fails
     */
    public static Connection getConnection() {
        try {
            // Load MySQL JDBC driver
            Class.forName(DRIVER);

            // Create connection if it doesn't exist or was closed
            if (connection == null || connection.isClosed()) {
                connection = DriverManager.getConnection(DB_URL, DB_USER, DB_PASSWORD);
                System.out.println("[DBConnection] New connection established.");
            }

        } catch (ClassNotFoundException e) {
            throw new RuntimeException(
                "[DBConnection] MySQL JDBC Driver not found. " +
                "Make sure mysql-connector-j is in pom.xml.", e);

        } catch (SQLException e) {
            throw new RuntimeException(
                "[DBConnection] Failed to connect to the database. " +
                "Check DB_URL, DB_USER, DB_PASSWORD.", e);
        }

        return connection;
    }

    /**
     * Closes the connection manually.
     * Call this only during application shutdown (ServletContextListener).
     */
    public static void closeConnection() {
        if (connection != null) {
            try {
                connection.close();
                connection = null;
                System.out.println("[DBConnection] Connection closed.");
            } catch (SQLException e) {
                System.err.println("[DBConnection] Error closing connection: " + e.getMessage());
            }
        }
    }
}

