package learning.web;

import learning.web.product.Product;
import learning.web.product.ProductMapper;
import learning.web.product.ProductNotFoundException;

public class NegativeProductService {
    private final ProductMapper mapper;
    private final NegativeProductCache cache;

    public NegativeProductService(ProductMapper mapper, NegativeProductCache cache){
        this.mapper = mapper;
        this.cache = cache;
    }

    public Product findBySku(String sku){
        NegativeProductCache.CacheResult result=cache.get(sku);
        if(result.status()==NegativeProductCache.CacheStatus.HIT) {
            return result.product();
        }
        if(result.status()==NegativeProductCache.CacheStatus.NEGATIVE_HIT){
            throw new ProductNotFoundException(sku);
        }
        Product product=mapper.findProductBySku(sku);
        if(product==null){
            cache.putMissing(sku);
            throw new ProductNotFoundException(sku);
        }
        cache.put(product);
        return product;
    }

}
