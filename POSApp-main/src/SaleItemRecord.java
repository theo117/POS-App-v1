import java.math.BigDecimal;

public class SaleItemRecord
{
    private final Integer productId;
    private final String productName;
    private final BigDecimal unitPrice;
    private final int quantity;
    private final BigDecimal lineTotal;

    public SaleItemRecord(String productName, BigDecimal unitPrice, int quantity, BigDecimal lineTotal)
    {
        this(null, productName, unitPrice, quantity, lineTotal);
    }

    public SaleItemRecord(Integer productId, String productName, BigDecimal unitPrice, int quantity, BigDecimal lineTotal)
    {
        this.productId = productId;
        this.productName = productName;
        this.unitPrice = unitPrice;
        this.quantity = quantity;
        this.lineTotal = lineTotal;
    }

    /** Null for sales recorded before product IDs were stored on sale lines. */
    public Integer getProductId()
    {
        return productId;
    }

    public String getProductName()
    {
        return productName;
    }

    public BigDecimal getUnitPrice()
    {
        return unitPrice;
    }

    public int getQuantity()
    {
        return quantity;
    }

    public BigDecimal getLineTotal()
    {
        return lineTotal;
    }
}
