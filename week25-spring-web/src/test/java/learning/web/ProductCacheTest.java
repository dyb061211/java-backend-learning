package learning.web;

import learning.web.product.Product;
import learning.web.product.ProductCache;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

public class ProductCacheTest {
    private StringRedisTemplate redisTemplate;
    private ValueOperations<String,String>valueOperations;
    private JsonMapper jsonMapper;
    private ProductCache productCache;
    private static final String PREFIX="w27:test:product:v1:";
    private static final String SKU="W271";
    private static final String KEY=PREFIX+SKU;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        redisTemplate=mock(StringRedisTemplate.class);
        valueOperations=mock(ValueOperations.class);
        when(redisTemplate.opsForValue())
                .thenReturn(valueOperations);
        jsonMapper=JsonMapper.builder().build();
        productCache=new ProductCache(redisTemplate,jsonMapper,PREFIX);
    }

    @Test
    void redisReadFailureReturnsNull() {
        when(valueOperations.get(KEY))
                .thenThrow(new RedisConnectionFailureException(
                        "Redis unavailable"
                ));
        Product result = productCache.get(SKU);
        assertNull(result);
        verify(valueOperations).get(KEY);
    }

    @Test
    void redisWriteFailureDoesNotPropagate() {
        Product product = new Product(SKU, "键盘", 7);
        doThrow(new RedisConnectionFailureException(
                "Redis unavailable"
        ))
                .when(valueOperations)
                .set(
                        eq(KEY),
                        anyString(),
                        eq(Duration.ofSeconds(30))
                );
        assertDoesNotThrow(()->productCache.put(product));
        verify(valueOperations)
                .set(
                        eq(KEY),
                        anyString(),
                        eq(Duration.ofSeconds(30))
                );
    }

    @Test
    void redisDeleteFailureDoesNotPropagate() {

        when(redisTemplate.delete(KEY))
                .thenThrow(new RedisConnectionFailureException(
                        "Redis unavailable"
                ));

        assertDoesNotThrow(() -> productCache.delete(SKU));

        verify(redisTemplate).delete(KEY);
    }

    @Test
    void invalidJsonIsDeletedAndReturnsNull() {

        when(valueOperations.get(KEY))
                .thenReturn("not-a-json");

        Product result = productCache.get(SKU);

        assertNull(result);

        verify(redisTemplate).delete(KEY);
    }

    @Test
    void serializationFailureSkipsRedisWrite() {

        Product product = new Product(SKU, "键盘", 7);

        JsonMapper brokenMapper = mock(JsonMapper.class);

        JacksonException exception =
                mock(JacksonException.class);

        when(brokenMapper.writeValueAsString(product))
                .thenThrow(exception);

        ProductCache cache = new ProductCache(
                redisTemplate,
                brokenMapper,
                PREFIX
        );

        assertDoesNotThrow(() -> cache.put(product));

        verify(brokenMapper).writeValueAsString(product);

        verifyNoInteractions(valueOperations);
    }
}

