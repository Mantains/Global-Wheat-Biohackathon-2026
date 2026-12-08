package org.globalwheat.field;

import org.json.*;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class CropDataTest {
    @Test public void cropsRoundOutwardAndStayInsideSource() throws Exception {
        assertEquals(new CropData.Bounds(0,1,4,6),CropData.bounds(new JSONArray("[-0.2,1.3,4.4,6]"),4,6));
        assertEquals(new CropData.Bounds(1,2,4,5),CropData.bounds(new JSONArray("[1.1,2.2,2,2]"),8,8));
        for(String bad:new String[]{"[4,0,1,1]","[0,0,0,3]","[-4,1,1,1]","[1,2]","[null,1,2,2]"})
            assertNull(CropData.bounds(new JSONArray(bad),4,6));
    }
    @Test public void maskUsesColumnMajorOrderAndRejectsBadSizes() throws Exception {
        JSONObject item=new JSONObject("{rle:{size:[2,3],counts:'411'}}");
        BitSet bits=CropData.mask(item,3,2);
        assertEquals(1,bits.cardinality());
        assertTrue(bits.get(2*2+0));
        assertNull(CropData.mask(item,2,3));
        item.getJSONObject("rle").put("counts","99");
        assertNull(CropData.mask(item,3,2));
    }
    @Test public void overlapDoesNotChangeTheInstance() {
        BitSet instance=Prediction.maskBits("04",2,2);
        assertEquals("50.0%",CropData.tipOverlap(instance,Prediction.maskBits("022",2,2)));
        assertEquals(4,instance.cardinality());
        assertEquals("Unavailable",CropData.tipOverlap(instance,null));
        assertEquals("Unavailable",CropData.tipOverlap(new BitSet(),instance));
    }
    @Test public void rawAttributesFollowIdAndKeepDistinctLabels() throws Exception {
        Map<Integer,JSONObject> byId=CropData.byId(new JSONArray("[{idx:8},{idx:3,attributes:['A','B','A',' ']}]"));
        assertEquals("A · B",CropData.attributes(byId.get(3)));
        assertEquals("",CropData.attributes(byId.get(8)));
        assertEquals("",CropData.attributes(byId.get(2)));
    }
}
