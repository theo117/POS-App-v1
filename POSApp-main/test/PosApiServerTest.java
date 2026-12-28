import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Exercises the web API over real HTTP against a temporary database. */
class PosApiServerTest
{
    private static final Pattern TOKEN = Pattern.compile("\"token\"\\s*:\\s*\"([^\"]+)\"");

    @TempDir
    Path tempDir;
    private TestDatabase db;
    private PosApiServer server;
    private String baseUrl;
    private final HttpClient http = HttpClient.newHttpClient();

    @BeforeEach
    void startServer() throws Exception
    {
        db = new TestDatabase(tempDir);
        int port;
        try (ServerSocket socket = new ServerSocket(0))
        {
            port = socket.getLocalPort();
        }
        server = new PosApiServer(port, db.databaseManager, db.products, db.inventory, db.sales, db.users, new WebSessionManager());
        server.start();
        baseUrl = "http://localhost:" + port;
    }

    @AfterEach
    void stopServer()
    {
        server.stop();
    }

    // ---- helpers -------------------------------------------------------

    private HttpResponse<String> get(String path, String token) throws IOException, InterruptedException
    {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(baseUrl + path)).GET();
        if (token != null)
        {
            request.header("X-Session-Token", token);
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> post(String path, String token, String... keyValues) throws IOException, InterruptedException
    {
        StringBuilder form = new StringBuilder();
        for (int index = 0; index < keyValues.length; index += 2)
        {
            if (form.length() > 0)
            {
                form.append('&');
            }
            form.append(URLEncoder.encode(keyValues[index], StandardCharsets.UTF_8))
                .append('=')
                .append(URLEncoder.encode(keyValues[index + 1], StandardCharsets.UTF_8));
        }
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(baseUrl + path))
            .header("Content-Type", "application/x-www-form-urlencoded")
            .POST(HttpRequest.BodyPublishers.ofString(form.toString()));
        if (token != null)
        {
            request.header("X-Session-Token", token);
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    /** Logs in a seeded account, completing the forced password change. */
    private String login(String username, String seededPassword) throws Exception
    {
        HttpResponse<String> response = post("/api/auth/login", null,
            "username", username, "password", seededPassword, "newPassword", username + "-NewPass1");
        assertEquals(200, response.statusCode(), response.body());
        Matcher matcher = TOKEN.matcher(response.body());
        assertTrue(matcher.find(), response.body());
        return matcher.group(1);
    }

    // ---- tests ---------------------------------------------------------

    @Test
    void healthIsPublicAndDoesNotLeakPaths() throws Exception
    {
        HttpResponse<String> response = get("/api/health", null);
        assertEquals(200, response.statusCode());
        assertFalse(response.body().contains("databasePath"));
        assertEquals("nosniff", response.headers().firstValue("X-Content-Type-Options").orElse(""));
        assertEquals("DENY", response.headers().firstValue("X-Frame-Options").orElse(""));
    }

    @Test
    void firstLoginRequiresPasswordChange() throws Exception
    {
        HttpResponse<String> response = post("/api/auth/login", null, "username", "admin", "password", "admin123");
        assertEquals(200, response.statusCode());
        assertTrue(response.body().contains("\"mustChangePassword\":true"));
        assertFalse(response.body().contains("token"));
    }

    @Test
    void protectedEndpointsNeedASession() throws Exception
    {
        assertEquals(401, get("/api/dashboard", null).statusCode());
        assertEquals(401, get("/api/dashboard", "made-up-token").statusCode());
        assertEquals(401, post("/api/sales", null, "items", "1:1").statusCode());
    }

    @Test
    void cashierCannotUseAdminEndpoints() throws Exception
    {
        String cashier = login("cashier", "cashier123");
        assertEquals(200, get("/api/dashboard", cashier).statusCode());
        assertEquals(403, get("/api/admin/products", cashier).statusCode());
        assertEquals(403, post("/api/sales/refund", cashier, "saleId", "1").statusCode());
        assertEquals(403, post("/api/admin/inventory/adjust", cashier, "productId", "1", "quantityDelta", "5").statusCode());
    }

    @Test
    void cashSaleReturnsChangeAndReducesStock() throws Exception
    {
        String cashier = login("cashier", "cashier123");
        HttpResponse<String> response = post("/api/sales", cashier,
            "items", "1:2", "paymentMethod", "Cash", "cashAmount", "50");
        assertEquals(200, response.statusCode(), response.body());
        assertTrue(response.body().contains("\"total\":\"28.75\""), response.body());
        assertTrue(response.body().contains("\"changeAmount\":\"21.25\""), response.body());
        assertEquals(48, db.stockOf(1));
    }

    @Test
    void cashBelowTotalIsRejected() throws Exception
    {
        String cashier = login("cashier", "cashier123");
        HttpResponse<String> response = post("/api/sales", cashier,
            "items", "1:2", "paymentMethod", "Cash", "cashAmount", "10");
        assertEquals(400, response.statusCode());
        assertEquals(50, db.stockOf(1));
    }

    @Test
    void unknownPaymentMethodIsRejected() throws Exception
    {
        // Regression: arbitrary text here was stored and later rendered as HTML for admins.
        String cashier = login("cashier", "cashier123");
        HttpResponse<String> response = post("/api/sales", cashier,
            "items", "1:1", "paymentMethod", "<img src=x onerror=alert(1)>");
        assertEquals(400, response.statusCode());
        assertTrue(db.sales.findRecentSales(1).isEmpty());
    }

    @Test
    void repeatedProductLinesAreMergedBeforeTheStockCheck() throws Exception
    {
        db.setStock(1, 4);
        String cashier = login("cashier", "cashier123");
        HttpResponse<String> response = post("/api/sales", cashier, "items", "1:3,1:3", "paymentMethod", "Visa Card");
        assertTrue(response.statusCode() >= 400, response.body());
        assertEquals(4, db.stockOf(1));
    }

    @Test
    void absurdQuantitiesAndMalformedItemsAreRejected() throws Exception
    {
        String cashier = login("cashier", "cashier123");
        assertEquals(400, post("/api/sales", cashier, "items", "1:2000000000", "paymentMethod", "Visa Card").statusCode());
        assertEquals(400, post("/api/sales", cashier, "items", "abc", "paymentMethod", "Visa Card").statusCode());
        assertEquals(400, post("/api/sales", cashier, "items", "1:x", "paymentMethod", "Visa Card").statusCode());
        assertEquals(400, post("/api/sales", cashier, "items", "1:-1", "paymentMethod", "Visa Card").statusCode());
    }

    @Test
    void adminCanRefundASale() throws Exception
    {
        String admin = login("admin", "admin123");
        post("/api/sales", admin, "items", "2:1", "paymentMethod", "Master Card");
        int saleId = db.sales.findRecentSales(1).get(0).getId();

        HttpResponse<String> response = post("/api/sales/refund", admin, "saleId", String.valueOf(saleId));
        assertEquals(200, response.statusCode(), response.body());
        assertEquals("REFUNDED", db.sales.findSaleById(saleId).getStatus());
        assertEquals(20, db.stockOf(2));
    }

    @Test
    void repeatedWrongPasswordsAreThrottled() throws Exception
    {
        for (int attempt = 0; attempt < 5; attempt++)
        {
            assertEquals(401, post("/api/auth/login", null, "username", "cashier", "password", "wrong").statusCode());
        }
        HttpResponse<String> locked = post("/api/auth/login", null, "username", "cashier", "password", "cashier123");
        assertEquals(429, locked.statusCode());
        assertTrue(locked.headers().firstValue("Retry-After").isPresent());
    }

    @Test
    void demotionAndDeactivationApplyToOpenSessions() throws Exception
    {
        String admin = login("admin", "admin123");
        assertEquals(200, get("/api/admin/products", admin).statusCode());

        db.execute("UPDATE users SET role = 'CASHIER' WHERE username = 'admin'");
        assertEquals(403, get("/api/admin/products", admin).statusCode());

        db.execute("UPDATE users SET active = 0 WHERE username = 'admin'");
        assertEquals(401, get("/api/auth/session", admin).statusCode());
    }

    @Test
    void logoutEndsTheSession() throws Exception
    {
        String cashier = login("cashier", "cashier123");
        assertEquals(200, post("/api/auth/logout", cashier).statusCode());
        assertEquals(401, get("/api/auth/session", cashier).statusCode());
    }

    @Test
    void oversizedRequestBodyIsRejected() throws Exception
    {
        String cashier = login("cashier", "cashier123");
        String huge = "1:1,".repeat(20_000); // ~80 KB, over the 64 KB limit
        HttpResponse<String> response = post("/api/sales", cashier, "items", huge, "paymentMethod", "Visa Card");
        assertEquals(413, response.statusCode());
        assertTrue(response.body().contains("too large"), response.body());
    }
}
