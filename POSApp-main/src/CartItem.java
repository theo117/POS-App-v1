import java.math.BigDecimal;

public class CartItem
{
    private final Product product;
    private int quantity;

    public CartItem(Product product)
    {
        this(product, 1);
    }

    public CartItem(Product product, int quantity)
    {
        if (quantity <= 0)
        {
            throw new IllegalArgumentException("Quantity must be positive.");
        }
        this.product = product;
        this.quantity = quantity;
    }

    public Product getProduct()
    {
        return product;
    }

    public int getQuantity()
    {
        return quantity;
    }

    public void incrementQuantity()
    {
        quantity++;
    }

    public BigDecimal getLineTotal()
    {
        return product.getUnitPrice().multiply(BigDecimal.valueOf(quantity));
    }
}
