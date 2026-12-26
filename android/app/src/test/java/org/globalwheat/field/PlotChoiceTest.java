package org.globalwheat.field;

import org.junit.Test;
import static org.junit.Assert.*;

public class PlotChoiceTest {
    @Test public void searchesIdentifiersWithoutMatchingProgressOrTranslatedLabels() {
        FieldPlan.Plot plot = new FieldPlan.Plot("Z-999",
                "{\"block_id\":\"B2\",\"accession_id\":\"ACC-027\",\"plot_number\":\"009\",\"target_images\":3}");
        PlotChoice choice = PlotChoice.from(457, new FieldRoute.Stop(plot, 1), false);
        assertEquals(457, choice.routeIndex());
        assertTrue(choice.label().contains("1/3"));
        assertTrue(choice.matches(" acc-027 "));
        assertTrue(choice.matches("z-999"));
        assertTrue(choice.matches("B2"));
        assertTrue(choice.matches("009"));
        assertFalse(choice.matches("1"));
        assertFalse(choice.matches("photos"));
        assertFalse(choice.matches("Plot"));
    }
}
