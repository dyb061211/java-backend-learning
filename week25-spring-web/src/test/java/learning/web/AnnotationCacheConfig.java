package learning.web;

import learning.web.product.Product;
import learning.web.product.ProductMapper;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.Bean;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.serializer.JacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.data.redis.cache.RedisCacheWriter;

import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;

@TestConfiguration
@EnableCaching
public class AnnotationCacheConfig {
    @Bean
    public RedisCacheManager cacheManager(
            RedisConnectionFactory connectionFactory,
            JsonMapper jsonMapper
    ) {
        JacksonJsonRedisSerializer<Product> serializer=new JacksonJsonRedisSerializer<>(
                jsonMapper,
                Product.class
        );
        RedisCacheConfiguration config=RedisCacheConfiguration.defaultCacheConfig()
                .entryTtl(Duration.ofSeconds(30))
                .prefixCacheNameWith("w27:test:annotation:")
                .disableCachingNullValues()
                .serializeValuesWith(
                        RedisSerializationContext
                                .SerializationPair
                                .fromSerializer(serializer)
                );
        RedisCacheWriter writer = RedisCacheWriter.create(
                connectionFactory,
                settings -> settings.immediateWrites()
        );

        return RedisCacheManager.builder(writer)
                .cacheDefaults(config)
                .build();
    }

    @Bean
    public AnnotationCacheService annotationCacheService(
            ProductMapper productMapper,
            JdbcTemplate jdbcTemplate
    ) {
        return new AnnotationCacheService(
                productMapper,
                jdbcTemplate
        );
    }
}
