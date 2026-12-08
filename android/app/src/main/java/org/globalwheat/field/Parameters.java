package org.globalwheat.field;

import java.net.URLEncoder;
import java.io.UnsupportedEncodingException;
import java.util.*;
import org.json.*;

final class Parameters {
    static final String[] MODELS={Gateway.SPROUT,Gateway.SAM,Gateway.WEVIS};
    static final int[] SIZES={672,784,896,1008};
    final String model, prompt, boxes, points;
    final boolean full;
    static Parameters profile() {
        return new Parameters(Gateway.SPROUT,"wheat spikelet",0.31,1008,64,"","",true);
    }
    final double threshold;
    final int size, limit;

    static String title(String id) {
        if(Gateway.SAM.equals(id))return "SAM 3.1";
        if(Gateway.WEVIS.equals(id))return "WeVisOne";
        return "SPROUT 2";
    }
    static Parameters defaults(String model) { return read(model,"{}"); }
    static Parameters read(String model,String json) {
        try {
            JSONObject obj=new JSONObject(json);
            if(obj.optBoolean("full_profile",false))return profile();
            return new Parameters(model,obj.optString("prompt",obj.has("boxes")||obj.has("points")?"":"wheat head"),
                    obj.optDouble("confidence_threshold",0.31),obj.optInt("imgsz",1008),
                    obj.optInt("max_instances",64),obj.optString("boxes",""),obj.optString("points",""));
        } catch(JSONException e) { throw new IllegalArgumentException("Invalid parameter data"); }
    }
    Parameters(String model,String prompt,double threshold,int size,int limit,String boxes,String points) {
        this(model,prompt,threshold,size,limit,boxes,points,false);
    }
    private Parameters(String model,String prompt,double threshold,int size,int limit,String boxes,String points,boolean full) {
        this.full=full;
        if(!Arrays.asList(MODELS).contains(model))throw new IllegalArgumentException("Unknown model");
        this.model=model;
        this.prompt=prompt.trim();
        this.threshold=threshold;
        this.size=size;
        this.limit=limit;
        this.boxes=boxes;
        this.points=points;
        boolean sam=model.equals(Gateway.SAM);
        int max=sam?200:120;
        if(this.prompt.codePointCount(0,this.prompt.length())>max)
            throw new IllegalArgumentException("Prompt exceeds "+max+" characters.");
        if(this.prompt.isEmpty() && (!sam || (boxes.isEmpty() && points.isEmpty())))
            throw new IllegalArgumentException("Enter a target or add a SAM example.");
        if(sam && (!(threshold>=0 && threshold<=1) || Arrays.binarySearch(SIZES,size)<0))
            throw new IllegalArgumentException("Use a threshold from 0 to 1 and a listed size.");
        if(model.equals(Gateway.WEVIS) && (limit<1 || limit>100))
            throw new IllegalArgumentException("Maximum instances must be between 1 and 100.");
    }
    // Per-photo coordinates refer to the normalized JPEG, never to the camera sensor.
    static String geometry(String input,boolean box,int w,int h) {
        if(input.trim().isEmpty())return "";
        try {
            JSONArray a=new JSONArray(input.trim());
            if(a.length()==0)return "";
            for(int i=0;i<a.length();i++) {
                JSONArray item=a.getJSONArray(i);
                int n=box?4:2;
                if(item.length()!=n && item.length()!=n+1)throw new JSONException("length");
                for(int j=0;j<item.length();j++)if(!(item.get(j) instanceof Number))throw new JSONException("number");
                double x=item.getDouble(0),y=item.getDouble(1);
                if(x<0 || y<0 || x>=w || y>=h)throw new JSONException("position");
                if(box) {
                    double width=item.getDouble(2),height=item.getDouble(3);
                    if(width<=0 || height<=0 || x+width>w || y+height>h)throw new JSONException("size");
                }
                if(item.length()>n && item.getDouble(n)!=0 && item.getDouble(n)!=1)throw new JSONException("label");
            }
            return a.toString();
        } catch(JSONException e) {
            throw new IllegalArgumentException("Check "+(box?"boxes":"points")+" and labels for this "+w+" × "+h+" image.");
        }
    }
    private Map<String,Object> fields() {
        Map<String,Object> m=new LinkedHashMap<>();
        if(!prompt.isEmpty())m.put("prompt",prompt);
        if(model.equals(Gateway.SAM)) {
            m.put("imgsz",size);
            m.put("confidence_threshold",threshold);
            if(!boxes.isEmpty())m.put("boxes",boxes);
            if(!points.isEmpty())m.put("points",points);
        }
        if(model.equals(Gateway.WEVIS))m.put("max_instances",limit);
        return m;
    }
    String json() {
        try {
            JSONObject obj=new JSONObject(fields());
            if(full)obj.put("full_profile",true);
            if(!boxes.isEmpty())obj.put("boxes",new JSONArray(boxes));
            if(!points.isEmpty())obj.put("points",new JSONArray(points));
            return obj.toString();
        } catch(JSONException e) { throw new IllegalArgumentException("Invalid geometry"); }
    }
    String query() {
        StringJoiner query=new StringJoiner("&");
        try {
            for(Map.Entry<String,Object> e:fields().entrySet())
                query.add(e.getKey()+"="+URLEncoder.encode(e.getValue().toString(),"UTF-8").replace("+","%20"));
        } catch(UnsupportedEncodingException impossible) { throw new AssertionError(impossible); }
        return query.toString();
    }
    Parameters target(String value) {
        return new Parameters(model,value,threshold,size,limit,"","");
    }
    String group() {
        return prompt.isEmpty()?"Examples only":prompt.toLowerCase(Locale.ROOT);
    }
    String countLabel(int n) {
        if(group().equals("wheat spikelet"))return n+(n==1?" spikelet":" spikelets");
        if(group().equals("wheat head"))return n+(n==1?" head":" heads");
        return n+(n==1?" match":" matches");
    }
    String summary() {
        if(full)return "Full profile  /  SPROUT 2  /  8 passes";
        String target=prompt.isEmpty()?"Examples only":prompt;
        if(model.equals(Gateway.SAM))return target+"  /  "+size+" px  /  ≥ "+threshold+
                (boxes.isEmpty() && points.isEmpty()?"":"  /  examples");
        return target+"  /  max "+(model.equals(Gateway.SPROUT)?31:limit);
    }
}
