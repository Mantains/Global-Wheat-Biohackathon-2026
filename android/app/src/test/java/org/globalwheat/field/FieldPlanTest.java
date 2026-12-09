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
    @Test public void rejectsInvalidDesignBeforeReplacement() {
        for(String csv:new String[]{"id\na","plot_id\n","plot_id\nA\nA","plot_id,block\n,1","plot_id,plot_id\na,b","plot_id,block\na,b,c"})
            assertThrows(IllegalArgumentException.class,()->FieldPlan.parse(new StringReader(csv)));
    }
}
