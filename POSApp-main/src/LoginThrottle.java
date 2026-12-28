import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Slows down password guessing against the web login. After MAX_FAILURES
 * consecutive failures for the same username from the same client address,
 * further attempts are refused until LOCKOUT has passed.
 */
public class LoginThrottle
{
    private static final int MAX_FAILURES = 5;
    private static final Duration LOCKOUT = Duration.ofMinutes(1);
    private final Map<String, Attempts> attempts = new ConcurrentHashMap<>();

    /** Returns the seconds left on a lockout, or 0 if the attempt may proceed. */
    public long secondsUntilAllowed(String username, String clientAddress)
    {
        Attempts record = attempts.get(key(username, clientAddress));
        if (record == null || record.lockedUntil == null)
        {
            return 0;
        }

        long seconds = Duration.between(Instant.now(), record.lockedUntil).toSeconds();
        if (seconds <= 0)
        {
            attempts.remove(key(username, clientAddress));
            return 0;
        }
        return seconds;
    }

    public void recordFailure(String username, String clientAddress)
    {
        attempts.compute(key(username, clientAddress), (k, record) -> {
            Attempts updated = record == null ? new Attempts() : record;
            updated.failures++;
            if (updated.failures >= MAX_FAILURES)
            {
                updated.lockedUntil = Instant.now().plus(LOCKOUT);
                updated.failures = 0;
            }
            return updated;
        });
    }

    public void recordSuccess(String username, String clientAddress)
    {
        attempts.remove(key(username, clientAddress));
    }

    private static String key(String username, String clientAddress)
    {
        return username.toLowerCase() + "|" + clientAddress;
    }

    private static final class Attempts
    {
        private int failures;
        private Instant lockedUntil;
    }
}
