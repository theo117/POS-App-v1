import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** PasswordUtils, LoginThrottle and WebSessionManager. */
class SecurityUtilsTest
{
    @Test
    void hashedPasswordVerifiesAndWrongPasswordDoesNot()
    {
        String hash = PasswordUtils.hashPassword("correct horse");
        assertTrue(hash.startsWith("pbkdf2$"));
        assertTrue(PasswordUtils.verifyPassword("correct horse", hash));
        assertFalse(PasswordUtils.verifyPassword("Correct horse", hash));
        assertFalse(PasswordUtils.verifyPassword(null, hash));
        assertFalse(PasswordUtils.isLegacyHash(hash));
    }

    @Test
    void hashesAreSaltedSoTheSamePasswordHashesDifferently()
    {
        assertNotEquals(PasswordUtils.hashPassword("secret1"), PasswordUtils.hashPassword("secret1"));
    }

    @Test
    void legacyPlainAndSha256PasswordsStillVerify()
    {
        // SHA-256 of "admin123"
        String sha = "240be518fabd2724ddb6f04eeb1da5967448d7e831c08c8fa822809f74c720a9";
        assertTrue(PasswordUtils.verifyPassword("admin123", sha));
        assertTrue(PasswordUtils.verifyPassword("plain", "plain"));
        assertTrue(PasswordUtils.isLegacyHash(sha));
    }

    @Test
    void malformedStoredHashIsRejectedNotThrown()
    {
        assertFalse(PasswordUtils.verifyPassword("x", "pbkdf2$notanumber$abc$def"));
        assertFalse(PasswordUtils.verifyPassword("x", "pbkdf2$only$three"));
    }

    @Test
    void throttleLocksAfterFiveFailures()
    {
        LoginThrottle throttle = new LoginThrottle();
        for (int attempt = 0; attempt < 4; attempt++)
        {
            throttle.recordFailure("admin", "10.0.0.5");
            assertEquals(0, throttle.secondsUntilAllowed("admin", "10.0.0.5"));
        }
        throttle.recordFailure("admin", "10.0.0.5");
        assertTrue(throttle.secondsUntilAllowed("admin", "10.0.0.5") > 0);
    }

    @Test
    void throttleIsPerUsernameAndAddressAndIgnoresCase()
    {
        LoginThrottle throttle = new LoginThrottle();
        for (int attempt = 0; attempt < 5; attempt++)
        {
            throttle.recordFailure("Admin", "10.0.0.5");
        }
        assertTrue(throttle.secondsUntilAllowed("admin", "10.0.0.5") > 0);
        assertEquals(0, throttle.secondsUntilAllowed("admin", "10.0.0.6"));
        assertEquals(0, throttle.secondsUntilAllowed("cashier", "10.0.0.5"));
    }

    @Test
    void successfulLoginResetsTheFailureCount()
    {
        LoginThrottle throttle = new LoginThrottle();
        for (int attempt = 0; attempt < 4; attempt++)
        {
            throttle.recordFailure("admin", "ip");
        }
        throttle.recordSuccess("admin", "ip");
        for (int attempt = 0; attempt < 4; attempt++)
        {
            throttle.recordFailure("admin", "ip");
        }
        assertEquals(0, throttle.secondsUntilAllowed("admin", "ip"));
    }

    @Test
    void sessionsCanBeCreatedLookedUpAndRemoved()
    {
        WebSessionManager sessions = new WebSessionManager();
        UserAccount user = new UserAccount(7, "cashier", "CASHIER", true, false);
        String token = sessions.createSession(user);

        assertNotNull(token);
        assertEquals(7, sessions.getUser(token).getId());
        assertNull(sessions.getUser("not-a-token"));
        assertNull(sessions.getUser(""));
        assertNull(sessions.getUser(null));

        sessions.removeSession(token);
        assertNull(sessions.getUser(token));
    }
}
