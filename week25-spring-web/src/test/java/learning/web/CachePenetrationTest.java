package learning.web;

import learning.web.product.*;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

public class CachePenetrationTest {

    @Test
    void penetrationWithoutNullCache() {
        ProductMapper mapper=mock(ProductMapper.class);
        ProductCache cache=mock(ProductCache.class);
        ApplicationEventPublisher publisher=mock(ApplicationEventPublisher.class);
        ProductService service=new ProductService(mapper,cache,publisher);
        String sku = "W28-NOT-EXIST";

        when(cache.get(sku)).thenReturn(null);
        when(mapper.findProductBySku(sku)).thenReturn(null);

        for(int i=0;i<3;++i) {
            assertThrows(
                    ProductNotFoundException.class,
                    ()->service.findBySku(sku)
            );
        }

        verify(mapper,times(3)).findProductBySku(sku);
        System.out.println("Mapper query count verified: 3");
    }

}
