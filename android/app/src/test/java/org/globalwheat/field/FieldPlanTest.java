package org.globalwheat.field;
import java.io.StringReader;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class FieldPlanTest {
    @Test public void preservesOrderIdentifiersAndQuotedMetadata() throws Exception {
        List<FieldPlan.Plot> rows=FieldPlan.parse(new StringReader("\ufeffplot_number,block,treatment\r\n003,A,\"Variety, 2\"\r\n001,A,\"Line\n2\"\r\n"));
        assertEquals("003",rows.get(0).id());
        assertEquals("001",rows.get(1).id());
        assertEquals("Variety, 2",new org.json.JSONObject(rows.get(0).metadata()).getString("treatment"));
        assertEquals("Line\n2",new org.json.JSONObject(rows.get(1).metadata()).getString("treatment"));
    }
    @Test public void displaysTheBlockAndPrintedPlotNumberTogether() throws Exception {
        FieldPlan.Plot plot=FieldPlan.parse(new StringReader("plot_id,plot_number,BLOCK\nTrial-A,007,B2")).get(0);
        assertEquals("Block B2 · Plot 007",FieldPlan.position(plot.id(),plot.metadata(),false));
        assertEquals("区组 B2 · 小区 007",FieldPlan.position(plot.id(),plot.metadata(),true));
        assertEquals("Block B4 · Plot 003",FieldPlan.position("003","{\"block_id\":\"B4\"}",false));
        assertEquals("Plot 003",FieldPlan.position("003","{\"rep\":\"1\"}",false));
        assertEquals("",FieldPlan.position("","",false));
    }

    @Test public void rejectsInvalidDesignBeforeReplacement() {
        for(String csv:new String[]{"id\na","plot_id\n","plot_id\nA\nA","plot_id,block\n,1","plot_id,plot_id\na,b","plot_id,block\na,b,c"})
            assertThrows(IllegalArgumentException.class,()->FieldPlan.parse(new StringReader(csv)));
    }

    @Test public void targetsAndSitesAreOptionalAndUseCanonicalMetadataKeys() throws Exception {
        List<FieldPlan.Plot> plots=FieldPlan.parse(new StringReader(
                "plot_id,TARGET_IMAGES,Latitude,Longitude,treatment\nA,3,0,-179.5,wet\nB,,,,dry\n"));
        assertEquals(3,plots.get(0).target());
        assertEquals(new FieldSite(0,-179.5),FieldSite.fromPlot(plots.get(0).metadata()));
        assertEquals(3,plots.get(1).target());
        assertEquals(3,FieldPlan.parse(new StringReader("plot_id\nA")).get(0).target());
        assertEquals(1,new FieldPlan.Plot("legacy","{}").target());
        assertNull(FieldSite.fromPlot(plots.get(1).metadata()));
        FieldPlan.Plot changed=FieldPlan.settings(plots.get(0),"2","","");
        assertEquals(2,changed.target());
        assertNull(FieldSite.fromPlot(changed.metadata()));
        assertEquals("wet",new org.json.JSONObject(changed.metadata()).getString("treatment"));
        for (String invalid:new String[]{"0,,","2.5,,","1,,10","2,NaN,0","2,0,181"}) {
            assertThrows(IllegalArgumentException.class,()->FieldPlan.parse(new StringReader(
                    "plot_id,target_images,latitude,longitude\nA,"+invalid)));
        }
    }

    @Test public void manualSequencePreservesPrefixPaddingAndTarget() {
        List<FieldPlan.Plot> plots=FieldPlan.sequential("R-","098","3","4");
        assertEquals("R-098",plots.get(0).id());
        assertEquals("R-100",plots.get(2).id());
        assertEquals(4,plots.get(2).target());
        assertThrows(IllegalArgumentException.class,()->FieldPlan.sequential("","01","0","3"));
    }
}
