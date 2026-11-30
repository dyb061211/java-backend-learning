package learning.web;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.TestPropertySource;
import java.time.Duration;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest
@TestPropertySource(properties={
        "spring.datasource.url=jdbc:mysql://127.0.0.1:3306/weeek26_catalog_test",
        "spring.datasource.username=backend_user",
        "spring.datasource.psaaword=${TEST_DB_PASSWORD}",
        "catalog.cache.prefix=w27:test:product:v1:"
})
public class RedisConnectionTest {
    private final StringRedisTemplate redisTemplate;

    @Autowired
    public RedisConnectionTest(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    @Test
    void writeAndRead() {
        String key="w27:demo:day1:"+UUID.randomUUID();
        redisTemplate.opsForValue().set(
                key,
                "hello redis",
                Duration.ofMinutes(10)
        );
        String value=redisTemplate.opsForValue().get(key);
        System.out.println("Redis key: " + key);
        System.out.println("Redis value: " + value);
        assertEquals("hello redis", value);
    }
}
