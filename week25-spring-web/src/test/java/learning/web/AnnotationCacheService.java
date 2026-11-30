package learning.web;

import learning.web.product.Product;
import learning.web.product.ProductMapper;

import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.annotation.CachePut;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.jdbc.core.JdbcTemplate;

public class AnnotationCacheService {
    private ProductMapper productMapper;
    private JdbcTemplate jdbcTemplate;

    public AnnotationCacheService(ProductMapper productMapper, JdbcTemplate jdbcTemplate) {
        this.productMapper = productMapper;
        this.jdbcTemplate = jdbcTemplate;
    }

    @Cacheable(
            cacheNames="products",
            key="#p0"
    )
    public Product findBySku(String sku) {
        System.out.println("执行真实 findBySku 方法");
        return queryDatabase(sku);
    }

    @CachePut(
            cacheNames = "products",
            key = "#p0"
    )
    public Product refresh(String sku) {
        System.out.println("执行真实 refresh 方法");
        return queryDatabase(sku);
    }

    @CacheEvict(
            cacheNames = "products",
            key = "#p0"
    )
    public void updateStock(String sku, int stock) {
        System.out.println("执行真实 updateStock 方法");
        int rows = jdbcTemplate.update(
                "UPDATE products SET stock=? WHERE sku=?",
                stock,
                sku
        );
        if (rows == 0) {
            throw new IllegalStateException("商品不存在");
        }
    }

    private Product queryDatabase(String sku) {
        Product product = productMapper.findProductBySku(sku);
        if (product == null) {
            throw new IllegalStateException("商品不存在");
        }
        return product;
    }

}
