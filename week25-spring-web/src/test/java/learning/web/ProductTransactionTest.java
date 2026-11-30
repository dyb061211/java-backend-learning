package learning.web;

import learning.web.product.ProductService;
import learning.web.product.ProductChangedEvent;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@RecordApplicationEvents
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:mysql://127.0.0.1:3306/week26_catalog_test",
        "spring.datasource.username=backend_user",
        "spring.datasource.password=${TEST_DB_PASSWORD}",
        "catalog.cache.prefix=w27:test:product:v1:"
})
class ProductTransactionTest {

    @Autowired
    private ProductService productService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private StringRedisTemplate redisTemplate;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private ApplicationEvents applicationEvents;

    @Test
    void rollbackKeepsOldCache() {

        assertEquals("week26_catalog_test",
                jdbcTemplate.queryForObject(
                        "SELECT DATABASE()", String.class));

        String sku = "W27-RB-" + UUID.randomUUID();
        String key = "w27:test:product:v1:" + sku;

        String insertSql = """
                INSERT INTO products(sku,name,stock)
                VALUES(?,?,?)
                """;

        jdbcTemplate.update(insertSql, sku, "测试键盘", 10);

        try {
            // 1. 建立旧缓存
            productService.findBySku(sku);

            String oldJson = redisTemplate.opsForValue().get(key);

            assertNotNull(oldJson);

            // 仅延长本次实验缓存的 TTL
            redisTemplate.expire(key, Duration.ofMinutes(2));

            TransactionTemplate tx = new TransactionTemplate(transactionManager);

            // 2. 开启事务并故意制造数据库异常
            assertThrows(DuplicateKeyException.class, () ->
                    tx.executeWithoutResult(status -> {

                        productService.replaceProduct(sku, "测试键盘", 8);

                        assertEquals(8, readStock(sku));

                        assertTrue(applicationEvents
                                .stream(ProductChangedEvent.class)
                                .anyMatch(e -> sku.equals(e.sku())));

                        System.out.println("Before rollback: "
                                + readStock(sku));

                        // SKU 重复，故意触发数据库异常
                        jdbcTemplate.update(insertSql, sku, "重复商品", 99);
                    })
            );

            // 3. 事务回滚后，直接查询数据库和Redis
            assertEquals(10, readStock(sku));

            String cachedJson = redisTemplate.opsForValue().get(key);

            assertEquals(oldJson, cachedJson);

            System.out.println("After rollback: "
                    + readStock(sku));

            System.out.println("Cache after rollback: "
                    + cachedJson);

        } finally {
            // 只清理本次实验创建的数据
            redisTemplate.delete(key);

            jdbcTemplate.update(
                    "DELETE FROM product_change_log WHERE sku=?",
                    sku);

            jdbcTemplate.update(
                    "DELETE FROM products WHERE sku=?",
                    sku);
        }
    }

    private int readStock(String sku) {
        return jdbcTemplate.queryForObject(
                "SELECT stock FROM products WHERE sku=?",
                Integer.class,
                sku
        );
    }
}