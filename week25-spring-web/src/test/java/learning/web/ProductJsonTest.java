package learning.web;

import learning.web.product.Product;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;
import tools.jackson.databind.json.JsonMapper;
import org.springframework.data.redis.core.StringRedisTemplate;
import java.time.Duration;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest
@TestPropertySource(properties={
        "spring.datasource.url=jdbc:mysql://127.0.0.1:3306/week26_catalog_test",
        "spring.datasource.username=backend_user",
        "spring.datasource.password=${TEST_DB_PASSWORD}",
        "catalog.cache.prefix=w27:test:product:v1:"
        })
public class ProductJsonTest {
    private final JsonMapper jsonMapper;
    private final StringRedisTemplate redisTemplate;

    @Autowired
    public ProductJsonTest(JsonMapper jsonMapper, StringRedisTemplate redisTemplate) {
        this.jsonMapper = jsonMapper;
        this.redisTemplate = redisTemplate;
    }

    @Test
    void productJsonRoundTrip() {
        Product original=new Product("A001","键盘",10);
        String json=jsonMapper.writeValueAsString(original);
        System.out.println("JSON: " + json);
        Product restored=jsonMapper.readValue(json,Product.class);
        assertEquals(original.getSku(), restored.getSku());
        assertEquals(original.getName(), restored.getName());
        assertEquals(original.getStock(), restored.getStock());

        System.out.println("Same object: " + (original == restored));
    }

    @Test
    void productRedisRoundTrip() {
        Product original = new Product("A001", "键盘", 10);
        String key="w27:demo:day2:"+UUID.randomUUID()+":product:v1:" + original.getSku();
        String json=jsonMapper.writeValueAsString(original);
        redisTemplate.opsForValue().set(key,json,Duration.ofSeconds(30));
        String cachedJson=redisTemplate.opsForValue().get(key);
        Product restored=jsonMapper.readValue(cachedJson,Product.class);

        assertEquals(original.getSku(), restored.getSku());
        assertEquals(original.getName(), restored.getName());
        assertEquals(original.getStock(), restored.getStock());

        System.out.println("Redis key: " + key);
        System.out.println("Redis JSON: " + cachedJson);
        System.out.println("TTL: " + redisTemplate.getExpire(key));

    }

}
