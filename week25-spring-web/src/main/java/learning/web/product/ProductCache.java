package learning.web.product;

import org.springframework.stereotype.Component;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import tools.jackson.databind.json.JsonMapper;
import java.time.Duration;
import org.springframework.dao.DataAccessException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.core.JacksonException;

@Component
public class ProductCache {
    private final StringRedisTemplate redisTemplate;
    private final JsonMapper jsonMapper;
    private final String keyPrefix;
    private static final Logger log=LoggerFactory.getLogger(ProductCache.class);

    public ProductCache(StringRedisTemplate redisTemplate,
                        JsonMapper jsonMapper,
                        @Value("${catalog.cache.prefix}") String KeyPrefix
    ) {
        this.redisTemplate = redisTemplate;
        this.jsonMapper = jsonMapper;
        this.keyPrefix = KeyPrefix;
    }

    private String buildKey(String sku) {
        return keyPrefix+sku;
    }

    public Product get(String sku) {
        String key=buildKey(sku);
        String json;
        try{
            json=redisTemplate.opsForValue().get(key);
        }catch(DataAccessException e) {
            log.warn("Cache read failed,sku={}",sku,e);
            return null;
        }
        if(json==null) {
            return null;
        }
        try{
            return jsonMapper.readValue(json,Product.class);
        }catch(JacksonException e) {
            log.warn("Cache JSON invalid, sku={}, type={}", sku, e.getClass().getSimpleName());
            delete(sku);
            return null;
        }
    }

    public void put(Product product) {
        String key=buildKey(product.getSku());
        String json;
        try{
            json=jsonMapper.writeValueAsString(product);
        }catch(JacksonException e) {
            log.warn("Cache serialization failed,sku={}, type={}", product.getSku(), e.getClass().getSimpleName());
            return ;
        }
        try{
            redisTemplate.opsForValue().set(key,json,Duration.ofSeconds(30));
            log.info("Cache store,sku={}",product.getSku());
        }catch(DataAccessException e) {
            log.warn("Cache write failed, sku={}", product.getSku(), e);
        }
    }

    public void delete(String sku) {
        String key=buildKey(sku);
        try{
            redisTemplate.delete(key);
            log.info("Cache invalidate, sku={}", sku);
        }catch(DataAccessException e) {
            log.warn("Cache invalidate failed, sku={}, type={}, reason={}",
                sku,
                e.getClass().getSimpleName(),
                e.getMessage()
            );
        }
    }
}
