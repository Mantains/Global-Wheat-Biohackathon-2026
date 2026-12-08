package org.globalwheat.field;

import java.util.Arrays;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class ReviewTest {
    @Test public void maskWinsOverBoxAndKeepsOriginalId() {
        // A 3 by 2 image. The mask covers (2, 0), in column-major order.
        List<Prediction.Head> objects=Arrays.asList(
            new Prediction.Head(8,1,0,2,2,null,null),
            new Prediction.Head(73,0,0,3,2,0.9,"411"));
        assertEquals(73,Prediction.pick(objects,2,2.1f,0.2f));
        assertEquals(8,Prediction.pick(objects,2,2.1f,1.1f));
        assertEquals(-1,Prediction.pick(objects,2,3f,1f));
    }
    @Test public void zeroAndUnscoredDetectionsAreBrowsable()throws Exception {
        Prediction data=new Prediction("{\"model\":\"local\",\"objects\":[]}",4,3);
        assertEquals(-1,Prediction.pick(data.heads,3,2,1));
        data.heads.add(new Prediction.Head(0,1,1,2,2,null,null));
        assertEquals(0,Prediction.pick(data.heads,3,1,1));
        assertEquals(-1,Prediction.pick(data.heads,3,0,0));
    }
}
