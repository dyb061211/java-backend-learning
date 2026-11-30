package learning.web;

import learning.web.product.Product;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;

import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Import(AnnotationCacheConfig.class)
@TestPropertySource(properties={
        "spring.datasource.url=jdbc:mysql://127.0.0.1:3306/week26_catalog_test",
        "spring.datasource.username=backend_user",
        "spring.datasource.password=${TEST_DB_PASSWORD}",
        "catalog.cache.prefix=w27:test:product:v1:"
})
public class AnnotationCacheTest {
    @Autowired
    private AnnotationCacheService service;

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
        assertEquals(
                "week26_catalog_test",
                jdbcTemplate.queryForObject("SELECT DATABASE()", String.class)
        );

        sku = "W27-AN-" + UUID.randomUUID();
        key = "w27:test:annotation:products::" + sku;

        jdbcTemplate.update(
                "INSERT INTO products(sku,name,stock) VALUES(?,?,?)",
                sku, "测试键盘", 10
        );
    }

    @AfterEach
    void cleanUp() {
        if (sku == null) {
            return;
        }
        try {
            redisTemplate.delete(key);
        } finally {
            jdbcTemplate.update(
                    "DELETE FROM products WHERE sku=?",
                    sku
            );
        }
    }

    @Test
    void cacheableSkipsMethodOnHit() {

        // 确认注入的是AOP代理对象
        assertTrue(AopUtils.isAopProxy(service));

        assertFalse(redisTemplate.hasKey(key));

        Product first = service.findBySku(sku);

        assertEquals(10, first.getStock());
        assertEquals(10, readCachedProduct().getStock());

        Long ttl = redisTemplate.getExpire(key);

        assertNotNull(ttl);
        assertTrue(ttl > 0 && ttl <= 30);

        // 避免实验途中自然过期
        assertTrue(redisTemplate.expire(
                key, Duration.ofMinutes(2)
        ));

        // 直接修改数据库，绕过缓存
        jdbcTemplate.update(
                "UPDATE products SET stock=? WHERE sku=?",
                20, sku
        );

        Product second = service.findBySku(sku);

        assertEquals(10, second.getStock());
    }

    @Test
    void cachePutRefreshesExistingCache() {

        service.findBySku(sku);

        assertEquals(10, readCachedProduct().getStock());

        assertTrue(redisTemplate.expire(
                key, Duration.ofMinutes(2)
        ));

        jdbcTemplate.update(
                "UPDATE products SET stock=? WHERE sku=?",
                20, sku
        );

        Product refreshed = service.refresh(sku);

        assertEquals(20, refreshed.getStock());
        assertEquals(20, readCachedProduct().getStock());

        // 再次修改数据库
        jdbcTemplate.update(
                "UPDATE products SET stock=? WHERE sku=?",
                30, sku
        );

        Product refreshedAgain = service.refresh(sku);

        assertEquals(30, refreshedAgain.getStock());
        assertEquals(30, readCachedProduct().getStock());
    }

    @Test
    void cacheEvictDeletesCacheAfterUpdate() {

        service.findBySku(sku);

        assertTrue(redisTemplate.hasKey(key));

        service.updateStock(sku, 20);

        assertFalse(redisTemplate.hasKey(key));

        assertEquals(20, jdbcTemplate.queryForObject(
                "SELECT stock FROM products WHERE sku=?",
                Integer.class,
                sku
        ));

        Product result = service.findBySku(sku);

        assertEquals(20, result.getStock());
        assertEquals(20, readCachedProduct().getStock());
    }

    private Product readCachedProduct() {

        String json =
                redisTemplate.opsForValue().get(key);

        assertNotNull(json);

        return jsonMapper.readValue(json, Product.class);
    }

}
