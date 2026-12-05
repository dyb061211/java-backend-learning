package learning.web;

import learning.web.product.Product;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.dao.DataAccessException;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.core.JacksonException;

import java.time.Duration;

public class NegativeProductCache {
    private static final String PREFIX="w28:test:product:";
    private static final String NULL_MARKER = "__NULL__";

    private final StringRedisTemplate redisTemplate;
    private final JsonMapper jsonMapper;

    public NegativeProductCache(StringRedisTemplate redisTemplate, JsonMapper jsonMapper) {
        this.redisTemplate = redisTemplate;
        this.jsonMapper = jsonMapper;
    }

    public enum CacheStatus{
        HIT,
        NEGATIVE_HIT,
        MISS,
        ERROR
    }

    public record CacheResult(
            CacheStatus status,
            Product product
    ) {}

    public CacheResult get(String sku) {
        String value;
        try{
            value=redisTemplate.opsForValue().get(PREFIX+sku);
        }catch(DataAccessException e){
            return new CacheResult(CacheStatus.ERROR,null);
        }
        if(value==null) {
            return new CacheResult(CacheStatus.MISS,null);
        }
        if(value.equals(NULL_MARKER)) {
            return new CacheResult(CacheStatus.NEGATIVE_HIT,null);
        }
        try{
            Product product=jsonMapper.readValue(value,Product.class);
            if (product != null) {
                return new CacheResult(CacheStatus.HIT, product);
            }
        }catch(JacksonException e){

        }
        delete(sku);
        return new CacheResult(CacheStatus.ERROR,null);
    }

    public void putMissing(String sku) {
        try{
            redisTemplate.opsForValue().set(PREFIX+sku,NULL_MARKER,Duration.ofSeconds(10));
        }catch(DataAccessException e){
            System.out.println("Negative cache write failed");
        }
    }

    public void put(Product product) {
        try{
            String json=jsonMapper.writeValueAsString(product);
            redisTemplate.opsForValue().set(PREFIX+product.getSku(),json,Duration.ofSeconds(30));
        }catch(JacksonException | DataAccessException e){
            System.out.println("Cache write failed");
        }
    }

    public void delete(String sku) {
        try{
            redisTemplate.delete(PREFIX+sku);
        }catch(DataAccessException e){
            System.err.println("Cache delete failed");
        }
    }
}
