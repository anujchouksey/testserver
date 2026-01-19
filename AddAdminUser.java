
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import org.traccar.helper.Hashing;

public class AddAdminUser {
    public static void main(String[] args) throws Exception {
        String url = "jdbc:h2:./target/database";
        String user = "sa";
        String pass = "";

        String email = "admin";
        String password = "admin";
        String name = "Administrator";

        System.out.println("Generating credentials...");
        Hashing.HashingResult credentials = Hashing.createHash(password);

        System.out.println("Connecting to database: " + url);
        try (Connection conn = DriverManager.getConnection(url, user, pass)) {
            String sql = "INSERT INTO tc_users (name, email, hashedpassword, salt, administrator, readonly, disabled, minspeed, maxspeed, limitcommands, fixedemail, devicereadonly) "
                    +
                    "VALUES (?, ?, ?, ?, ?, ?, ?, 0, 0, 0, 0, 0)";

            // Note: H2 default schema might differ, but usually it works.
            // Also checking columns from changelog.
            // columns: name, email, hashedpassword, salt, readonly, administrator, map,
            // latitude, longitude, zoom, ...

            // Simplified insert with essential columns
            String insertSql = "INSERT INTO tc_users (name, email, hashedpassword, salt, administrator, readonly, disabled) VALUES (?, ?, ?, ?, ?, ?, ?)";

            try (PreparedStatement stmt = conn.prepareStatement(insertSql)) {
                stmt.setString(1, name);
                stmt.setString(2, email);
                stmt.setString(3, credentials.getHash());
                stmt.setString(4, credentials.getSalt());
                stmt.setBoolean(5, true); // administrator
                stmt.setBoolean(6, false); // readonly
                stmt.setBoolean(7, false); // disabled

                int rows = stmt.executeUpdate();
                System.out.println("Inserted " + rows + " row(s).");
            }
        }
    }
}
