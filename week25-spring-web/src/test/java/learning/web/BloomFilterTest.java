package learning.web;

import org.junit.jupiter.api.Test;
import java.util.BitSet;

import static org.junit.jupiter.api.Assertions.*;

public class BloomFilterTest {
    private static final int SIZE = 64;
    private final BitSet bits = new BitSet(SIZE);

    private void add(int... positions) {
        for(int position:positions){
            bits.set(position);
        }
    }

    private boolean mightContain(int... positions) {
        for(int position:positions){
            if(!bits.get(position)){
                return false;
            }
        }
        return true;
    }

    @Test
    void bloomFilterTest() {
        add(1, 4, 7);
        add(2, 4, 8);

        assertTrue(mightContain(1, 4, 7));
        assertTrue(mightContain(2, 4, 8));

        assertFalse(mightContain(1, 5, 8));

        assertTrue(mightContain(1, 4, 8));

        System.out.println(bits);
    }

    @Test
    void hashPositionTest() {
        String sku = "SKU001";
        int hash=sku.hashCode();
        int index=Math.floorMod(hash,10);
        System.out.println("hash = " + hash);
        System.out.println("index = " + index);

        bits.set(index);

        System.out.println(bits);
    }

    private int hash(String value, int prime) {
        int hash = 0;
        for (int i = 0; i < value.length(); i++) {
            hash = hash * prime + value.charAt(i);
        }
        return hash;
    }

    private int[] positions(String sku) {
        return new int[]{
                Math.floorMod(hash(sku, 31), SIZE),
                Math.floorMod(hash(sku, 37), SIZE),
                Math.floorMod(hash(sku, 43), SIZE)
        };
    }

    private void add(String sku) {
        add(positions(sku));
    }

    private boolean mightContain(String sku) {
        return mightContain(positions(sku));
    }

    @Test
    void realBloomFilterTest() {
        add("AB");

        assertTrue(mightContain("AB"));
        assertFalse(mightContain("BA"));

        System.out.println(bits);
    }
}
