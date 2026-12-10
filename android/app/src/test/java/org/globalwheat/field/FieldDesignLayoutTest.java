package org.globalwheat.field;

import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class FieldDesignLayoutTest {
    private List<FieldRoute.Stop> stops(String csv,int... saved) throws Exception {
        List<FieldRoute.Stop> result=new ArrayList<>();
        for(FieldPlan.Plot plot:FieldPlan.parse(new StringReader(csv)))
            result.add(new FieldRoute.Stop(plot,saved[result.size()]));
        return result;
    }

    @Test public void showsPhysicalOrderWithoutChangingSerpentineRouteOrCaptureCounts() throws Exception {
        var route=stops("plot_id,plot_number,BLOCK_ID,row,Col,target_images\nA,001,I,1,1,2\nD,004,II,2,3,2\nB,002,II,2,1,1",2,1,3);
        var map=FieldDesignLayout.build(route,"D",3);
        assertEquals(2,map.complete());
        assertEquals(3,map.total());
        assertEquals("001",map.bands().get(0).tiles()[0].number());
        var row=map.bands().get(1);
        assertEquals("II",row.block().name());
        assertEquals(2,row.row());
        assertEquals("002",row.tiles()[0].number());
        assertEquals(3,row.tiles()[0].saved());
        assertNull(row.tiles()[1]);
        assertTrue(row.tiles()[2].current());
        assertFalse(row.tiles()[2].complete());
        assertEquals("D",route.get(1).plot().id());
    }

    @Test public void fallsBackPerBlockForAmbiguousOrMissingPositions() throws Exception {
        var route=stops("plot_id,block,row,column\nC,A,1,1\nX,B,0,1\nB,A,1,1\nY,B,0,2147483647\nW,,,",0,1,0,0,0);
        var bands=FieldDesignLayout.build(route,"",2).bands();
        assertFalse(bands.get(0).block().positioned());
        assertEquals("C",bands.get(0).tiles()[0].id());
        assertEquals("B",bands.get(0).tiles()[1].id());
        assertTrue(bands.get(1).block().positioned());
        assertEquals(2147483647,bands.get(2).firstColumn());
        assertFalse(bands.get(2).first());
        assertEquals("",bands.get(3).block().name());
        assertFalse(bands.get(3).block().positioned());
        assertEquals(4,bands.size());
    }

    @Test public void generatedPlotsWrapAndEmptySessionsHaveNoCurrentTile() throws Exception {
        var route=stops("plot_number,target_images\n001,2\n002,2\n003,2",2,2,2);
        var map=FieldDesignLayout.build(route,"",2);
        assertEquals(3,map.complete());
        assertEquals(2,map.bands().size());
        assertFalse(map.bands().get(1).tiles()[0].current());
        assertNull(map.bands().get(1).tiles()[1]);
        assertEquals(0,FieldDesignLayout.build(new ArrayList<>(),"",1).total());
    }
}
