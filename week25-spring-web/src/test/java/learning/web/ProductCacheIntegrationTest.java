package learning.web;

import learning.web.product.Product;
import learning.web.product.ProductService;
import learning.web.product.ProductNotFoundException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;

import tools.jackson.databind.json.JsonMapper;

import java.util.UUID;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@TestPropertySource(properties={
        "spring.datasource.url=jdbc:mysql://127.0.0.1:3306/week26_catalog_test",
        "spring.datasource.username=backend_user",
        "spring.datasource.password=${TEST_DB_PASSWORD}",
        "catalog.cache.prefix=w27:test:product:v1:"
})
public class ProductCacheIntegrationTest {
    @Autowired
    private ProductService productService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private StringRedisTemplate redisTemplate;

    @Autowired
    private JsonMapper jsonMapper;

    private String sku;
    private String key;

    @BeforeEach
    void setUp() {
        assertEquals("week26_catalog_test",
                jdbcTemplate.queryForObject("SELECT DATABASE()",String.class)
        );

        sku = "W27-IT-" + UUID.randomUUID();
        key = "w27:test:product:v1:" + sku;
    }

    @AfterEach
    void cleanUp() {
        if(sku==null) {
            return ;
        }
        try{
            redisTemplate.delete(key);
        }finally{
            jdbcTemplate.update(
                    "DELETE FROM product_change_log WHERE sku=?",
                    sku
            );
            jdbcTemplate.update(
                    "DELETE FROM products WHERE sku=?",
                    sku
            );
        }
    }

    @Test
    void cacheHitAndRefill() {
        jdbcTemplate.update(
                "INSERT INTO products(sku,name,stock) VALUES(?,?,?)",
                sku,"测试键盘",10
        );
        assertFalse(redisTemplate.hasKey(key));

        Product first=productService.findBySku(sku);
        assertEquals(10,first.getStock());
        assertEquals(10,readCachedProduct().getStock());

        Long ttl=redisTemplate.getExpire(key);
        assertNotNull(ttl);
        assertTrue(ttl>0&&ttl<=30);

        assertTrue(redisTemplate.expire(key,Duration.ofMinutes(2)));

        jdbcTemplate.update(
                "UPDATE products SET stock=? WHERE sku=? ",
                20,sku
        );

        Product second=productService.findBySku(sku);
        assertEquals(10,second.getStock());

        assertTrue(redisTemplate.delete(key));

        Product third = productService.findBySku(sku);
        assertEquals(20, third.getStock());
        assertEquals(20, readCachedProduct().getStock());

    }

    @Test
    void committedChangesInvalidateCache() {
        redisTemplate.opsForValue().set(
                key,
                jsonMapper.writeValueAsString(new Product(sku, "旧商品", 99)),
                Duration.ofMinutes(2)
        );
        productService.createProduct(sku, "测试键盘", 10);
        assertEquals(10,readDatabaseStock());
        assertFalse(redisTemplate.hasKey(key));

        productService.findBySku(sku);
        assertEquals(10, readCachedProduct().getStock());

        productService.replaceProduct(sku, "测试键盘", 20);
        assertEquals(20, readDatabaseStock());
        assertFalse(redisTemplate.hasKey(key));

        productService.findBySku(sku);
        assertEquals(20, readCachedProduct().getStock());

        productService.deleteProduct(sku);
        assertFalse(redisTemplate.hasKey(key));

        assertEquals(0,jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM products WHERE sku=?",
                Integer.class,
                sku
        ));

        assertThrows(ProductNotFoundException.class,
                ()->productService.findBySku(sku)
        );
        assertFalse(redisTemplate.hasKey(key));
    }

    private int readDatabaseStock() {
        return jdbcTemplate.queryForObject(
                "SELECT stock FROM products WHERE sku=?",
                Integer.class,
                sku
        );
    }

    private Product readCachedProduct() {
        String json=redisTemplate.opsForValue().get(key);
        assertNotNull(json);
        return jsonMapper.readValue(json, Product.class);
    }

}
