import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SaleRepositoryTest
{
    private static final BigDecimal VAT = new BigDecimal("15.0");
    private static final int WATER = 1; // Still Water, R12.50, seeded with 50 in stock
    private static final int PIZZA = 2; // Large Pizza, R108.50

    @TempDir
    Path tempDir;
    private TestDatabase db;

    @BeforeEach
    void setUp() throws SQLException
    {
        db = new TestDatabase(tempDir);
    }

    private int sell(String paymentMethod, CartItem... items) throws SQLException
    {
        List<CartItem> cart = List.of(items);
        CartTotals totals = CartService.calculateTotals(cart, VAT);
        db.sales.saveSale(cart, totals, paymentMethod, BigDecimal.ZERO, BigDecimal.ZERO);
        return db.sales.findRecentSales(1).get(0).getId();
    }

    private CartItem item(int productId, int quantity) throws SQLException
    {
        return new CartItem(db.products.findById(productId), quantity);
    }

    @Test
    void saleIsRecordedWithTotalsLinesAndStockMovement() throws SQLException
    {
        int saleId = sell("Visa Card", item(WATER, 2), item(PIZZA, 1));

        SaleRecord sale = db.sales.findSaleById(saleId);
        assertEquals("COMPLETED", sale.getStatus());
        assertEquals(new BigDecimal("133.50"), sale.getSubtotal().setScale(2));
        assertEquals(new BigDecimal("153.53"), sale.getTotal().setScale(2));

        List<SaleItemRecord> lines = db.sales.findSaleItems(saleId);
        assertEquals(2, lines.size());
        assertEquals(WATER, lines.get(0).getProductId());
        assertEquals(2, lines.get(0).getQuantity());

        assertEquals(48, db.stockOf(WATER));
        assertEquals("SALE", db.inventory.findRecentMovements(1).get(0).getMovementType());
    }

    @Test
    void insufficientStockRejectsTheWholeSaleAndChangesNothing() throws SQLException
    {
        db.setStock(PIZZA, 1);
        SQLException error = assertThrows(SQLException.class, () -> sell("Cash", item(WATER, 1), item(PIZZA, 2)));
        assertTrue(error.getMessage().contains("Insufficient stock"));

        assertEquals(50, db.stockOf(WATER), "earlier lines must be rolled back");
        assertEquals(1, db.stockOf(PIZZA));
        assertTrue(db.sales.findRecentSales(10).isEmpty());
    }

    @Test
    void sameProductOnTwoLinesCannotOversell() throws SQLException
    {
        // Regression: each line used to be checked alone, so 3 + 3 with 4 in stock went to -2.
        db.setStock(WATER, 4);
        assertThrows(SQLException.class, () -> sell("Cash", item(WATER, 3), item(WATER, 3)));
        assertEquals(4, db.stockOf(WATER));
    }

    @Test
    void refundRestoresStockAndRecordsANegativeSale() throws SQLException
    {
        int saleId = sell("Cash", item(WATER, 5));
        assertEquals(45, db.stockOf(WATER));

        db.sales.refundSale(saleId);

        assertEquals(50, db.stockOf(WATER));
        assertEquals("REFUNDED", db.sales.findSaleById(saleId).getStatus());

        SaleRecord refund = db.sales.findRecentSales(1).get(0);
        assertEquals("REFUND", refund.getStatus());
        assertEquals(saleId, refund.getRelatedSaleId());
        assertEquals(new BigDecimal("-71.88"), refund.getTotal().setScale(2));
        assertEquals(-5, db.sales.findSaleItems(refund.getId()).get(0).getQuantity());
    }

    @Test
    void salesSummaryNetsToZeroAfterRefund() throws SQLException
    {
        int saleId = sell("Cash", item(PIZZA, 2));
        db.sales.refundSale(saleId);

        LocalDate today = LocalDate.now();
        SalesSummary summary = db.sales.getSalesSummary(today, today);
        assertEquals(2, summary.getTransactionCount());
        assertEquals(0, summary.getTotal().signum());
    }

    @Test
    void saleCannotBeRefundedTwice() throws SQLException
    {
        int saleId = sell("Cash", item(WATER, 1));
        db.sales.refundSale(saleId);
        assertThrows(SQLException.class, () -> db.sales.refundSale(saleId));
        assertEquals(50, db.stockOf(WATER), "stock must only be restored once");
    }

    @Test
    void refundStillWorksAfterTheProductIsRenamed() throws SQLException
    {
        // Regression: refunds used to look the product up by name and fail after a rename.
        int saleId = sell("Cash", item(WATER, 3));
        Product water = db.products.findById(WATER);
        db.products.update(new Product(WATER, "Sparkling Water", water.getUnitPrice(), water.getCategory(),
            water.getDisplayOrder(), true, water.getStockQuantity(), water.getBarcode()));

        db.sales.refundSale(saleId);
        assertEquals(50, db.stockOf(WATER));
    }

    @Test
    void refundOfSaleRecordedBeforeProductIdsFallsBackToName() throws SQLException
    {
        int saleId = sell("Cash", item(WATER, 2));
        db.execute("UPDATE sale_items SET product_id = NULL WHERE sale_id = ?", saleId);

        db.sales.refundSale(saleId);
        assertEquals(50, db.stockOf(WATER));
    }

    @Test
    void stockAdjustmentCannotGoBelowZero() throws SQLException
    {
        db.setStock(WATER, 2);
        assertThrows(SQLException.class, () -> db.inventory.adjustStock(WATER, -3, "ADJUSTMENT", "too many"));
        assertEquals(2, db.stockOf(WATER));
        assertNotNull(db.inventory.findLowStockProducts(10).stream().filter(p -> p.getId() == WATER).findFirst().orElse(null));
    }
}
