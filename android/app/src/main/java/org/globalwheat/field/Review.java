package org.globalwheat.field;

import android.app.AlertDialog;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import java.util.*;
import org.json.*;
import static org.globalwheat.field.Store.Photo;
import static org.globalwheat.field.MainActivity.*;

/** Reads saved results only. Capture and Queue own all inference and record changes. */
final class Review {
    static final String HEAD="wheat head", SPIKE="wheat spikelet";
    static final int IMAGE=0, LIST=1, TRAITS=2;
    final MainActivity a;
    final Set<Long> selected=new HashSet<>();
    String target="";
    int section,projectY,photoY,pageSize=30,restoreY;
    int projectTab;
    Profile.Pass previousLayer=Profile.Pass.SPIKELETS;
    Review(MainActivity a) {this.a=a;}
    void clear() {
        selected.clear();pageSize=30;target="";projectTab=0;projectY=photoY=restoreY=0;
        a.highlight=-1;a.layerRecord=-1;
    }
    void save(Bundle out) {
        out.putString("targetGroup",target);
        out.putLongArray("included",selected.stream().mapToLong(Long::longValue).toArray());
        out.putInt("reviewSection",section);out.putInt("projectTab",projectTab);
        out.putInt("projectY",projectY);out.putInt("photoY",photoY);
        out.putInt("reviewPage",pageSize);
        out.putInt("reviewY",a.tab==2?a.scroll.getScrollY():projectY);
        out.putInt("focusId",a.highlight);out.putLong("layerRecord",a.layerRecord);
        out.putString("layer",a.layer.name());out.putString("previousLayer",previousLayer.name());
    }
    void restore(Bundle in) {
        target=in.getString("targetGroup","");
        long[] ids=in.getLongArray("included");
        if(ids!=null)for(long id:ids)selected.add(id);
        section=in.getInt("reviewSection");projectTab=in.getInt("projectTab");
        projectY=in.getInt("projectY");photoY=in.getInt("photoY");pageSize=in.getInt("reviewPage",30);
        restoreY=in.getInt("reviewY");
        a.highlight=in.getInt("focusId",-1);a.layerRecord=in.getLong("layerRecord",-1);
        a.layer=Profile.Pass.valueOf(in.getString("layer","SPIKELETS"));
        previousLayer=Profile.Pass.valueOf(in.getString("previousLayer","SPIKELETS"));
    }
    void rememberProject(){projectY=restoreY=a.scroll.getScrollY();}
    void restoreScroll(ScrollView scroll,int y) {
        restoreY=Math.max(restoreY,y);
        if(restoreY<=0)return;
        // The list is attached after JSON parsing. Wait for content to be measured
        // before restoring an offset, including on a sleeping or rotating device.
        View content=scroll.getChildAt(0);
        content.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            public void onLayoutChange(View v,int l,int t,int r,int b,int ol,int ot,int or,int ob) {
                if(scroll!=a.scroll || restoreY<=0) {v.removeOnLayoutChangeListener(this);return;}
                if(b-t<=scroll.getHeight())return;
                int desired=restoreY;
                scroll.scrollTo(0,desired);
                if(scroll.getScrollY()==desired) {
                    restoreY=0;v.removeOnLayoutChangeListener(this);
                }
            }
        });
        scroll.post(()->{
            if(scroll==a.scroll && restoreY>0 && content.getHeight()>scroll.getHeight()) {
                scroll.scrollTo(0,restoreY);
                if(scroll.getScrollY()==restoreY)restoreY=0;
            }
        });
    }
    void redraw(int y){restoreY=y;a.draw(false);}
    void back() {
        if(a.highlight>=0) {
            a.highlight=-1;a.layer=previousLayer;
            redraw(photoY);
        } else {
            a.detail=0;a.layerRecord=-1;
            redraw(projectY);
        }
    }
    void open(Photo p,int view) {
        if(a.detail==0)rememberProject();
        else {target=p.options().group();selected.clear();projectTab=0;projectY=0;}
        a.detail=p.id();section=view;a.layerRecord=p.id();
        a.layer=Profile.Pass.SPIKELETS;a.highlight=-1;photoY=0;
        redraw(0);
    }
    void inspect(int idx) {
        if(a.highlight<0){photoY=a.scroll.getScrollY();previousLayer=a.layer;}
        a.highlight=idx;a.layer=Profile.Pass.SPIKELETS;redraw(0);
    }
    void header(LinearLayout bar) {
        if(a.detail==0) {
            a.flex(bar,a.text("Review",23,INK,true));
            TextView local=a.text("On device",13,GREEN,true);a.pad(local,12,8);a.round(local,MINT,20);bar.addView(local);
        } else {
            String parent=a.highlight<0?"Review":section==LIST?"List":"Photo";
            bar.addView(a.button("‹  "+parent,GREEN,MINT,this::back));a.gap(bar,12);
            a.flex(bar,a.text("Photo #"+a.detail,18,INK,true));
            if(a.highlight>=0)bar.addView(a.button("Photos",GREEN,WHITE,()->{
                a.highlight=-1;projectTab=0;projectY=0;back();
            }));
        }
    }
    void project() {
        Map<String,List<Photo>> groups=new LinkedHashMap<>();
        for(Photo p:a.photos)if(p.done())groups.computeIfAbsent(p.options().group(),k->new ArrayList<>()).add(p);
        if(groups.isEmpty()) {
            a.block(a.text("No saved results",20,INK,true),20);
            a.block(a.text("Completed analyses appear here. Use Capture for new photos or check pending work in Queue.",15,GRAY,false),8);
            return;
        }
        if(target.isEmpty())target=groups.keySet().iterator().next();
        List<Photo> profiles=new ArrayList<>();
        for(Photo p:groups.getOrDefault(SPIKE,Collections.emptyList()))if(p.full())profiles.add(p);
        if(!selected.isEmpty()) {
            Set<Long> valid=new HashSet<>();
            for(Photo p:groups.getOrDefault(target,Collections.emptyList()))valid.add(p.id());
            selected.retainAll(valid);
        }
        LinearLayout cards=a.row();
        a.flex(cards,metric(HEAD,"Wheat heads",groups.get(HEAD)));a.gap(cards,8);
        a.flex(cards,metric(SPIKE,"Spikelets",groups.get(SPIKE)));a.block(cards,8);
        List<String> others=new ArrayList<>(groups.keySet());others.remove(HEAD);others.remove(SPIKE);
        if(!others.isEmpty())a.block(a.button(others.contains(target)?"Target   /   "+target+"  ▾":"Other targets  ▾",GREEN,MINT,
            ()->new AlertDialog.Builder(a).setTitle("Saved targets").setItems(others.toArray(new String[0]),
                (d,i)->changeTarget(others.get(i))).show()),8);
        List<Photo> all=groups.getOrDefault(target,Collections.emptyList());
        if(all.isEmpty()) {
            a.block(a.text(target.equals(HEAD)?"No wheat head counts":"No spikelet counts",18,INK,true),20);
            a.block(a.text(target.equals(HEAD)?"This project has no completed Wheat heads runs. Experimental head masks in full profiles are excluded.":"This project has no completed Spikelets or Full profile runs.",14,GRAY,false),8);
            if(target.equals(HEAD) && !profiles.isEmpty())rawHeads(profiles);
            return;
        }
        List<Photo> subset=new ArrayList<>();
        for(Photo p:all)if(selected.isEmpty() || selected.contains(p.id()))subset.add(p);
        if(subset.isEmpty()){selected.clear();subset.addAll(all);}
        LinearLayout controls=a.row();
        int sum=0;for(Photo p:subset)sum+=p.heads();
        String scope=selected.isEmpty()?"All "+all.size():subset.size()+" of "+all.size();
        a.flex(controls,a.text(scope+" records   ·   "+sum+" "+unit(target,sum),14,INK,true));
        controls.addView(a.button("Filter photos  ▾",GREEN,MINT,()->pick(all)));
        a.block(controls,12);
        boolean spikelets=target.equals(SPIKE);
        if(!spikelets && projectTab==2)projectTab=0;
        tabs(spikelets?new String[]{"Photos","Counts","Traits"}:new String[]{"Photos","Counts"},projectTab,
                i->{projectTab=i;redraw(0);});
        if(projectTab==1)countCharts(subset);
        else if(projectTab==2) {
            List<Photo> full=new ArrayList<>();
            for(Photo p:subset)if(p.full())full.add(p);
            if(!full.isEmpty()) {
                a.block(a.text("Full profiles only   ·   "+full.size()+" of "+subset.size()+" records",14,GRAY,false),12);
                loadTraits(full,false);
            }
            else if(target.equals(SPIKE))a.block(a.text("Trait charts require a saved Full profile. These records contain counts and geometry only.",14,GRAY,false),14);
        } else {
            a.block(a.text("Open a photo or tap its count to inspect individual "+unit(target,2)+".",13,GRAY,false),12);
            for(int i=0;i<Math.min(subset.size(),pageSize);i++)photoRow(subset.get(i));
            if(subset.size()>pageSize)a.block(a.button("More photos",GREEN,MINT,()->{pageSize+=30;a.draw(true);}),8);
        }
    }
    void rawHeads(List<Photo> profiles) {
        LinearLayout panel=a.column();a.block(panel,12);
        heading(panel,"Head layers in full profiles");
        panel.addView(a.text("These saved masks may split a single ear into several detections. Check the image before interpreting the count.",14,GRAY,false));
        a.gap(panel,10);
        int generation=a.generation;
        io.execute(()->{
            for(Photo p:profiles) {
                if(generation!=a.generation)return;
                try {
                    int n=new JSONObject(Profile.read(Profile.Pass.HEADS.file(p.result()))).getJSONArray("objects").length();
                    a.runOnUiThread(()->{
                        if(generation!=a.generation||a.isDestroyed())return;
                        row(panel,"Photo #"+p.id()+"   ·   "+n+" raw detections","View experimental head masks",()->{
                            rememberProject();a.detail=p.id();section=IMAGE;a.layerRecord=p.id();
                            a.layer=Profile.Pass.HEADS;a.highlight=-1;photoY=0;redraw(0);
                        });
                    });
                }catch(Exception e){a.runOnUiThread(()->panel.addView(a.text("Photo #"+p.id()+" · Layer unavailable",14,GRAY,false)));}
            }
        });
    }
    String unit(String group,int n) {
        if(group.equals(HEAD))return n==1?"head":"heads";
        if(group.equals(SPIKE))return n==1?"spikelet":"spikelets";
        return n==1?"match":"matches";
    }
    void changeTarget(String group) {
        if(!target.equals(group)){target=group;selected.clear();pageSize=30;}
        projectTab=0;redraw(0);
    }
    View metric(String group,String label,List<Photo> photos) {
        boolean active=target.equals(group);
        LinearLayout card=a.column();a.pad(card,14,13);a.round(card,active?DEEP:WHITE,17);
        LinearLayout line=a.row();a.flex(line,a.text(label,15,active?WHITE:INK,true));
        line.addView(a.text(active?"✓":"›",18,active?GOLD:GREEN,true));card.addView(line);
        int sum=0,count=0;
        boolean filtered=active && !selected.isEmpty();
        if(photos!=null)for(Photo p:photos)if(!filtered || selected.contains(p.id())){sum+=p.heads();count++;}
        card.addView(a.text(photos==null?"—":String.valueOf(sum),30,active?WHITE:GREEN,true));
        card.addView(a.text(photos==null?"No saved counts":count+(filtered?" selected":count==1?" record":" records"),13,active?0xffd5ecdd:GRAY,false));
        card.setFocusable(true);card.setSelected(active);card.setOnClickListener(v->changeTarget(group));
        return card;
    }
    void tabs(String[] names,int current,java.util.function.IntConsumer select) {
        LinearLayout row=a.row();a.pad(row,4,4);a.round(row,0xffe6ece5,16);
        for(int i=0;i<names.length;i++) {
            int index=i;
            TextView t=a.button(names[i],current==i?DEEP:GRAY,current==i?WHITE:Color.TRANSPARENT,()->select.accept(index));
            t.setSelected(current==i);a.pad(t,3,6);a.flex(row,t);
        }
        a.block(row,10);
    }
    void pick(List<Photo> all) {
        String[] names=new String[all.size()];
        boolean[] checked=new boolean[all.size()];
        for(int i=0;i<all.size();i++) {
            Photo p=all.get(i);
            names[i]="#"+p.id()+"   "+(p.note().isEmpty()?a.date(p):p.note())+"   /   "+p.options().countLabel(p.heads());
            checked[i]=selected.isEmpty() || selected.contains(p.id());
        }
        AlertDialog d=new AlertDialog.Builder(a).setTitle("Filter photos")
            .setMultiChoiceItems(names,checked,(dialog,i,on)->checked[i]=on)
            .setNeutralButton("All photos",null).setNegativeButton("Cancel",null)
            .setPositiveButton("Apply",null).show();
        d.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v->{selected.clear();d.dismiss();redraw(0);});
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            Set<Long> next=new HashSet<>();
            for(int i=0;i<checked.length;i++)if(checked[i])next.add(all.get(i).id());
            if(next.isEmpty()){a.toast("Select at least one photo.");return;}
            selected.clear();if(next.size()!=all.size())selected.addAll(next);
            pageSize=30;d.dismiss();redraw(0);
        });
    }
    void photoRow(Photo p) {
        LinearLayout card=a.row();a.round(card,WHITE,16);a.pad(card,10,10);
        ImageView thumb=new ImageView(a);thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
        a.round(thumb,MINT,10);thumb.setClipToOutline(true);card.addView(thumb,a.dp(58),a.dp(64));
        Bitmap cached=cache.get(p.id());
        if(cached!=null)thumb.setImageBitmap(cached);
        else thumbs.execute(()->{
            BitmapFactory.Options opts=new BitmapFactory.Options();
            opts.inSampleSize=Math.max(2,Integer.highestOneBit(Math.max(p.w(),p.h())/120));
            Bitmap bmp=BitmapFactory.decodeFile(p.file().getPath(),opts);
            if(bmp!=null){cache.put(p.id(),bmp);a.runOnUiThread(()->thumb.setImageBitmap(bmp));}
        });
        a.gap(card,10);
        LinearLayout info=a.column();
        TextView title=a.text("#"+p.id()+(p.note().isEmpty()?"":"  "+p.note()),15,INK,true);
        title.setMaxLines(2);title.setEllipsize(TextUtils.TruncateAt.END);info.addView(title);
        info.addView(a.text(p.full()?"Full profile":Parameters.title(p.model()),12,GRAY,false));
        info.addView(a.text("View photo  ›",13,GREEN,true));a.flex(card,info);
        card.setFocusable(true);card.setOnClickListener(v->open(p,IMAGE));
        TextView drill=a.button(p.options().countLabel(p.heads())+"  ›",GREEN,MINT,()->open(p,LIST));
        a.pad(drill,8,7);drill.setMaxWidth(a.dp(134));card.addView(drill);
        a.block(card,9);
    }
    void countCharts(List<Photo> subset) {
        List<Integer> values=new ArrayList<>();
        int total=0,max=0;
        for(Photo p:subset){values.add(p.heads());total+=p.heads();max=Math.max(max,p.heads());}
        a.block(a.text(String.format(Locale.US,"Mean %.1f per record    /    Peak %d",total/(double)subset.size(),max),16,INK,true),15);
        a.block(a.text("Includes zero counts and repeat runs. Tap a record to open its detections.",13,GRAY,false),6);
        LinearLayout panel=a.column();a.block(panel,0);
        bars(panel,"Count distribution",Distribution.histogram(values),values.size());
        heading(panel,"Counts by photo");
        for(int i=0;i<Math.min(pageSize,subset.size());i++) {
            Photo p=subset.get(i);
            LinearLayout r=a.row();a.pad(r,12,6);a.round(r,WHITE,12);
            r.addView(a.text("#"+p.id(),14,INK,true),a.dp(66),a.dp(40));
            ProgressBar b=new ProgressBar(a,null,android.R.attr.progressBarStyleHorizontal);
            b.setMax(Math.max(1,max));b.setProgress(p.heads());a.flex(r,b);a.gap(r,12);
            r.addView(a.text(p.heads()+"  ›",15,GREEN,true));
            r.setOnClickListener(v->open(p,LIST));panel.addView(r);a.gap(panel,5);
        }
        if(subset.size()>pageSize)panel.addView(a.button("More photos",GREEN,MINT,()->{pageSize+=30;a.draw(true);}));
    }
    void photo(Photo p) {
        String group=p.options().group();
        String plural=group.equals(SPIKE)?"Spikelets":group.equals(HEAD)?"Heads":"Objects";
        String note=p.note().isEmpty()?a.date(p):p.note();
        a.block(a.text(a.title()+"   /   "+note,14,GRAY,false),6);
        if(a.highlight>=0) {
            focused(p);
            return;
        }
        a.block(a.text(p.full() && section==IMAGE && a.layer==Profile.Pass.HEADS?"Head masks":p.options().countLabel(p.heads()),24,INK,true),4);
        a.block(a.text(p.full()?"Full profile   ·   SPROUT 2":Parameters.title(p.model())+"   /   "+p.options().summary(),13,GRAY,false),2);
        if(!p.full() && section==TRAITS)section=IMAGE;
        tabs(p.full()?new String[]{"Image",plural,"Traits"}:new String[]{"Image",plural},section,
                i->{section=i;redraw(0);});
        if(section==IMAGE) {
            a.showImage(p,this::inspect);
            a.block(a.button("Inspect "+plural.toLowerCase(Locale.US)+"  ›",WHITE,GREEN,()->{section=LIST;redraw(0);}),12);
        } else if(section==LIST) {
            if(p.heads()==0) {
                a.block(a.text("No detections in this saved result. Open Image to check the photo.",15,GRAY,false),14);
                return;
            }
            a.block(a.text(p.full()?"Select a spikelet to see its location, measurements and trait coverage.":"Select a detection to see its location and measurements.",14,GRAY,false),10);
            readItems(p,false);
        } else loadTraits(Collections.singletonList(p),true);
    }
    void focused(Photo p) {
        a.block(a.text(name(p)+" #"+a.highlight,22,INK,true),6);
        a.showImage(p,null);
        readItems(p,true);
    }
    String name(Photo p) {
        String group=p.options().group();
        return SPIKE.equals(group)?"Spikelet":HEAD.equals(group)?"Head":"Object";
    }
    void readItems(Photo p,boolean focused) {
        int generation=a.generation;
        LinearLayout panel=a.column();a.block(panel,10);
        panel.addView(a.text("Reading saved detections…",14,GRAY,false));
        io.execute(()->{
            try {
                JSONArray items=p.full()?new JSONObject(Profile.read(Profile.summary(p.result()))).getJSONArray("spikelets")
                        :new JSONObject(Profile.read(p.result())).getJSONArray("objects");
                a.runOnUiThread(()->{
                    if(a.generation!=generation||a.isDestroyed())return;
                    panel.removeAllViews();
                    if(focused)showMetrics(panel,p,items);
                    else for(int i=0;i<items.length();i++) {
                        JSONObject item=items.optJSONObject(i);
                        if(item==null)continue;
                        int idx=item.optInt("idx");
                        String title=name(p)+" #"+idx;
                        if(p.full())title+="   ·   "+Profile.shortName(item.optString("health"));
                        String sub=p.full()?Profile.shortName(item.optString("development"))+"   /   "+
                                Profile.shortName(item.optString("symptoms")):measure(item);
                        row(panel,title,sub,()->inspect(idx));
                    }
                    if(!p.full() && p.options().group().equals(SPIKE))
                        panel.addView(a.text("This count has no saved traits. Full profile is available in Capture.",13,GRAY,false));

                });
            }catch(Exception e){unavailable(panel,generation);}
        });
    }
    String measure(JSONObject item) {
        String key=item.has("area_px")?"area_px":"area";
        String area=item.isNull(key)?"Area unavailable":item.optLong(key)+" px²";
        return area+(item.isNull("score")?"":String.format(Locale.US,"   /   Score %.3f",item.optDouble("score")));
    }
    void showMetrics(LinearLayout panel,Photo p,JSONArray items) {
        int index=0;
        while(index<items.length() && items.optJSONObject(index).optInt("idx")!=a.highlight)index++;
        if(index==items.length()){panel.addView(a.text("Detection unavailable",15,RED,true));return;}
        final int at=index;
        JSONObject item=items.optJSONObject(at);
        LinearLayout step=a.row();
        TextView prev=a.button("‹  Previous",GREEN,MINT,()->inspect(items.optJSONObject(at-1).optInt("idx")));
        TextView next=a.button("Next  ›",GREEN,MINT,()->inspect(items.optJSONObject(at+1).optInt("idx")));
        prev.setEnabled(at>0);next.setEnabled(at+1<items.length());
        if(!prev.isEnabled())prev.setAlpha(.45f);
        if(!next.isEnabled())next.setAlpha(.45f);
        a.flex(step,prev);TextView pos=a.text((at+1)+" of "+items.length(),14,INK,true);a.pad(pos,12,4);step.addView(pos);a.flex(step,next);
        panel.addView(step);a.gap(panel,10);
        if(p.full()) {
            LinearLayout labels=a.column();a.pad(labels,14,10);a.round(labels,DEEP,16);
            for(Profile.Pass pass:Profile.TRAITS) {
                LinearLayout line=a.row();a.pad(line,0,4);
                a.flex(line,a.text(pass.title,14,WHITE,false));
                line.addView(a.text(Profile.shortName(item.optString(pass.id())),14,GOLD,true));
                labels.addView(line);
            }
            panel.addView(labels);
        }
        heading(panel,"Measurements");
        panel.addView(a.text(measure(item),15,INK,true));
        panel.addView(a.text("Box [x, y, width, height] in pixels\n"+item.optJSONArray("bbox"),14,GRAY,false));
        if(!p.full())return;
        heading(panel,"Trait coverage");
        panel.addView(a.text("Share of the selected mask covered by each class. Over 50% is required for a label.",13,GRAY,false));
        for(Profile.Pass pass:Profile.TRAITS) {
            JSONObject fractions=item.optJSONObject(pass.id()+"_coverage");
            if(fractions==null)continue;
            heading(panel,pass.title);
            LinearLayout card=a.column();a.round(card,WHITE,14);a.pad(card,12,8);
            for(String label:pass.classes) {
                LinearLayout line=a.row();a.pad(line,0,3);
                a.flex(line,a.text(Profile.shortName(label),14,INK,false));
                line.addView(a.text(fractions.isNull(label)?"—":String.format(Locale.US,"%.1f%%",fractions.optDouble(label)*100),14,GREEN,true));
                card.addView(line);
            }
            panel.addView(card);
        }
    }
    void unavailable(LinearLayout panel,int generation) {
        a.runOnUiThread(()->{
            if(a.generation!=generation || a.isDestroyed())return;
            panel.removeAllViews();
            panel.addView(a.text("This result is missing or unreadable on this device.",14,RED,true));
        });
    }
    void loadTraits(List<Photo> photos,boolean single) {
        int generation=a.generation;
        LinearLayout panel=a.column();
        panel.addView(a.text("Reading saved traits…",14,GRAY,false));a.block(panel,12);
        io.execute(()->{
            Distribution totals=new Distribution();
            int missing=0;
            for(Photo p:photos) {
                if(generation!=a.generation)return;
                try {
                    JSONObject data=new JSONObject(Profile.read(Profile.summary(p.result())));
                    new Distribution().add(data);
                    totals.add(data);
                }catch(Exception e){missing++;}
            }
            int failures=missing;
            a.runOnUiThread(()->{
                if(generation!=a.generation || a.isDestroyed())return;
                panel.removeAllViews();
                if(failures>0)panel.addView(a.text(failures+" unreadable profiles excluded",14,RED,true));
                if(!totals.perPhoto.isEmpty())render(panel,totals,single);

            });
        });
    }
    void row(LinearLayout panel,String title,String sub,Runnable tap) {
        LinearLayout row=a.row();a.round(row,WHITE,14);a.pad(row,14,12);
        LinearLayout info=a.column();
        info.addView(a.text(title,15,INK,true));a.gap(info,3);
        info.addView(a.text(sub,13,GRAY,false));a.flex(row,info);
        row.addView(a.text("›",24,GREEN,true));
        row.setFocusable(true);row.setOnClickListener(v->tap.run());
        panel.addView(row);a.gap(panel,7);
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
        if(!single)panel.addView(a.text("Repeated runs count separately. Open Photos to inspect individual records.",13,GRAY,false));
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
