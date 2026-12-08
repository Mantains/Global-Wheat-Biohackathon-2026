package org.globalwheat.field;
import org.junit.Test;
import static org.junit.Assert.*;

public class ParametersTest {
    @Test public void stableLegacyAndTargets() throws Exception {
        assertEquals("prompt=wheat%20head&imgsz=1008&confidence_threshold=0.31",Parameters.read(Gateway.SAM,"{}").query());
        Parameters ear=Parameters.defaults(Gateway.SPROUT).target("wheat spikelet");
        assertEquals("prompt=wheat%20spikelet",ear.query());
        assertEquals("22 spikelets",ear.countLabel(22));
        assertNotEquals(ear.group(),Parameters.defaults(Gateway.SPROUT).group());
        assertEquals(ear.query(),Parameters.read(ear.model,ear.json()).query());
    }
    @Test public void valuesAreEncodedAndRestrictedToModel() {
        Parameters p=new Parameters(Gateway.WEVIS,"ear & head",0.9,784,17,"","");
        assertEquals("prompt=ear%20%26%20head&max_instances=17",p.query());
        assertThrows(IllegalArgumentException.class,()->new Parameters(Gateway.WEVIS,"x",0,672,101,"",""));
        assertThrows(IllegalArgumentException.class,()->new Parameters(Gateway.SAM,"x",1.01,672,1,"",""));
        assertThrows(IllegalArgumentException.class,()->new Parameters(Gateway.SAM,"x",0.4,800,1,"",""));
        assertThrows(IllegalArgumentException.class,()->Parameters.defaults(Gateway.SPROUT).target(""));
    }
    @Test public void geometryIsPerPhoto() {
        String box=Parameters.geometry("[[10,12,10,5,1]]",true,20,20);
        String point=Parameters.geometry("[[12,3,0]]",false,20,20);
        Parameters p=new Parameters(Gateway.SAM,"",0.4,896,64,box,point);
        assertEquals(p.query(),Parameters.read(p.model,p.json()).query());
        assertFalse(p.query().contains("prompt"));
        assertTrue(p.query().contains("boxes=%5B"));
        assertThrows(IllegalArgumentException.class,()->Parameters.geometry("[[1,2,3,4,0]]",true,3,3));
        assertThrows(IllegalArgumentException.class,()->Parameters.geometry("[[1,2,2]]",false,10,10));
    }
}
