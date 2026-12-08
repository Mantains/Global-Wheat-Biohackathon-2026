package org.globalwheat.field;

import android.app.AlertDialog;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.view.*;
import android.widget.*;
import java.util.*;
import org.json.*;
import static org.globalwheat.field.Store.Photo;
import static org.globalwheat.field.MainActivity.*;

final class Review {
    final MainActivity a;
    final Set<Long> selected=new HashSet<>();
    boolean countsOnly;
    int pageSize=25;
    Review(MainActivity a) {this.a=a;}
    void clear() { selected.clear();pageSize=25;countsOnly=false; }

    void project() {
        List<Photo> all=new ArrayList<>(),eligible=new ArrayList<>();
        for(Photo p:a.photos) {
            if(p.full()) { if(p.done())all.add(p); }
            else if(!p.state().equals("active"))eligible.add(p);
        }
        LinearLayout tabs=a.row();
        a.flex(tabs,a.button("Profiles",countsOnly?GRAY:WHITE,countsOnly?WHITE:DEEP,()->{countsOnly=false;a.draw(false);}));
        a.gap(tabs,8);
        a.flex(tabs,a.button("All counts",countsOnly?WHITE:GRAY,countsOnly?DEEP:WHITE,()->{countsOnly=true;a.draw(false);}));
        a.block(tabs,8);
        if(countsOnly){a.stats();return;}
        if(!eligible.isEmpty())a.block(a.button("Run full profile on saved photos",GREEN,MINT,()->pick(eligible,true)),12);
        if(all.isEmpty()) {
            a.block(a.text("No completed profiles yet",18,INK,true),20);
            a.block(a.text("Choose Full profile on Capture for new photos, or analyze saved close-ups. The panel updates after all eight passes finish.",15,GRAY,false),8);
            return;
        }
        Set<Long> available=new HashSet<>();
        for(Photo p:all)available.add(p.id());
        selected.retainAll(available);
        List<Photo> subset=new ArrayList<>();
        for(Photo p:all)if(selected.isEmpty() || selected.contains(p.id()))subset.add(p);
        a.block(a.button((selected.isEmpty()?"All "+all.size()+" profiles":subset.size()+" of "+all.size()+" profiles")+"    /    Select photos  ▾",GREEN,WHITE,()->pick(all,false)),10);
        load(subset,false);
    }

