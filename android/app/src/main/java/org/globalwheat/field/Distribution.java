package org.globalwheat.field;

import java.util.*;
import org.json.*;

/** Small aggregate kept in memory while reviewing a project, independent of bitmap size. */
final class Distribution {
    final Map<Profile.Pass,Map<String,Integer>> counts=new LinkedHashMap<>();
    final List<Integer> areas=new ArrayList<>();
    final List<Integer> perPhoto=new ArrayList<>();
    int capped, unassigned, stressed, underdeveloped;
    Distribution() {
        for(Profile.Pass pass:Profile.TRAITS) {
            Map<String,Integer> bins=new LinkedHashMap<>();
            for(String label:pass.classes)bins.put(label,0);
            bins.put(Profile.UNKNOWN,0);
            counts.put(pass,bins);
        }
    }
    void add(JSONObject summary)throws JSONException {
        JSONArray items=summary.getJSONArray("spikelets");
        perPhoto.add(items.length());
        if(items.length()>=31)capped++;
        for(int i=0;i<items.length();i++) {
            JSONObject item=items.getJSONObject(i);
            boolean unknown=false;
            for(Profile.Pass pass:Profile.TRAITS) {
                Map<String,Integer> bins=counts.get(pass);
                String label=item.optString(pass.id(),Profile.UNKNOWN);
                if(!bins.containsKey(label))label=Profile.UNKNOWN;
                bins.put(label,bins.get(label)+1);
                if(label.equals(Profile.UNKNOWN))unknown=true;
                if(label.equals("stressed wheat spikelet"))stressed++;
                if(label.equals("underdeveloped wheat spikelet"))underdeveloped++;
            }
            if(unknown)unassigned++;
            areas.add(item.getInt("area_px"));
        }
    }
    static Map<String,Integer> histogram(List<Integer> values) {
        Map<String,Integer> bins=new LinkedHashMap<>();
        if(values.isEmpty())return bins;
        int min=Collections.min(values),max=Collections.max(values);
        int step=Math.max(1,(max-min+5)/5);
        for(int lo=min;lo<=max;lo+=step) {
            int hi=Math.min(max,lo+step-1),n=0;
            for(int v:values)if(v>=lo && v<=hi)n++;
            bins.put(lo==hi?""+lo:lo+"–"+hi,n);
        }
        return bins;
    }
}
