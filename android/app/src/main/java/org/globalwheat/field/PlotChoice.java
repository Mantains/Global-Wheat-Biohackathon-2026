package org.globalwheat.field;

import java.util.Locale;
import org.json.JSONObject;

/** A search hit always retains its original position in the sampling route. */
record PlotChoice(int routeIndex, String label, String searchText) {
    static PlotChoice from(int index, FieldRoute.Stop stop, boolean chinese) {
        FieldPlan.Plot plot = stop.plot();
        JSONObject fields = FieldPlan.object(plot.metadata());
        String number = FieldPlan.fieldValue(fields, "plot_number");
        String block = FieldPlan.fieldValue(fields, "block", "block_number", "block_id");
        String accession = FieldPlan.fieldValue(fields, "accession", "accession_id");
        String label = block.isEmpty() ? "" : (chinese ? "区组 " : "Block ") + block + " · ";
        label += (chinese ? "小区 " : "Plot ") + (number.isEmpty() ? plot.id() : number);
        if (!number.isEmpty() && !number.equals(plot.id())) label += " · " + plot.id();
        if (!accession.isEmpty()) label += " · " + accession;
        label += " · " + stop.captured() + "/" + Math.max(1, fields.optInt("target_images", 1))
                + (chinese ? " 张照片" : " photos");
        String keys = String.join("\n", plot.id(), number, block, accession);
        return new PlotChoice(index, label, keys.toLowerCase(Locale.ROOT));
    }

    boolean matches(String query) {
        return searchText.contains(query.trim().toLowerCase(Locale.ROOT));
    }

    @Override public String toString() { return label; }
}