    void pick(List<Photo> photos,boolean run) {
        String[] names=new String[photos.size()];
        boolean[] checked=new boolean[photos.size()];
        for(int i=0;i<photos.size();i++) {
            Photo p=photos.get(i);
            names[i]="#"+p.id()+"   "+(p.note().isEmpty()?a.date(p):p.note())+(run?"":"   /   "+p.heads()+" spikelets");
            checked[i]=!run && (selected.isEmpty() || selected.contains(p.id()));
        }
        AlertDialog d=new AlertDialog.Builder(a).setTitle(run?"Profile photos · 8 calls each":"Include in Review")
            .setMultiChoiceItems(names,checked,(dialog,i,on)->checked[i]=on)
            .setNeutralButton("Toggle all",null).setNegativeButton("Cancel",null)
            .setPositiveButton(run?"Run profiles":"Apply",null).show();
        d.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v->{
            boolean all=true;
            for(boolean on:checked)all&=on;
            for(int i=0;i<checked.length;i++){checked[i]=!all;d.getListView().setItemChecked(i,!all);}
        });
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            List<Photo> batch=new ArrayList<>();
            for(int i=0;i<checked.length;i++)if(checked[i])batch.add(photos.get(i));
            if(batch.isEmpty()){a.toast("Select at least one photo.");return;}
            d.dismiss();
            selected.clear();
            if(!run) {
                if(batch.size()!=photos.size())for(Photo p:batch)selected.add(p.id());
                pageSize=25;
                a.draw(false);
            } else {
                a.toast("Preparing "+batch.size()+" profiles");
                io.execute(()->{
                    int added=0;
                    for(Photo p:batch)try {a.db.rerun(p,Parameters.profile());added++;}catch(Exception ignored){}
                    if(added>0)Upload.schedule(a);
                    String message="Queued "+added+" of "+batch.size()+" profiles";
                    a.runOnUiThread(()->{
                        if(!a.isDestroyed()){a.toast(message);a.tab=1;a.draw(false);}
                    });
                });
            }
        });
    }

    void load(List<Photo> photos,boolean single) {
        int generation=a.generation;
        LinearLayout panel=a.column();
        panel.addView(a.text("Reading local results…",14,GRAY,false));
        a.block(panel,12);
        io.execute(()->{
            Distribution totals=new Distribution();
            List<String> rows=new ArrayList<>();
            JSONArray details=null;
            int missing=0;
            List<Photo> ready=new ArrayList<>();
            for(Photo p:photos) {
                if(generation!=a.generation)return;
                try {
                    JSONObject data=new JSONObject(Profile.read(Profile.summary(p.result())));
                    Distribution one=new Distribution();
                    one.add(data);
                    totals.add(data);
                    if(single)details=data.getJSONArray("spikelets");
                    ready.add(p);
                    rows.add(one.areas.size()+" spikelets    "+one.stressed+" stressed    "+one.underdeveloped+" underdeveloped");
                } catch(Exception e) {missing++;}
            }
            int failures=missing;
            JSONArray items=details;
            a.runOnUiThread(()->{
                if(generation!=a.generation || a.isDestroyed())return;
                panel.removeAllViews();
                if(failures>0)panel.addView(a.text(failures+" unreadable profiles excluded",14,RED,true));
                if(ready.isEmpty())return;
                render(panel,totals,single);
                if(single && items!=null) {
                    heading(panel,"Inspect spikelets");
                    for(int i=0;i<items.length();i++) {
                        JSONObject item=items.optJSONObject(i);
                        String info="#"+item.optInt("idx")+"   "+Profile.shortName(item.optString("health"))+"   /   "+
                            Profile.shortName(item.optString("development"))+"   /   "+Profile.shortName(item.optString("symptoms"));
                        row(panel,info,item.optInt("area_px")+" px²   ·   View overlap",()->inspect(item));
                    }
                } else {
                    heading(panel,"Compare photos");
                    for(int i=0;i<Math.min(ready.size(),pageSize);i++) {
                        Photo p=ready.get(i);
                        row(panel,"#"+p.id()+"   "+(p.note().isEmpty()?a.date(p):p.note()),rows.get(i),()->{
                            a.detail=p.id();a.draw(false);
                        });
                    }
                    if(ready.size()>pageSize)panel.addView(a.button("More photos",GREEN,MINT,()->{pageSize+=25;a.draw(true);}));
                }
            });
        });
    }
    void inspect(JSONObject item) {
        StringBuilder text=new StringBuilder("Box [x, y, w, h]  "+item.optJSONArray("bbox")+"\nArea  "+item.optInt("area_px")+" px²");
        if(!item.isNull("score"))text.append(String.format(Locale.US,"\nInstance score  %.3f",item.optDouble("score")));
        for(Profile.Pass pass:Profile.TRAITS) {
            text.append("\n\n").append(pass.title).append("   /   ").append(Profile.shortName(item.optString(pass.id())));
            JSONObject fractions=item.optJSONObject(pass.id()+"_coverage");
            if(fractions!=null)for(String label:pass.classes)
                text.append("\n").append(Profile.shortName(label)).append("   ").append(fractions.isNull(label)?"—":
                    String.format(Locale.US,"%.1f%%",fractions.optDouble(label)*100));
        }
        new AlertDialog.Builder(a).setTitle("Spikelet #"+item.optInt("idx")).setMessage(text)
                .setPositiveButton("Close",null).setNeutralButton("Locate", (d,w)->{
                    a.highlight=item.optInt("idx");a.layer=Profile.Pass.SPIKELETS;a.draw(false);
                }).show();
    }
    void row(LinearLayout panel,String title,String sub,Runnable tap) {
        LinearLayout row=a.column();
        a.round(row,WHITE,14);a.pad(row,14,12);
        row.addView(a.text(title,14,INK,true));
        row.addView(a.text(sub,13,GRAY,false));
        row.setOnClickListener(v->tap.run());
        panel.addView(row);a.gap(panel,6);
    }
    void heading(LinearLayout panel,String label) {
        a.gap(panel,16);panel.addView(a.text(label,17,INK,true));a.gap(panel,8);
    }
    void render(LinearLayout panel,Distribution data,boolean single) {
        int n=data.areas.size();
        LinearLayout hero=a.column();a.round(hero,DEEP,18);a.pad(hero,16,16);
        hero.addView(a.text(single?"PHOTO REVIEW":"PROJECT REVIEW   /   "+data.perPhoto.size()+" PROFILES",12,GOLD,true));
        hero.addView(a.text(n+" spikelets",27,WHITE,true));
        hero.addView(a.text(data.stressed+" stressed   ·   "+data.underdeveloped+" underdeveloped",14,WHITE,false));
        panel.addView(hero);
        if(data.capped>0)panel.addView(a.text(data.capped+" profiles reached the 31-instance limit.",14,RED,true));
        if(n==0){panel.addView(a.text("No spikelets detected. Inspect the mask layers.",14,GRAY,false));return;}
        a.gap(panel,8);
        panel.addView(a.text("Each class must cover over half of a spikelet. "+data.unassigned+
                " have at least one unassigned trait. Percentages include all spikelets.",13,GRAY,false));
        if(!single)panel.addView(a.text("Repeated runs count separately. Tap a photo below to inspect it.",13,GRAY,false));
        for(Profile.Pass pass:Profile.TRAITS)bars(panel,pass.title,data.counts.get(pass),n);
        if(!single)bars(panel,"Spikelets per photo",Distribution.histogram(data.perPhoto),data.perPhoto.size());
        bars(panel,"Mask area (px²)",Distribution.histogram(data.areas),n);
        panel.addView(a.text("Pixel areas depend on framing and resolution. Health describes visible stress only.",13,GRAY,false));
    }
    void bars(LinearLayout panel,String name,Map<String,Integer> bins,int total) {
        heading(panel,name);
        LinearLayout card=a.column();a.round(card,WHITE,16);a.pad(card,14,10);
        for(Map.Entry<String,Integer> e:bins.entrySet()) {
            int n=e.getValue();
            String key=e.getKey();
            LinearLayout label=a.row();
            a.flex(label,a.text(Profile.shortName(key),14,INK,false));
            label.addView(a.text(String.format(Locale.US,"%d    %.1f%%",n,100.0*n/total),13,INK,true));
            card.addView(label);
            ProgressBar bar=new ProgressBar(a,null,android.R.attr.progressBarStyleHorizontal);
            bar.setMax(total);bar.setProgress(n);
            int color=key.equals(Profile.UNKNOWN)?0xff93a49d:key.matches("^(stressed|underdeveloped|black|brown|bleached).*")?0xffbe6c31:GREEN;
            if(key.startsWith("black spotted"))color=0xff9752b1;
            if(key.startsWith("blackened"))color=0xffbd4559;
            if(key.startsWith("bleached"))color=0xffb98a21;
            if(key.startsWith("other"))color=0xff708f8b;
            bar.setProgressTintList(ColorStateList.valueOf(color));
            bar.setProgressBackgroundTintList(ColorStateList.valueOf(MINT));
            card.addView(bar,ViewGroup.LayoutParams.MATCH_PARENT,a.dp(16));
        }
        panel.addView(card);
    }
}
