import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.sql.SQLException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class UserRepositoryTest
{
    @TempDir
    Path tempDir;
    private TestDatabase db;

    @BeforeEach
    void setUp() throws SQLException
    {
        db = new TestDatabase(tempDir);
    }

    @Test
    void seededAccountsMustChangeTheirPassword() throws SQLException
    {
        UserAccount admin = db.users.authenticate("admin", "admin123");
        assertNotNull(admin);
        assertTrue(admin.isAdmin());
        assertTrue(admin.mustChangePassword());

        UserAccount cashier = db.users.authenticate("cashier", "cashier123");
        assertFalse(cashier.isAdmin());
        assertTrue(cashier.mustChangePassword());
    }

    @Test
    void wrongPasswordOrUnknownUserFails() throws SQLException
    {
        assertNull(db.users.authenticate("admin", "wrong"));
        assertNull(db.users.authenticate("nobody", "admin123"));
    }

    @Test
    void forcedPasswordChangeReplacesPasswordAndClearsFlag() throws SQLException
    {
        UserAccount admin = db.users.authenticate("admin", "admin123");
        db.users.forcePasswordChange(admin.getId(), "BetterPass1");

        assertNull(db.users.authenticate("admin", "admin123"));
        UserAccount updated = db.users.authenticate("admin", "BetterPass1");
        assertFalse(updated.mustChangePassword());
    }

    @Test
    void shortPasswordsAreRejected() throws SQLException
    {
        UserAccount admin = db.users.authenticate("admin", "admin123");
        assertThrows(SQLException.class, () -> db.users.forcePasswordChange(admin.getId(), "12345"));
        assertThrows(SQLException.class, () -> db.users.createUser("newbie", "short", "CASHIER"));
    }

    @Test
    void onlyAdminAndCashierRolesAreAllowed()
    {
        assertThrows(SQLException.class, () -> db.users.createUser("boss", "password1", "OWNER"));
    }

    @Test
    void findByIdReflectsRoleAndActiveChanges() throws SQLException
    {
        db.users.createUser("temp", "password1", "ADMIN");
        UserAccount temp = db.users.authenticate("temp", "password1");

        db.users.updateUser(temp.getId(), "temp", null, "CASHIER", false);
        UserAccount reloaded = db.users.findById(temp.getId());
        assertEquals("CASHIER", reloaded.getRole());
        assertFalse(reloaded.isActive());
        assertNull(db.users.findById(99999));
    }

    @Test
    void legacySha256HashIsUpgradedOnLogin() throws SQLException
    {
        // SHA-256 of "admin123"
        db.execute("UPDATE users SET password = ? WHERE username = 'admin'",
            "240be518fabd2724ddb6f04eeb1da5967448d7e831c08c8fa822809f74c720a9");

        assertNotNull(db.users.authenticate("admin", "admin123"));
        // After the upgrade the same password must still work (now against the PBKDF2 hash).
        assertNotNull(db.users.authenticate("admin", "admin123"));
    }
}
