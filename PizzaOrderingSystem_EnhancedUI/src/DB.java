import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.TimeZone;

public final class DB {
    private DB() {}

    // Update these values to match your local MySQL installation.
    public static final String URL = "jdbc:mysql://localhost:3306/?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone="
        + TimeZone.getDefault().getID();
    public static final String USER = "root";
    public static final String PASSWORD = "Kamalesh@027";

    private static volatile boolean schemaReady = false;

    public static Connection getConnection() throws SQLException {
        Connection con = DriverManager.getConnection(URL, USER, PASSWORD);
        if (!schemaReady) {
            ensureSchema(con);
        }
        return con;
    }

    /**
     * Idempotently ensures both databases, all tables, and upgraded columns
     * exist so the apps work cleanly on both fresh and existing MySQL setups.
     */
    public static synchronized void ensureSchema(Connection con) throws SQLException {
        if (schemaReady) return;
        try (Statement st = con.createStatement()) {
            st.executeUpdate("CREATE DATABASE IF NOT EXISTS pizza_customer_db");
            st.executeUpdate("CREATE DATABASE IF NOT EXISTS pizza_kitchen_db");

            st.executeUpdate(
                "CREATE TABLE IF NOT EXISTS pizza_customer_db.customer_orders (" +
                "order_id BIGINT PRIMARY KEY AUTO_INCREMENT," +
                "customer_name VARCHAR(100) NOT NULL," +
                "phone VARCHAR(15) NOT NULL," +
                "delivery_address TEXT NOT NULL," +
                "created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP," +
                "INDEX idx_customer_phone (phone))"
            );

            st.executeUpdate(
                "CREATE TABLE IF NOT EXISTS pizza_kitchen_db.kitchen_orders (" +
                "order_id BIGINT PRIMARY KEY," +
                "pizza_name VARCHAR(100) NOT NULL," +
                "pizza_description VARCHAR(255)," +
                "quantity INT NOT NULL," +
                "base_price DECIMAL(10,2) NOT NULL," +
                "toppings_total DECIMAL(10,2) NOT NULL DEFAULT 0," +
                "discount_amount DECIMAL(10,2) NOT NULL DEFAULT 0," +
                "gst_amount DECIMAL(10,2) NOT NULL DEFAULT 0," +
                "promo_code VARCHAR(32) NULL," +
                "total DECIMAL(10,2) NOT NULL," +
                "status ENUM('PENDING','ACCEPTED','PREPARING','READY','COMPLETED','DECLINED') NOT NULL DEFAULT 'PENDING'," +
                "accepted BOOLEAN NOT NULL DEFAULT FALSE," +
                "declined BOOLEAN NOT NULL DEFAULT FALSE," +
                "created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP," +
                "updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP," +
                "CONSTRAINT chk_kitchen_decision CHECK (NOT (accepted = TRUE AND declined = TRUE)))"
            );

            st.executeUpdate(
                "CREATE TABLE IF NOT EXISTS pizza_kitchen_db.kitchen_order_items (" +
                "item_id BIGINT PRIMARY KEY AUTO_INCREMENT," +
                "order_id BIGINT NOT NULL," +
                "pizza_name VARCHAR(100) NOT NULL," +
                "size_name VARCHAR(30) NOT NULL DEFAULT 'Regular'," +
                "crust_name VARCHAR(40) NOT NULL DEFAULT 'Classic Hand-Tossed'," +
                "quantity INT NOT NULL DEFAULT 1," +
                "unit_base_price DECIMAL(10,2) NOT NULL," +
                "unit_toppings_price DECIMAL(10,2) NOT NULL DEFAULT 0," +
                "line_total DECIMAL(10,2) NOT NULL," +
                "toppings_summary VARCHAR(255) NOT NULL DEFAULT ''," +
                "CONSTRAINT fk_kitchen_items_order FOREIGN KEY (order_id) " +
                "REFERENCES pizza_kitchen_db.kitchen_orders(order_id) ON DELETE CASCADE)"
            );

            st.executeUpdate(
                "CREATE TABLE IF NOT EXISTS pizza_kitchen_db.kitchen_order_toppings (" +
                "id BIGINT PRIMARY KEY AUTO_INCREMENT," +
                "order_id BIGINT NOT NULL," +
                "item_id BIGINT NULL," +
                "topping_name VARCHAR(100) NOT NULL," +
                "topping_price DECIMAL(10,2) NOT NULL DEFAULT 0," +
                "CONSTRAINT fk_kitchen_toppings_order FOREIGN KEY (order_id) " +
                "REFERENCES pizza_kitchen_db.kitchen_orders(order_id) ON DELETE CASCADE)"
            );

            addColumnIfMissing(con, "pizza_kitchen_db", "kitchen_order_toppings", "item_id", "BIGINT NULL");
            addColumnIfMissing(con, "pizza_kitchen_db", "kitchen_order_toppings", "topping_price", "DECIMAL(10,2) NOT NULL DEFAULT 0");

            addColumnIfMissing(con, "pizza_kitchen_db", "kitchen_orders", "discount_amount", "DECIMAL(10,2) NOT NULL DEFAULT 0");
            addColumnIfMissing(con, "pizza_kitchen_db", "kitchen_orders", "gst_amount", "DECIMAL(10,2) NOT NULL DEFAULT 0");
            addColumnIfMissing(con, "pizza_kitchen_db", "kitchen_orders", "promo_code", "VARCHAR(32) NULL");
            boolean addedStatus = addColumnIfMissing(
                con, "pizza_kitchen_db", "kitchen_orders", "status",
                "ENUM('PENDING','ACCEPTED','PREPARING','READY','COMPLETED','DECLINED') NOT NULL DEFAULT 'PENDING'"
            );
            addColumnIfMissing(
                con, "pizza_kitchen_db", "kitchen_orders", "updated_at",
                "TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP"
            );

            if (addedStatus) {
                st.executeUpdate(
                    "UPDATE pizza_kitchen_db.kitchen_orders " +
                    "SET status = CASE WHEN accepted = TRUE THEN 'ACCEPTED' WHEN declined = TRUE THEN 'DECLINED' ELSE 'PENDING' END " +
                    "WHERE order_id > 0"
                );
            }
        }
        schemaReady = true;
    }

    private static boolean addColumnIfMissing(Connection con, String schema, String table, String column, String definition)
            throws SQLException {
        String checkSql = "SELECT COUNT(*) FROM information_schema.COLUMNS " +
                          "WHERE TABLE_SCHEMA=? AND TABLE_NAME=? AND COLUMN_NAME=?";
        try (PreparedStatement ps = con.prepareStatement(checkSql)) {
            ps.setString(1, schema);
            ps.setString(2, table);
            ps.setString(3, column);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next() && rs.getInt(1) > 0) {
                    return false;
                }
            }
        }
        try (Statement st = con.createStatement()) {
            st.executeUpdate("ALTER TABLE " + schema + "." + table + " ADD COLUMN " + column + " " + definition);
        }
        return true;
    }
}
