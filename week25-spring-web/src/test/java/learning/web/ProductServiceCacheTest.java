package learning.web;

import learning.web.product.Product;
import learning.web.product.ProductCache;
import learning.web.product.ProductMapper;
import learning.web.product.ProductService;
import learning.web.product.ProductNotFoundException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.context.ApplicationEventPublisher;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

public class ProductServiceCacheTest {
    private ProductMapper productMapper;
    private ProductCache productCache;
    private ApplicationEventPublisher eventPublisher;
    private ProductService productService;

    @BeforeEach
    void setUp() {
        productMapper=mock(ProductMapper.class);
        productCache=mock(ProductCache.class);
        eventPublisher=mock(ApplicationEventPublisher.class);
        productService=new ProductService(productMapper,productCache,eventPublisher);
    }

    @Test
    void cacheHitSkipsDatabase() {
        Product product=new Product("W271", "键盘", 7);
        when(productCache.get("W271"))
                .thenReturn(product);
        Product result=productService.findBySku("W271");
        assertSame(product,result);
        verify(productCache).get("W271");
        verifyNoInteractions(productMapper);
        verify(productCache,never()).put(any(Product.class));
    }

    @Test
    void cacheMissQueriesDatabaseAndStoresCache() {
        Product product=new Product("W271", "键盘", 7);
        when(productCache.get("W271"))
                .thenReturn(null);
        when(productMapper.findProductBySku("W271"))
                .thenReturn(product);
        Product result=productService.findBySku("W271");
        assertSame(product,result);
        verify(productCache).get("W271");
        verify(productMapper).findProductBySku("W271");
        verify(productCache).put(product);
    }

    @Test
    void missingProductDoesNotStoreCache() {
        when(productCache.get("W271"))
                .thenReturn(null);
        when(productMapper.findProductBySku("W271"))
                .thenReturn(null);
        assertThrows(ProductNotFoundException.class,
                ()->productService.findBySku("W271"));
        verify(productCache,never()).put(any(Product.class));
    }

}
