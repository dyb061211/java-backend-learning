package learning.web.product;

import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.event.TransactionPhase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Component
public class ProductCacheListener {
    private static final Logger log=LoggerFactory.getLogger(ProductCacheListener.class);
    private final ProductCache productCache;

    public ProductCacheListener(ProductCache productCache) {
        this.productCache=productCache;
    }

    @TransactionalEventListener(
            phase=TransactionPhase.AFTER_COMMIT
    )
    public void handleProductChanged(ProductChangedEvent event) {
        productCache.delete(event.sku());
    }

}
