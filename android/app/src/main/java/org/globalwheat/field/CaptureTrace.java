package org.globalwheat.field;

import org.json.JSONException;
import org.json.JSONObject;

/** Immutable capture context shared by an image and subsequent analyses of it. */
record CaptureTrace(String imageId, String projectId, String sessionId, String plotId,
                    FieldSite projectSite, FieldSite sessionSite, FieldSite plotSite, FieldSite imageSite,
                    CaptureMetadata metadata, String origin, String note, long captureNumber) {
    String displayLabel() { return TraceIds.displayLabel(projectId,sessionId,plotId,captureNumber); }
    CaptureTrace numbered(long number) {
        return new CaptureTrace(imageId,projectId,sessionId,plotId,projectSite,sessionSite,plotSite,imageSite,
                metadata,origin,note,number);
    }
    String plotUid() { return TraceIds.plotUid(projectId,sessionId,plotId); }
    String imageStem() {
        String stem=TraceIds.imageStem(projectId,sessionId,plotId,captureNumber);
        return captureNumber>0 ? stem : stem+"_unnumbered";
    }
    FieldSite site() { return imageSite != null ? imageSite : plotSite != null ? plotSite : sessionSite != null ? sessionSite : projectSite; }
    String siteLevel() {
        if (imageSite != null) return "image";
        if (plotSite != null) return "plot";
        if (sessionSite != null) return "session";
        return projectSite == null ? "" : "project";
    }

    String pack() {
        try {
            return new JSONObject().put("captureNumber",captureNumber).put("imageId",imageId).put("project",projectId).put("session",sessionId)
                    .put("plot",plotId).put("origin",origin).put("note",note).put("capture",metadata.json())
                    .put("projectSite",projectSite == null ? null : projectSite.json())
                    .put("sessionSite",sessionSite == null ? null : sessionSite.json())
                    .put("plotSite",plotSite == null ? null : plotSite.json())
                    .put("imageSite",imageSite == null ? null : imageSite.json()).toString();
        } catch (JSONException e) { throw new IllegalArgumentException("Invalid capture metadata",e); }
    }

    static CaptureTrace read(String json) {
        try {
            JSONObject o = new JSONObject(json);
            return new CaptureTrace(o.getString("imageId"),o.getString("project"),o.getString("session"),
                    o.getString("plot"),FieldSite.read(o.optJSONObject("projectSite")),FieldSite.read(o.optJSONObject("sessionSite")),
                    FieldSite.read(o.optJSONObject("plotSite")),FieldSite.read(o.optJSONObject("imageSite")),CaptureMetadata.read(o.getJSONObject("capture")),o.getString("origin"),o.optString("note"),o.optLong("captureNumber"));
        } catch (JSONException e) { throw new IllegalStateException("Unreadable capture metadata",e); }
    }

    static CaptureTrace legacy(String imageId,String project,String session,String plot,String plotMetadata) {
        return new CaptureTrace(imageId,project,session,plot,null,null,FieldSite.fromPlot(plotMetadata),null,CaptureMetadata.unknown(),"legacy_at_upgrade","",0);
    }
}
