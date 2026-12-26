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
    boolean spikeFocus, showSpikePhotos;
    int spikeOriginTab = -1;
    boolean focusMasks=true;
    Profile.Pass previousLayer=Profile.Pass.SPIKELETS;
    Review(MainActivity a) {this.a=a;}
    void clear() {
        spikeFocus=false;showSpikePhotos=false;spikeOriginTab=-1;
        selected.clear();pageSize=30;target="";projectTab=0;projectY=photoY=restoreY=0;
        a.highlight=-1;a.layerRecord=-1;
    }
    void save(Bundle out) {
        out.putBoolean("showSpikePhotos",showSpikePhotos);
        out.putBoolean("spikeFocus",spikeFocus);
        out.putInt("spikeOriginTab",spikeOriginTab);
        out.putBoolean("focusMasks",focusMasks);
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
        showSpikePhotos=in.getBoolean("showSpikePhotos");
        spikeFocus=in.getBoolean("spikeFocus");
        spikeOriginTab=in.getInt("spikeOriginTab",-1);
        focusMasks=in.getBoolean("focusMasks",true);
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
            spikeFocus=false;
            if(spikeOriginTab>=0) {
                a.tab=spikeOriginTab;spikeOriginTab=-1;
                a.draw(false);
                restoreScroll(a.scroll,photoY);
                return;
            }
            redraw(photoY);
        } else {
            a.detail=0;a.layerRecord=-1;
            redraw(projectY);
        }
    }
    void open(Photo p,int view) {
        if(a.detail==0)rememberProject();
        else {target=p.options().group();selected.clear();projectTab=0;projectY=0;}
        spikeFocus=false;spikeOriginTab=-1;
        a.detail=p.id();section=view;a.layerRecord=p.id();
        a.layer=Profile.Pass.SPIKELETS;a.highlight=-1;photoY=0;
        redraw(0);
    }
    void inspectSpike(int id) {
        spikeFocus=true;
        if(a.tab!=2) {spikeOriginTab=a.tab;a.tab=2;}
        inspect(id);
    }
    void inspect(int idx) {
        if(a.highlight<0){photoY=a.scroll.getScrollY();previousLayer=a.layer;}
        a.highlight=idx;a.layer=Profile.Pass.SPIKELETS;redraw(0);
    }
    void header(LinearLayout bar,Photo photo) {
        if(photo==null) {
            a.flex(bar,a.text(a.s("Review","查看结果"),23,INK,true));
        } else {
            String parent=spikeFocus ? (spikeOriginTab>=0 ? a.s("Record","记录") : a.s("Spikes","麦穗")) : a.highlight<0?a.s("Review","查看结果"):section==LIST?a.s("List","列表"):a.s("Photo","照片");
            bar.addView(a.button("‹  "+parent,GREEN,MINT,this::back));a.gap(bar,12);
            a.flex(bar,a.captureHeading(photo,true));

        }
    }
    private final Map<Long,CheckBox> checks=new LinkedHashMap<>();
    private TextView total,filteredCount,filteredSum,resetFilter;
    private void updateFilter(List<Photo> all) {
        int count=0,sum=0;
        for(Photo p:all)if(selected.isEmpty() || selected.contains(p.id())){count++;sum+=p.heads();}
        for(Map.Entry<Long,CheckBox> entry:checks.entrySet()){
            boolean on=selected.contains(entry.getKey());
            entry.getValue().setChecked(on);
            a.round((View)entry.getValue().getParent(),on?MINT:WHITE,12);
        }
        String scope=selected.isEmpty()?a.s("All ","全部 ")+count:count+a.s(" of "," / ")+all.size();
        String caption=scope+a.s(" records   ·   "," 条记录   ·   ")+sum+" "+unit(target,sum);
        total.setText(caption);
        if(filteredCount!=null) {
            String detail=count+(!selected.isEmpty()?a.s(" selected"," 条已选"):count==1?a.s(" record"," 条记录"):a.s(" records"," 条记录"));
            filteredCount.setText(detail);
            filteredSum.setText(String.valueOf(sum));
        }
        if(projectTab==0)resetFilter.setVisibility(selected.isEmpty()?View.GONE:View.VISIBLE);
    }
    void detach() {
        checks.clear();total=filteredCount=filteredSum=resetFilter=null;
    }
    void project() {
        a.field.reviewEntry();
        Map<String,List<Photo>> groups=new LinkedHashMap<>();
        for(Photo p:a.photos)if(p.done())groups.computeIfAbsent(p.options().group(),k->new ArrayList<>()).add(p);
        List<Photo> runs=new ArrayList<>();
        for(Photo p:a.photos) if(!p.local() && p.options().perSpike && p.result().isFile()) runs.add(p);
        if (!runs.isEmpty()) {
            String title=a.s("Spikelets per spike","逐穗小穗计数");
            if (runs.size()==1) {
                Photo only=runs.get(0);
                LinearLayout entry=a.column();
                row(entry,title,spikePhotoLabel(only),()->open(only,IMAGE));
                a.block(entry,8);
            } else {
                String count=runs.size()+a.s(" photos"," 张照片");
                TextView toggle=a.button(title+"   ·   "+count+(showSpikePhotos?"  ▴":"  ▾"),GREEN,MINT,()->{
                    showSpikePhotos=!showSpikePhotos;
                    a.draw(true);
                });
                toggle.setSelected(showSpikePhotos);
                a.block(toggle,8);
                if (showSpikePhotos) {
                    LinearLayout list=a.column();
                    for (int i=0;i<Math.min(pageSize,runs.size());i++) {
                        Photo photo=runs.get(i);
                        row(list,spikePhotoLabel(photo),a.label(photo),()->open(photo,IMAGE));
                    }
                    a.block(list,6);
                    if (pageSize<runs.size()) a.block(a.button(a.s("More photos","更多照片"),GREEN,MINT,
                            ()->{pageSize+=30;a.draw(true);}),6);
                }
            }
        }
        if(groups.isEmpty() && !runs.isEmpty()) return;
        if(groups.isEmpty()) {
            a.block(a.text(a.s("No saved results","暂无结果"),20,INK,true),20);
            String hint = a.captureOnly() || a.photos.stream().anyMatch(Photo::local)
                    ? a.s("Open Library to view or export capture-only photos.","仅采集的照片可在资料库中查看和导出。")
                    : a.s("Completed analyses appear here. Use Capture for new photos or check pending work in Queue.","已完成的分析将在这里显示。请在采集页添加照片，或在队列中查看进度。");
            a.block(a.text(hint,15,GRAY,false),8);
            return;
        }
        if(target.isEmpty())target=groups.keySet().iterator().next();
        List<Photo> profiles=new ArrayList<>();
        for(Photo p:groups.getOrDefault(SPIKE,Collections.emptyList()))if(p.full() && !p.options().gwhs())profiles.add(p);
        if(!selected.isEmpty()) {
            Set<Long> valid=new HashSet<>();
            for(Photo p:groups.getOrDefault(target,Collections.emptyList()))valid.add(p.id());
            selected.retainAll(valid);
        }
        LinearLayout cards=a.row();
        a.flex(cards,metric(HEAD,a.s("Wheat heads","麦穗"),groups.get(HEAD)));a.gap(cards,8);
        a.flex(cards,metric(SPIKE,a.s("Spikelets","小穗"),groups.get(SPIKE)));a.block(cards,8);
        List<String> others=new ArrayList<>(groups.keySet());others.remove(HEAD);others.remove(SPIKE);
        if(!others.isEmpty())a.block(a.button(others.contains(target)?a.s("Target   /   ","目标   /   ")+target+"  ▾":a.s("Other targets  ▾","其他目标  ▾"),GREEN,MINT,
            ()->new AlertDialog.Builder(a).setTitle(a.s("Saved targets","已保存的目标")).setItems(others.toArray(new String[0]),
                (d,i)->changeTarget(others.get(i))).show()),8);
        List<Photo> all=groups.getOrDefault(target,Collections.emptyList());
        if(all.isEmpty()) {
            a.block(a.text(target.equals(HEAD)?a.s("No wheat head counts","暂无麦穗计数"):a.s("No spikelet counts","暂无小穗计数"),18,INK,true),20);
            a.block(a.text(target.equals(HEAD)?a.s("No completed Wheat heads runs in this selection. Experimental head masks in full profiles are excluded.","当前范围没有麦穗计数结果。综合分析中的实验性麦穗掩膜不计入统计。"):a.s("No completed Spikelets or Full profile runs in this selection.","当前范围没有小穗计数或综合分析结果。"),14,GRAY,false),8);
            if(target.equals(HEAD) && !profiles.isEmpty())rawHeads(profiles);
            return;
        }
        if (!all.get(0).options().spec().instances()) {
            for (Photo p : all) {
                a.block(a.button(p.trace().displayLabel() + "   " + a.label(p) + " · " + a.date(p) + "  ›",
                        GREEN, WHITE, () -> open(p, IMAGE)), 8);
            }
            return;
        }
        List<Photo> subset=new ArrayList<>();
        for(Photo p:all)if(selected.isEmpty() || selected.contains(p.id()))subset.add(p);
        if(subset.isEmpty()){selected.clear();subset.addAll(all);}
        LinearLayout controls=a.row();
        total=a.text("",14,INK,true);
        total.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        a.flex(controls,total);controls.setMinimumHeight(a.dp(48));
        resetFilter=a.button(a.s("Clear filter","清除筛选"),GREEN,MINT,()->{
            selected.clear();
            if(projectTab==0)updateFilter(all);else a.draw(true);
        });
        if(projectTab==0 || !selected.isEmpty())controls.addView(resetFilter);
        else controls.addView(a.button(a.s("Choose photos","选择照片"),GREEN,MINT,()->{projectTab=0;redraw(0);}));
        updateFilter(all);
        a.block(controls,12);
        boolean spikelets=target.equals(SPIKE);
        if(!spikelets && projectTab==2)projectTab=0;
        tabs(spikelets?new String[]{a.s("Photos","照片"),a.s("Counts","计数"),a.s("Traits","性状")}:new String[]{a.s("Photos","照片"),a.s("Counts","计数")},projectTab,
                i->{projectTab=i;redraw(0);});
        if(projectTab==1)countCharts(subset);
        else if(projectTab==2) {
            List<Photo> full=new ArrayList<>();
            for(Photo p:subset)if(p.full())full.add(p);
            if(!full.isEmpty()) {
                a.block(a.text(a.s("Full profiles only   ·   ","仅综合分析   ·   ")+full.size()+a.s(" of "," / ")+subset.size()+a.s(" records"," 条记录"),14,GRAY,false),12);
                loadTraits(full,false);
            }
            else if(target.equals(SPIKE))a.block(a.text(a.s("Trait charts require a saved Full profile. These records contain counts and geometry only.","性状图表需要综合分析结果。当前记录仅含计数和几何信息。"),14,GRAY,false),14);
        } else {
            a.block(a.text(a.s("Check photos to filter counts and traits. Tap a count for details.","勾选照片可筛选计数和性状，点击数量可查看详情。"),14,GRAY,false),12);
            for(int i=0;i<Math.min(all.size(),pageSize);i++)photoRow(all.get(i),all);
            if(all.size()>pageSize)a.block(a.button(a.s("More photos","更多照片"),GREEN,MINT,()->{pageSize+=30;a.draw(true);}),8);
        }
    }
    private String spikePhotoLabel(Photo p) {
        return p.trace().displayLabel();
    }

    void rawHeads(List<Photo> profiles) {
        LinearLayout panel=a.column();a.block(panel,12);
        heading(panel,a.s("Head layers in full profiles","综合分析中的麦穗图层"));
        panel.addView(a.text(a.s("These saved masks may split a single ear into several detections. Check the image before interpreting the count.","掩膜可能将单个麦穗分成多个目标，请结合照片核实计数。"),14,GRAY,false));
        a.gap(panel,10);
        int generation=a.generation;
        io.execute(()->{
            for(Photo p:profiles) {
                if(generation!=a.generation)return;
                try {
                    int n=new JSONObject(Profile.read(Profile.Pass.HEADS.file(p.result()))).getJSONArray("objects").length();
                    a.runOnUiThread(()->{
                        if(generation!=a.generation||a.isDestroyed())return;
                        row(panel,p.trace().displayLabel()+"   ·   "+n+a.s(" raw detections"," 个原始检测目标"),a.s("View experimental head masks","查看实验性麦穗掩膜"),()->{
                            rememberProject();a.detail=p.id();section=IMAGE;a.layerRecord=p.id();
                            a.layer=Profile.Pass.HEADS;a.highlight=-1;photoY=0;redraw(0);
                        });
                    });
                }catch(Exception e){a.runOnUiThread(()->panel.addView(a.text(p.trace().displayLabel()+a.s(" · Layer unavailable"," · 图层不可用"),14,GRAY,false)));}
            }
        });
    }
    String unit(String group,int n) {
        if(a.chinese)return group.equals(HEAD)?"麦穗":group.equals(SPIKE)?"小穗":"目标";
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
        LinearLayout card=a.column();a.pad(card,14,12);a.round(card,active?MINT:WHITE,12);a.feedback(card,12);
        LinearLayout line=a.row();a.flex(line,a.text(label,15,active?GREEN:INK,true));
        line.addView(a.text(active?"▾":"›",18,GREEN,true));card.addView(line);
        int sum=0,count=0;
        if(photos!=null)for(Photo p:photos){sum+=p.heads();count++;}
        TextView number=a.text(photos==null?"—":String.valueOf(sum),28,INK,true);
        TextView caption=a.text(photos==null?a.s("No saved counts","暂无计数"):count+(count==1?a.s(" record"," 条记录"):a.s(" records"," 条记录")),14,GRAY,false);
        if(active){filteredCount=caption;filteredSum=number;}
        card.addView(number);card.addView(caption);
        card.setSelected(active);card.setOnClickListener(v->changeTarget(group));
        return card;
    }
    void tabs(String[] names,int current,java.util.function.IntConsumer select) {
        LinearLayout row=a.row();a.pad(row,4,4);a.round(row,WHITE,12);
        for(int i=0;i<names.length;i++) {
            int index=i;
            TextView t=a.button(names[i],current==i?GREEN:GRAY,current==i?MINT:WHITE,()->select.accept(index));
            a.mark(t,current==i);a.pad(t,3,6);a.flex(row,t);
        }
        a.block(row,10);
    }
    void photoRow(Photo p,List<Photo> all) {
        LinearLayout card=a.row();a.round(card,selected.contains(p.id())?MINT:WHITE,12);a.pad(card,4,10);a.feedback(card,12);
        CheckBox check=new CheckBox(a);
        check.setChecked(selected.contains(p.id()));
        check.setContentDescription(a.s("Include photo ","选择照片 ")+p.trace().displayLabel());
        check.setOnClickListener(v->{
            if(!selected.remove(p.id()))selected.add(p.id());
            updateFilter(all);
        });
        checks.put(p.id(),check);
        card.addView(check,a.dp(48),a.dp(48));
        ImageView thumb=new ImageView(a);thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
        a.round(thumb,MINT,10);thumb.setClipToOutline(true);card.addView(thumb,a.dp(a.getResources().getConfiguration().screenWidthDp<370?42:56),a.dp(64));
        Bitmap cached=cache.get(p.file());
        if(cached!=null)thumb.setImageBitmap(cached);
        else thumbs.execute(()->{
            BitmapFactory.Options opts=new BitmapFactory.Options();
            opts.inSampleSize=Math.max(2,Integer.highestOneBit(Math.max(p.w(),p.h())/120));
            Bitmap bmp=BitmapFactory.decodeFile(p.file().getPath(),opts);
            if(bmp!=null){cache.put(p.file(),bmp);a.runOnUiThread(()->thumb.setImageBitmap(bmp));}
        });
        a.gap(card,8);
        LinearLayout info=a.column();
        a.recordIdentity(info,p);
        info.addView(a.text(a.analysisMethod(p),14,GRAY,false));
        info.addView(a.text(a.s("View photo  ›","查看照片  ›"),14,GREEN,true));a.flex(card,info);
        card.setFocusable(true);card.setOnClickListener(v->open(p,IMAGE));
        TextView drill=a.button(a.label(p)+"  ›",GREEN,MINT,()->open(p,LIST));
        a.pad(drill,6,7);drill.setMaxWidth(a.dp(104));card.addView(drill);
        a.block(card,9);
    }
    void countCharts(List<Photo> subset) {
        List<Integer> values=new ArrayList<>();
        int total=0,max=0;
        for(Photo p:subset){values.add(p.heads());total+=p.heads();max=Math.max(max,p.heads());}
        a.block(a.text(String.format(Locale.US,a.s("Mean %.1f per record    /    Peak %d","每条平均 %.1f    /    最大 %d"),total/(double)subset.size(),max),16,INK,true),15);
        a.block(a.text(a.s("Includes zero counts and repeat runs. Tap a record to open its detections.","包含零计数和重复分析。点击记录查看检测结果。"),14,GRAY,false),6);
        LinearLayout panel=a.column();a.block(panel,0);
        bars(panel,a.s("Count distribution","计数分布"),Distribution.histogram(values),values.size());
        heading(panel,a.s("Counts by photo","按照片查看计数"));
        for(int i=0;i<Math.min(pageSize,subset.size());i++) {
            Photo p=subset.get(i);
            LinearLayout r=a.row();a.pad(r,12,6);a.round(r,WHITE,12);
            LinearLayout item=a.column();
            item.addView(a.captureHeading(p,false));
            item.addView(r);

            ProgressBar b=new ProgressBar(a,null,android.R.attr.progressBarStyleHorizontal);
            b.setMax(Math.max(1,max));b.setProgress(p.heads());a.flex(r,b);a.gap(r,12);
            r.addView(a.text(p.heads()+"  ›",15,GREEN,true));
            a.pad(item,12,4);a.feedback(item,12);item.setOnClickListener(v->open(p,LIST));panel.addView(item);a.gap(panel,5);
        }
        if(subset.size()>pageSize)panel.addView(a.button(a.s("More photos","更多照片"),GREEN,MINT,()->{pageSize+=30;a.draw(true);}));
    }
    void photo(Photo p) {
        if (p.options().perSpike) {
            String context=p.sessionName() + (p.plot().isEmpty() ? "" : "   /   "+a.s("Plot ","小区 ")+p.plotNumber());
            a.block(a.text(context,14,GRAY,false),8);
            a.block(a.text(spikeFocus ? a.s("Spike ","麦穗 ")+a.highlight : a.s("Spikelets per spike","逐穗小穗计数"),24,INK,true),4);
            SpikeReview.render(a,p);
            if(!spikeFocus) a.captureDetailsButton(p);
            return;
        }
        String group=p.options().group();
        String plural=group.equals(SPIKE)?a.s("Spikelets","小穗"):group.equals(HEAD)?a.s("Heads","麦穗"):a.s("Objects","目标");
        String note=p.note().isEmpty()?a.date(p):p.note();
        a.block(a.text(a.title()+"   /   "+p.sessionName()+"   /   "+note,14,GRAY,false),6);
        if(a.highlight>=0) {
            focused(p);
            return;
        }
        a.block(a.text(p.full() && section==IMAGE && a.layer==Profile.Pass.HEADS?a.s("Head masks","麦穗掩膜"):a.label(p),24,INK,true),4);
        a.block(a.text(p.full()?p.options().summary():Parameters.title(p.model())+"   /   "+p.options().summary(),14,GRAY,false),2);
        if (!p.options().spec().instances()) {
            a.showImage(p, null);
            a.captureDetailsButton(p);
            return;
        }
        if(!p.full() && section==TRAITS)section=IMAGE;
        tabs(p.full()?new String[]{a.s("Image","图像"),plural,a.s("Traits","性状")}:new String[]{a.s("Image","图像"),plural},section,
                i->{section=i;redraw(0);});
        if(section==IMAGE) {
            a.showImage(p,this::inspect);
            a.captureDetailsButton(p);
            a.block(a.button(a.s("Inspect ","查看")+plural.toLowerCase(Locale.US)+"  ›",WHITE,GREEN,()->{section=LIST;redraw(0);}),12);
        } else if(section==LIST) {
            if(p.heads()==0) {
                a.block(a.text(a.s("No detections in this saved result. Open Image to check the photo.","当前结果未检测到目标，请打开图像查看照片。"),15,GRAY,false),14);
                return;
            }
            if(p.full() && !p.options().gwhs())a.block(a.text(a.s("¹ Tip overlap is experimental. It measures mask overlap, not a confirmed terminal spikelet.","¹ 顶端重叠率是实验性指标，仅表示掩膜重叠程度，不能确认顶端小穗。"),14,GRAY,false),8);
            new DetectionList(a,p);
        } else loadTraits(Collections.singletonList(p),true);
    }
    void focused(Photo p) {
        String kind=p.options().gwhs()?a.s("Structure","结构"):name(p);
        TextView title=a.text(kind+" #"+a.highlight,22,INK,true);
        a.block(title,6);
        a.showImage(p,null);
        readItems(p,title);
    }
    String name(Photo p) {
        String group=p.options().group();
        return SPIKE.equals(group)?a.s("Spikelet","小穗"):HEAD.equals(group)?a.s("Head","麦穗"):a.s("Object","目标");
    }
    void readItems(Photo p,TextView title) {
        int focus=a.highlight;
        int generation=a.generation;
        LinearLayout panel=a.column();a.block(panel,10);
        panel.addView(a.text(a.s("Reading saved detections…","正在读取检测结果…"),14,GRAY,false));
        io.execute(()->{
            try {
                JSONArray items=p.full()?new JSONObject(Profile.read(Profile.summary(p.result()))).getJSONArray("spikelets")
                        :new JSONObject(Profile.read(p.result())).getJSONArray("objects");
                int at=indexOf(items,focus);
                // The profile summary contains only counted spikelets. Other structure masks live in the raw layer.
                JSONObject structure=at<0 && p.options().gwhs()?GwhsProfile.savedStructure(p.result(),focus):null;
                a.runOnUiThread(()->{
                    if(a.generation!=generation||a.isDestroyed())return;
                    panel.removeAllViews();
                    if(structure!=null) {
                        String category=GwhsTraits.label(structure.optString("category"),a.chinese);
                        title.setText(category+" #"+focus);
                        panel.addView(a.text(a.s("Excluded from the spikelet count.","不计入小穗数量。"),14,GRAY,false));
                        measurements(panel,structure);
                    } else if(at>=0) {
                        title.setText(name(p)+" #"+focus);
                        showMetrics(panel,p,items,at);
                    } else panel.addView(a.text(a.s("Detection unavailable","检测结果不可用"),15,RED,true));
                });
            }catch(Exception e){unavailable(panel,generation);}
        });
    }
    String measure(JSONObject item) {
        String key=item.has("area_px")?"area_px":"area";
        String area=item.isNull(key)?a.s("Area unavailable","面积未知"):item.optLong(key)+" px²";
        return area+(item.isNull("score")?"":String.format(Locale.US,a.s("   /   Score %.3f","   /   分数 %.3f"),item.optDouble("score")));
    }
    private static int indexOf(JSONArray objects,int id) throws JSONException {
        for(int i=0;i<objects.length();i++)if(objects.getJSONObject(i).getInt("idx")==id)return i;
        return -1;
    }
    void showMetrics(LinearLayout panel,Photo p,JSONArray items,int at) {
        JSONObject item=items.optJSONObject(at);
        LinearLayout step=a.row();
        TextView prev=a.button(a.s("‹  Previous","‹  上一个"),GREEN,MINT,()->inspect(items.optJSONObject(at-1).optInt("idx")));
        TextView next=a.button(a.s("Next  ›","下一个  ›"),GREEN,MINT,()->inspect(items.optJSONObject(at+1).optInt("idx")));
        prev.setEnabled(at>0);next.setEnabled(at+1<items.length());
        if(!prev.isEnabled())prev.setAlpha(.45f);
        if(!next.isEnabled())next.setAlpha(.45f);
        a.flex(step,prev);TextView pos=a.text((at+1)+a.s(" of "," / ")+items.length(),14,INK,true);a.pad(pos,12,4);step.addView(pos);a.flex(step,next);
        panel.addView(step);a.gap(panel,10);
        if (p.options().gwhs()) {
            GwhsTraits.details(a,panel,item,true);
        } else if(p.full()) {
            LinearLayout labels=a.column();a.pad(labels,14,10);a.round(labels,WHITE,12);
            for(Profile.Pass pass:Profile.TRAITS) {
                LinearLayout line=a.row();a.pad(line,0,4);
                a.flex(line,a.text(a.passName(pass),14,GRAY,false));
                line.addView(a.text(a.traitName(item.optString(pass.id())),14,GREEN,true));
                labels.addView(line);
            }
            panel.addView(labels);
        }
        if (!p.full() && !item.isNull("category")) {
            panel.addView(a.text(a.s("Predicted class · ","预测类别 · ") + item.optString("category"),16,GREEN,true));
        }
        measurements(panel,item);
        if(!p.full() || p.options().gwhs())return;
        heading(panel,a.s("Trait coverage","性状覆盖率"));
        panel.addView(a.text(a.s("Share of the selected mask covered by each class. Over 50% is required for a label.","各类别覆盖当前掩膜的比例。超过 50% 才会分配标签。"),14,GRAY,false));
        for(Profile.Pass pass:Profile.TRAITS) {
            JSONObject fractions=item.optJSONObject(pass.id()+"_coverage");
            if(fractions==null)continue;
            heading(panel,a.passName(pass));
            LinearLayout card=a.column();a.round(card,WHITE,14);a.pad(card,12,8);
            for(String label:pass.classes) {
                LinearLayout line=a.row();a.pad(line,0,3);
                a.flex(line,a.text(a.traitName(label),14,INK,false));
                line.addView(a.text(fractions.isNull(label)?"—":String.format(Locale.US,"%.1f%%",fractions.optDouble(label)*100),14,GREEN,true));
                card.addView(line);
            }
            panel.addView(card);
        }
    }
    private void measurements(LinearLayout panel,JSONObject item) {
        heading(panel,a.s("Measurements","测量数据"));
        panel.addView(a.text(measure(item),15,INK,true));
        panel.addView(a.text(a.s("Box [x, y, width, height] in pixels\n","边框 [x, y, 宽, 高]（像素）\n")+item.optJSONArray("bbox"),14,GRAY,false));
    }
    void unavailable(LinearLayout panel,int generation) {
        a.runOnUiThread(()->{
            if(a.generation!=generation || a.isDestroyed())return;
            panel.removeAllViews();
            panel.addView(a.text(a.s("This result is missing or unreadable on this device.","结果缺失或无法读取。"),14,RED,true));
        });
    }
    void loadTraits(List<Photo> photos,boolean single) {
        int generation=a.generation;
        LinearLayout panel=a.column();
        panel.addView(a.text(a.s("Reading saved traits…","正在读取性状…"),14,GRAY,false));a.block(panel,12);
        io.execute(()->{
            Distribution totals=new Distribution();
            GwhsTraits gwhs=new GwhsTraits();
            int missing=0;
            for(Photo p:photos) {
                if(generation!=a.generation)return;
                try {
                    JSONObject data=new JSONObject(Profile.read(Profile.summary(p.result())));
                    if (p.options().gwhs()) {
                        if (!GwhsProfile.RECIPE.equals(data.optString("recipe"))) throw new JSONException("Wrong profile recipe");
                        new GwhsTraits().add(data);
                        gwhs.add(data);
                    } else {
                        new Distribution().add(data);
                        totals.add(data);
                    }
                }catch(Exception e){missing++;}
            }
            int failures=missing;
            a.runOnUiThread(()->{
                if(generation!=a.generation || a.isDestroyed())return;
                panel.removeAllViews();
                if(failures>0)panel.addView(a.text(failures+a.s(" unreadable profiles excluded"," 份无法读取的综合分析已排除"),14,RED,true));
                if(gwhs.profiles>0)gwhs.render(this,panel);
                if(!totals.perPhoto.isEmpty()){
                    heading(panel,"SPROUT 2");
                    render(panel,totals,single);
                }

            });
        });
    }
    void row(LinearLayout panel,String title,String sub,Runnable tap) {
        LinearLayout row=a.row();a.round(row,WHITE,14);a.pad(row,14,12);
        LinearLayout info=a.column();
        info.addView(a.text(title,15,INK,true));a.gap(info,3);
        info.addView(a.text(sub,14,GRAY,false));a.flex(row,info);
        row.addView(a.text("›",24,GREEN,true));
        a.feedback(row,14);row.setOnClickListener(v->tap.run());
        panel.addView(row);a.gap(panel,7);
    }
    void heading(LinearLayout panel,String label) {
        a.gap(panel,16);panel.addView(a.text(label,17,INK,true));a.gap(panel,8);
    }
    void render(LinearLayout panel,Distribution data,boolean single) {
        int n=data.areas.size();
        LinearLayout hero=a.column();a.round(hero,MINT,12);a.pad(hero,16,16);
        hero.addView(a.text(single?a.s("PHOTO REVIEW","照片概览"):a.s("PROJECT REVIEW   /   ","结果概览   /   ")+data.perPhoto.size()+a.s(" PROFILES"," 份综合分析"),14,GREEN,true));
        hero.addView(a.text(n+a.s(" spikelets"," 个小穗"),27,INK,true));
        hero.addView(a.text(data.stressed+a.s(" stressed   ·   "," 个受胁迫   ·   ")+data.underdeveloped+a.s(" underdeveloped"," 个发育不全"),14,INK,false));
        panel.addView(hero);
        if(data.capped>0)panel.addView(a.text(data.capped+a.s(" profiles reached the 31-instance limit."," 份综合分析达到 31 个实例的上限。"),14,RED,true));
        if(n==0){panel.addView(a.text(a.s("No spikelets detected. Inspect the mask layers.","未检测到小穗，请检查掩膜图层。"),14,GRAY,false));return;}
        a.gap(panel,8);
        panel.addView(a.text(a.s("Each class must cover over half of a spikelet. ","类别覆盖率须超过小穗面积的一半。")+data.unassigned+
                a.s(" have at least one unassigned trait. Percentages include all spikelets."," 个小穗至少有一项性状未分类。百分比以全部小穗计算。"),14,GRAY,false));
        if(!single)panel.addView(a.text(a.s("Repeated runs count separately. Open Photos to inspect individual records.","重复分析分别计数。打开照片可查看单条记录。"),14,GRAY,false));
        for(Profile.Pass pass:Profile.TRAITS)bars(panel,a.passName(pass),data.counts.get(pass),n);
        if(!single)bars(panel,a.s("Spikelets per photo","每张照片的小穗数"),Distribution.histogram(data.perPhoto),data.perPhoto.size());
        bars(panel,a.s("Mask area (px²)","掩膜面积 (px²)"),Distribution.histogram(data.areas),n);
        panel.addView(a.text(a.s("Pixel areas depend on framing and resolution. Health describes visible stress only.","像素面积受取景和分辨率影响。健康状态仅描述可见的胁迫表现。"),14,GRAY,false));
    }
    void bars(LinearLayout panel,String name,Map<String,Integer> bins,int total) {
        heading(panel,name);
        LinearLayout card=a.column();a.round(card,WHITE,16);a.pad(card,14,10);
        for(Map.Entry<String,Integer> e:bins.entrySet()) {
            int n=e.getValue();
            String key=e.getKey();
            LinearLayout label=a.row();
            a.flex(label,a.text(a.traitName(key),14,INK,false));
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
