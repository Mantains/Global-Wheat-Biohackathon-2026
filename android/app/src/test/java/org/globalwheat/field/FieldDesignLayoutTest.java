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
        var map=FieldDesignLayout.build(route);
        assertEquals(2,map.complete());
        assertEquals(3,map.total());
        assertEquals("001",map.blocks().get(0).tiles().get(0).number());
        var block=map.blocks().get(1);
        assertEquals("II",block.name());
        assertTrue(block.positioned());
        assertEquals("002",block.tiles().get(0).number());
        assertEquals(3,block.tiles().get(0).saved());
        assertEquals(new FieldDesignLayout.Position(2,3),block.tiles().get(1).position());
        assertEquals("D",route.get(1).plot().id());
    }

    @Test public void fallsBackPerBlockForAmbiguousOrMissingPositions() throws Exception {
        var route=stops("plot_id,block,row,column\nC,A,1,1\nX,B,0,1\nB,A,1,1\nY,B,0,2147483647\nW,,,",0,1,0,0,0);
        var blocks=FieldDesignLayout.build(route).blocks();
        assertFalse(blocks.get(0).positioned());
        assertEquals("C",blocks.get(0).tiles().get(0).id());
        assertEquals("B",blocks.get(0).tiles().get(1).id());
        assertTrue(blocks.get(1).positioned());
        assertEquals(2147483647,blocks.get(1).tiles().get(1).position().column());
        assertEquals("",blocks.get(2).name());
        assertFalse(blocks.get(2).positioned());
    }

    @Test public void unpositionedPlotsKeepTheirOrderAndEmptySessionsHaveNoBlocks() throws Exception {
        var route=stops("plot_number,target_images\n001,2\n002,2\n003,2",2,2,2);
        var map=FieldDesignLayout.build(route);
        assertEquals(3,map.complete());
        assertEquals("003",map.blocks().get(0).tiles().get(2).number());
        assertTrue(FieldDesignLayout.build(List.of()).blocks().isEmpty());
    }
}
