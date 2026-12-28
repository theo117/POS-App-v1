import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class CartServiceTest
{
    private static final BigDecimal VAT = new BigDecimal("15.0");

    private static Product product(int id, String name, String price)
    {
        return new Product(id, name, new BigDecimal(price), "TEST", id, true, 100, null);
    }

    @Test
    void emptyCartTotalsAreZero()
    {
        CartTotals totals = new CartService(VAT).calculateTotals();
        assertEquals(new BigDecimal("0.00"), totals.getSubtotal());
        assertEquals(new BigDecimal("0.00"), totals.getTax());
        assertEquals(new BigDecimal("0.00"), totals.getTotal());
    }

    @Test
    void addsFifteenPercentVatOnTopOfSubtotal()
    {
        CartService cart = new CartService(VAT);
        cart.addProduct(product(1, "Still Water", "12.50"));
        cart.addProduct(product(2, "Large Pizza", "108.50"));

        CartTotals totals = cart.calculateTotals();
        assertEquals(new BigDecimal("121.00"), totals.getSubtotal());
        assertEquals(new BigDecimal("18.15"), totals.getTax());
        assertEquals(new BigDecimal("139.15"), totals.getTotal());
    }

    @Test
    void roundsTaxHalfUpToTheCent()
    {
        CartService cart = new CartService(VAT);
        cart.addProduct(product(1, "Sweet", "0.10")); // 15% of 0.10 = 0.015 -> 0.02

        CartTotals totals = cart.calculateTotals();
        assertEquals(new BigDecimal("0.02"), totals.getTax());
        assertEquals(new BigDecimal("0.12"), totals.getTotal());
    }

    @Test
    void addingTheSameProductTwiceIncrementsQuantity()
    {
        CartService cart = new CartService(VAT);
        Product water = product(1, "Still Water", "12.50");
        cart.addProduct(water);
        cart.addProduct(water);

        assertEquals(1, cart.getItems().size());
        assertEquals(2, cart.getQuantityForProduct("Still Water"));
        assertEquals(new BigDecimal("25.00"), cart.calculateTotals().getSubtotal());
    }

    @Test
    void removeAndClearEmptyTheCart()
    {
        CartService cart = new CartService(VAT);
        cart.addProduct(product(1, "A", "1.00"));
        cart.addProduct(product(2, "B", "2.00"));
        cart.removeItem(0);
        assertEquals(1, cart.getItems().size());
        cart.clear();
        assertTrue(cart.isEmpty());
    }

    @Test
    void staticTotalsMatchInstanceTotals()
    {
        List<CartItem> items = List.of(new CartItem(product(1, "A", "45.50"), 3));
        CartTotals totals = CartService.calculateTotals(items, VAT);
        assertEquals(new BigDecimal("136.50"), totals.getSubtotal());
        assertEquals(new BigDecimal("20.48"), totals.getTax());
        assertEquals(new BigDecimal("156.98"), totals.getTotal());
    }

    @Test
    void cartItemRejectsNonPositiveQuantity()
    {
        Product water = product(1, "Still Water", "12.50");
        assertThrows(IllegalArgumentException.class, () -> new CartItem(water, 0));
        assertThrows(IllegalArgumentException.class, () -> new CartItem(water, -1));
    }

    @Test
    void moneyFormatUsesRandsAndTwoDecimals()
    {
        assertEquals("R 12.50", MoneyUtils.format(new BigDecimal("12.5")));
        assertEquals("R 0.01", MoneyUtils.format(new BigDecimal("0.005")));
    }
}
