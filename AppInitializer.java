//package in.ctrlplussubmit.util;
//
//import jakarta.servlet.ServletContext;
//import jakarta.servlet.ServletContextEvent;
//import jakarta.servlet.ServletContextListener;
//
//public class AppInitializer implements ServletContextListener {
//
//	@Override
//	public void contextDestroyed(ServletContextEvent sce) {
//
//		try {
//			DBConnection.closeConnection();
//			System.out.println("Connection closed successfully!");
//		}catch(Exception ex) {
//			ex.printStackTrace();
//		}
//
//	}
//
//	@Override
//	public void contextInitialized(ServletContextEvent sce) {
//		ServletContext sc = sce.getServletContext();
//		String url = sc.getInitParameter("url");
//		String username = sc.getInitParameter("username");
//		String password = sc.getInitParameter("password");
//		try {
//			DBConnection.openConnection(url, username, password);
//			System.out.println("Connection opened successfully!");
//		}catch(Exception ex) {
//			ex.printStackTrace();
//		}
//	}
//
//}
