package learning.web;

import learning.web.product.ProductMapper;
import learning.web.product.ProductNotFoundException;
import learning.web.product.Product;
import learning.web.product.ProductService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.TestPropertySource;
import tools.jackson.databind.json.JsonMapper;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;


@SpringBootTest
@TestPropertySource(properties={
        "spring.datasource.url=jdbc:mysql://127.0.0.1:3306/week26_catalog_test",
        "spring.datasource.username=backend_user",
        "spring.datasource.password=${TEST_DB_PASSWORD}",
        "catalog.cache.prefix=w28:test:product:"
})
public class NegativeProductCacheTest {
    @Autowired
    private StringRedisTemplate redisTemplate;

    @Autowired
    private JsonMapper jsonMapper;

    @Autowired
    private ProductMapper productMapper;

    @Autowired
    private ProductService productService;

    @Test
    public void penetrationWithNullCache() {
        ProductMapper mapper = mock(ProductMapper.class);
        NegativeProductCache cache=new NegativeProductCache(redisTemplate,jsonMapper);
        NegativeProductService service=new NegativeProductService(mapper,cache);

        String sku = "MISSING-" + UUID.randomUUID();
        String key = "w28:test:product:" + sku;

        when(mapper.findProductBySku(sku)).thenReturn(null);

        try{
            for(int i=0;i<3;++i) {
                assertThrows(
                     ProductNotFoundException.class,
                        ()->service.findBySku(sku)
                );
            }
            verify(mapper, times(1)).findProductBySku(sku);
            assertEquals(
                    "__NULL__",
                    redisTemplate.opsForValue().get(key)
            );
            System.out.println("Mapper query count verified: 1");
        }finally{
            cache.delete(sku);
        }
    }

    @Test
    void invalidateNullCacheAfterCreate() {
        NegativeProductCache cache = new NegativeProductCache(redisTemplate, jsonMapper);
        NegativeProductService service = new NegativeProductService(productMapper, cache);

        String sku = "W28-" + UUID.randomUUID().toString().substring(0, 8);
        String key = "w28:test:product:" + sku;

        boolean created = false;

        try {
            assertThrows(
                    ProductNotFoundException.class,
                    () -> service.findBySku(sku)
            );

            assertEquals("__NULL__", redisTemplate.opsForValue().get(key));

            productService.createProduct(sku, "Test Product", 10);
            created = true;

            assertNull(redisTemplate.opsForValue().get(key));

            Product product = service.findBySku(sku);

            assertEquals(sku, product.getSku());
            assertEquals(10, product.getStock());

            System.out.println("Negative cache invalidation verified");

        } finally {
            try {
                if (created) {
                    productService.deleteProduct(sku);
                }
            } finally {
                redisTemplate.delete(key);
            }
        }
    }

}
