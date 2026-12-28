import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;

/**
 * A fully wired, seeded database in a temporary folder. Each test gets its own,
 * so tests never touch the real store database or each other.
 */
final class TestDatabase
{
    final DatabaseManager databaseManager;
    final ProductRepository products;
    final InventoryRepository inventory;
    final SaleRepository sales;
    final UserRepository users;

    TestDatabase(Path directory) throws SQLException
    {
        databaseManager = new DatabaseManager(directory);
        databaseManager.initialize();
        products = new ProductRepository(databaseManager);
        products.seedDefaultsIfEmpty();
        inventory = new InventoryRepository(databaseManager, products);
        sales = new SaleRepository(databaseManager, products, inventory);
        users = new UserRepository(databaseManager);
        users.seedDefaultsIfEmpty();
    }

    /** Runs a raw SQL update, for setting up states the app has no API for. */
    void execute(String sql, Object... parameters) throws SQLException
    {
        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql))
        {
            for (int index = 0; index < parameters.length; index++)
            {
                statement.setObject(index + 1, parameters[index]);
            }
            statement.executeUpdate();
        }
    }

    /** Sets a product's stock to an exact value through the normal adjustment path. */
    void setStock(int productId, int stock) throws SQLException
    {
        int current = products.findById(productId).getStockQuantity();
        if (current != stock)
        {
            inventory.adjustStock(productId, stock - current, "ADJUSTMENT", "test setup");
        }
    }

    int stockOf(int productId) throws SQLException
    {
        return products.findById(productId).getStockQuantity();
    }
}
