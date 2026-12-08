package org.globalwheat.field;

import org.json.*;
import java.util.*;

/** In-memory geometry and optional raw annotations, keyed by detection ID. */
final class CropData {
    record Bounds(int left,int top,int right,int bottom) {}
    static Bounds bounds(JSONArray box,int width,int height) {
        if(box==null || box.length()!=4)return null;
        double x=box.optDouble(0),y=box.optDouble(1),w=box.optDouble(2),h=box.optDouble(3);
        if(!Double.isFinite(x)||!Double.isFinite(y)||!Double.isFinite(w)||!Double.isFinite(h)||w<=0||h<=0)return null;
        int l=Math.max(0,(int)Math.floor(x)),t=Math.max(0,(int)Math.floor(y));
        int r=Math.min(width,(int)Math.ceil(x+w)),b=Math.min(height,(int)Math.ceil(y+h));
        return r>l && b>t?new Bounds(l,t,r,b):null;
    }
    static BitSet mask(JSONObject item,int w,int h) {
        if(item==null)return null;
        JSONObject rle=item.optJSONObject("rle");
        if(rle==null)return null;
        JSONArray size=rle.optJSONArray("size");
        if(size==null || size.optInt(0)!=h || size.optInt(1)!=w)return null;
        try {return Prediction.maskBits(rle.getString("counts"),w,h);}
        catch(Exception ignored){return null;}
    }
    static Map<Integer,JSONObject> byId(JSONArray objects) {
        Map<Integer,JSONObject> map=new HashMap<>();
        for(int i=0;i<objects.length();i++) {
            JSONObject obj=objects.optJSONObject(i);
            if(obj!=null && obj.has("idx"))map.put(obj.optInt("idx"),obj);
        }
        return map;
    }
    static String attributes(JSONObject object) {
        if(object==null)return "";
        JSONArray attributes=object.optJSONArray("attributes");
        Set<String> values=new LinkedHashSet<>();
        if(attributes!=null)for(int j=0;j<attributes.length();j++) {
            String value=attributes.optString(j,"").trim();
            if(!value.isEmpty())values.add(value);
        }
        return String.join(" · ",values);
    }
    static String tipOverlap(BitSet instance,BitSet tip) {
        if(tip==null||instance==null||instance.isEmpty())return "Unavailable";
        int area=instance.cardinality();
        BitSet overlap=(BitSet)instance.clone();
        overlap.and(tip);
        return String.format(Locale.US,"%.1f%%",100.0*overlap.cardinality()/area);
    }
}
