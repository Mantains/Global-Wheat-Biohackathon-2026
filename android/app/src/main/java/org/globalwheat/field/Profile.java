package org.globalwheat.field;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import org.json.*;

/** One normalized image, multiple model passes and a local instance-to-class intersection. */
final class Profile {
    enum Pass {
        SPIKELETS("Spikelets","wheat spikelet"),
        DEVELOPMENT("Development","underdeveloped wheat spikelet","normally developed wheat spikelet"),
        HEALTH("Health","healthy wheat spikelet","stressed wheat spikelet"),
        SYMPTOMS("Symptoms","green wheat spikelet","bleached wheat spikelet","black spotted wheat spikelet",
                "brown wheat spikelet","blackened wheat spikelet"),
        SPOTS("Black spots","black spotted wheat spikelet","other wheat spikelet"),
        PEDUNCLE("Peduncle","wheat peduncle"),
        HEADS("Heads","wheat head"),
        TERMINAL("Tip · experimental","terminal wheat spikelet","other wheat spikelet");

        final String title;
        final String[] classes;
        Pass(String title,String... classes) { this.title=title;this.classes=classes; }
        String id() { return name().toLowerCase(Locale.ROOT); }
        String model() { return this==SPIKELETS || this==HEADS?Gateway.SPROUT:"sprout2-semantic"; }
        String prompt() { return String.join(", ",classes); }
        URL url() throws IOException {
            return new URL("https://api.global-wheat.com/models/"+model()+"/predict/upload?prompt="+
                    URLEncoder.encode(prompt(),"UTF-8").replace("+","%20"));
        }
        File file(File base) { return this==SPIKELETS ? base : new File(base+"."+id()+".json"); }
        boolean trait() { return this==HEALTH || this==DEVELOPMENT || this==SYMPTOMS || this==SPOTS; }
    }
    static final Pass[] TRAITS={Pass.HEALTH,Pass.DEVELOPMENT,Pass.SYMPTOMS,Pass.SPOTS};
    static final String UNKNOWN="Unassigned";
    static File summary(File base) { return new File(base+".profile.json"); }
    static void remove(File base) {
        for(Pass pass:Pass.values()) {
            pass.file(base).delete();
            new File(pass.file(base)+".tmp").delete();
        }
        File symptom = GwhsProfile.symptomFile(base);
        symptom.delete();
        new File(symptom + ".tmp").delete();
        summary(base).delete();
        new File(summary(base)+".tmp").delete();
    }
    interface Request { String fetch(Pass pass) throws IOException; }
    static void completePass(Pass pass,File base,int width,int height,Request request)
            throws IOException,JSONException {
        completePass(pass.model(), pass.file(base), width, height, () -> request.fetch(pass));
    }

    interface Fetch { String fetch() throws IOException; }

