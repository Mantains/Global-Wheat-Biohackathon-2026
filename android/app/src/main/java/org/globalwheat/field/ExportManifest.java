package org.globalwheat.field;

import java.util.HashSet;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Index of the members actually written, including useful results from interrupted analyses. */
final class ExportManifest {
    private final String project;
    private final JSONArray records=new JSONArray();
    private final JSONArray tables=new JSONArray();
    private final Set<String> images=new HashSet<>();
    private int analyses;

    ExportManifest(String project) { this.project=project; }

    JSONObject record(Store.Photo p,String image,String mainResult) throws JSONException {
        String workflow="capture_only";
        if (!p.local()) {
            Parameters options=p.options();
            workflow=options.perSpike?"spikelets_per_spike":options.gwhs()?"gwhs_profile":
                    p.full()?"sprout_profile":"single_model";
            analyses++;
        }
        JSONObject record=new JSONObject().put("record_id",p.id()).put("image_id",p.trace().imageId())
                .put("workflow",workflow).put("state",p.state()).put("image_path",image)
                .put("raw_result_path",mainResult).put("steps",new JSONArray());
        images.add(p.trace().imageId());
        records.put(record);
        return record;
    }

    static void step(JSONObject record,String name,String model,String path,Integer spikeId) throws JSONException {
        JSONObject step=new JSONObject().put("step",name).put("model",model)
                .put("status",path.isEmpty()?"no_saved_result":"saved").put("path",path);
        if(spikeId!=null)step.put("spike_id",spikeId);
        record.getJSONArray("steps").put(step);
    }

    void table(String name) { tables.put(name); }

    String json() throws JSONException {
        return new JSONObject().put("schema_version",1).put("project",project)
                .put("photo_count",images.size()).put("analysis_count",analyses)
                .put("analysis_key","record_id").put("photo_key","image_id")
                .put("units",new JSONObject().put("bounding_boxes","pixels").put("area_px","pixels")
                        .put("coordinates","WGS84 decimal degrees").put("coverage_fractions","0 to 1"))
                .put("tables",tables).put("records",records).toString(2);
    }
}