    static void completePass(String model, File file, int width, int height, Fetch request)
            throws IOException, JSONException {
        if (file.isFile()) return;
        String raw = request.fetch();
        Prediction prediction = new Prediction(raw,width,height);
        if (!model.equals(prediction.model)) throw new JSONException("Unexpected model");
        write(file,raw);
    }
    static String read(File file) throws IOException {
        return new String(Files.readAllBytes(file.toPath()),StandardCharsets.UTF_8);
    }
    static void write(File file,String data) throws IOException {
        File tmp=new File(file+".tmp");
        Files.write(tmp.toPath(),data.getBytes(StandardCharsets.UTF_8));
        Files.move(tmp.toPath(),file.toPath(),StandardCopyOption.REPLACE_EXISTING);
    }
    static String shortName(String label) {
        if(label==null || label.isEmpty())return UNKNOWN;
        String s=label.replace(" wheat spikelet","").replace("normally developed","normal");
        return Character.toUpperCase(s.charAt(0))+s.substring(1);
    }
    static String classification(int[] counts,int area,String[] classes) {
        if(area>0)for(int i=0;i<counts.length;i++)if(counts[i]*2>area)return classes[i];
        return UNKNOWN;
    }
    static JSONObject analyze(File base,int w,int h) throws IOException,JSONException {
        Prediction instances=new Prediction(read(base),w,h);
        JSONObject result=new JSONObject().put("version",1).put("width",w).put("height",h)
                .put("rule","class intersection / spikelet area > 0.5");
        JSONArray items=new JSONArray(),passes=new JSONArray();
        result.put("spikelets",items).put("passes",passes);
        // Keep individual pixel lists, including pixels shared by overlapping instance masks.
        List<int[]> coordinates=new ArrayList<>();
        int[] pixels=new int[w*h];
        for(Prediction.Head head:instances.heads) {
            Arrays.fill(pixels,0);
            if(head.mask()!=null)Prediction.decode(head.mask(),w,h,pixels,1);
            int area=0;
            for(int pixel:pixels)area+=pixel;
            int[] positions=new int[area];
            for(int i=0,n=0;i<pixels.length;i++)if(pixels[i]!=0)positions[n++]=i;
            coordinates.add(positions);
            JSONObject obj=new JSONObject().put("idx",head.idx()).put("area_px",area)
                    .put("bbox",new JSONArray().put(head.x()).put(head.y()).put(head.w()).put(head.h()))
                    .put("score",head.score()==null?JSONObject.NULL:head.score());
            if(head.h()>0)obj.put("bbox_ratio",head.w()/head.h());
            items.put(obj);
        }
        for(Pass pass:Pass.values()) {
            String raw=read(pass.file(base));
            Prediction data=new Prediction(raw,w,h);
            if(!pass.model().equals(data.model))throw new JSONException("Unexpected model for "+pass.id());
            JSONArray objects=new JSONObject(raw).getJSONArray("objects");
            passes.put(new JSONObject().put("task",pass.id()).put("prompt",pass.prompt())
                    .put("model",data.model).put("objects",objects.length()));
            if(!pass.trait())continue;
            int[][] hits=new int[items.length()][pass.classes.length];
            for(int k=0;k<data.heads.size();k++) {
                Prediction.Head mask=data.heads.get(k);
                String category=objects.getJSONObject(k).getString("category");
                int cls=Arrays.asList(pass.classes).indexOf(category);
                if(cls<0 || mask.mask()==null)throw new JSONException("Missing or unexpected class mask");
                Arrays.fill(pixels,0);
                Prediction.decode(mask.mask(),w,h,pixels,1);
                for(int i=0;i<hits.length;i++)
                    for(int pos:coordinates.get(i))hits[i][cls]+=pixels[pos];
            }
            for(int i=0;i<hits.length;i++) {
                int area=coordinates.get(i).length;
                JSONObject fractions=new JSONObject();
                for(int j=0;j<pass.classes.length;j++)
                    fractions.put(pass.classes[j],area==0?JSONObject.NULL:(double)hits[i][j]/area);
                items.getJSONObject(i).put(pass.id(),classification(hits[i],area,pass.classes))
                        .put(pass.id()+"_coverage",fractions);
            }
        }
        return result;
    }
    static String csvHeader() {
        StringBuilder s=new StringBuilder("photo_id,idx,x,y,width,height,area_px,bbox_ratio,score");
        for(Pass p:TRAITS) {
            s.append(',').append(p.id());
            for(String label:p.classes)s.append(',').append(p.id()).append('_')
                    .append(shortName(label).toLowerCase(Locale.ROOT).replace(' ','_')).append("_fraction");
        }
        return s.append(",record_id\r\n").toString();
    }
    static void csv(StringBuilder out,long id,JSONObject summary)throws JSONException {
        JSONArray items=summary.getJSONArray("spikelets");
        for(int i=0;i<items.length();i++) {
            JSONObject item=items.getJSONObject(i);
            out.append(id).append(',').append(item.getInt("idx"));
            for(int j=0;j<4;j++)out.append(',').append(item.getJSONArray("bbox").getDouble(j));
            for(String key:new String[]{"area_px","bbox_ratio","score"})
                out.append(',').append(item.isNull(key)?"":item.get(key));
            for(Pass p:TRAITS) {
                out.append(',').append(item.getString(p.id()));
                JSONObject fractions=item.getJSONObject(p.id()+"_coverage");
                for(String label:p.classes)out.append(',').append(fractions.isNull(label)?"":fractions.get(label));
            }
            out.append(',').append(id).append("\r\n");
        }
    }
}
