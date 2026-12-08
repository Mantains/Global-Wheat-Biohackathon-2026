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
    boolean focusMasks=true;
    Profile.Pass previousLayer=Profile.Pass.SPIKELETS;
    Review(MainActivity a) {this.a=a;}
    void clear() {
        selected.clear();pageSize=30;target="";projectTab=0;projectY=photoY=restoreY=0;
        a.highlight=-1;a.layerRecord=-1;
    }
    void save(Bundle out) {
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
            a.flex(bar,a.text(a.s("Review","查看结果"),23,INK,true));
        } else {
            String parent=a.highlight<0?a.s("Review","查看结果"):section==LIST?a.s("List","列表"):a.s("Photo","照片");
            bar.addView(a.button("‹  "+parent,GREEN,MINT,this::back));a.gap(bar,12);
            a.flex(bar,a.text(a.s("Photo #","照片 #")+a.detail,18,INK,true));

        }
    }
    void project() {
        Map<String,List<Photo>> groups=new LinkedHashMap<>();
        for(Photo p:a.photos)if(p.done())groups.computeIfAbsent(p.options().group(),k->new ArrayList<>()).add(p);
        if(groups.isEmpty()) {
            a.block(a.text(a.s("No saved results","暂无结果"),20,INK,true),20);
            a.block(a.text(a.s("Completed analyses appear here. Use Capture for new photos or check pending work in Queue.","已完成的分析将在这里显示。请在采集页添加照片，或在队列中查看进度。"),15,GRAY,false),8);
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
        List<Photo> subset=new ArrayList<>();
        for(Photo p:all)if(selected.isEmpty() || selected.contains(p.id()))subset.add(p);
        if(subset.isEmpty()){selected.clear();subset.addAll(all);}
        LinearLayout controls=a.row();
        int sum=0;for(Photo p:subset)sum+=p.heads();
        String scope=selected.isEmpty()?a.s("All ","全部 ")+all.size():subset.size()+a.s(" of "," / ")+all.size();
        a.flex(controls,a.text(scope+a.s(" records   ·   "," 条记录   ·   ")+sum+" "+unit(target,sum),14,INK,true));
        controls.addView(a.button(a.s("Filter photos  ▾","筛选照片  ▾"),GREEN,MINT,()->pick(all)));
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
            a.block(a.text(a.s("Open a photo or tap its count to inspect individual ","打开照片或点击计数，逐个查看")+unit(target,2)+".",13,GRAY,false),12);
            for(int i=0;i<Math.min(subset.size(),pageSize);i++)photoRow(subset.get(i));
            if(subset.size()>pageSize)a.block(a.button(a.s("More photos","更多照片"),GREEN,MINT,()->{pageSize+=30;a.draw(true);}),8);
        }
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
                        row(panel,a.s("Photo #","照片 #")+p.id()+"   ·   "+n+a.s(" raw detections"," 个原始检测目标"),a.s("View experimental head masks","查看实验性麦穗掩膜"),()->{
                            rememberProject();a.detail=p.id();section=IMAGE;a.layerRecord=p.id();
                            a.layer=Profile.Pass.HEADS;a.highlight=-1;photoY=0;redraw(0);
                        });
                    });
                }catch(Exception e){a.runOnUiThread(()->panel.addView(a.text(a.s("Photo #","照片 #")+p.id()+a.s(" · Layer unavailable"," · 图层不可用"),14,GRAY,false)));}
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
        LinearLayout card=a.column();a.pad(card,14,13);a.round(card,active?DEEP:WHITE,17);
        LinearLayout line=a.row();a.flex(line,a.text(label,15,active?WHITE:INK,true));
        line.addView(a.text(active?"✓":"›",18,active?GOLD:GREEN,true));card.addView(line);
        int sum=0,count=0;
        boolean filtered=active && !selected.isEmpty();
        if(photos!=null)for(Photo p:photos)if(!filtered || selected.contains(p.id())){sum+=p.heads();count++;}
        card.addView(a.text(photos==null?"—":String.valueOf(sum),30,active?WHITE:GREEN,true));
        card.addView(a.text(photos==null?a.s("No saved counts","暂无计数"):count+(filtered?a.s(" selected"," 条已选"):count==1?a.s(" record"," 条记录"):a.s(" records"," 条记录")),13,active?0xffd5ecdd:GRAY,false));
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
            names[i]="#"+p.id()+"   "+(p.note().isEmpty()?a.date(p):p.note())+"   /   "+a.label(p);
            checked[i]=selected.isEmpty() || selected.contains(p.id());
        }
        AlertDialog d=new AlertDialog.Builder(a).setTitle(a.s("Filter photos","筛选照片"))
            .setMultiChoiceItems(names,checked,(dialog,i,on)->checked[i]=on)
            .setNeutralButton(a.s("All photos","全部照片"),null).setNegativeButton(a.s("Cancel","取消"),null)
            .setPositiveButton(a.s("Apply","应用"),null).show();
        d.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v->{selected.clear();d.dismiss();redraw(0);});
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            Set<Long> next=new HashSet<>();
            for(int i=0;i<checked.length;i++)if(checked[i])next.add(all.get(i).id());
            if(next.isEmpty()){a.toast(a.s("Select at least one photo.","请选择至少一张照片。"));return;}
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
        if(a.library.all)info.addView(a.text(p.sessionName(),12,GRAY,false));
        info.addView(a.text(p.full()?a.s("Full profile","综合分析"):Parameters.title(p.model()),12,GRAY,false));
        info.addView(a.text(a.s("View photo  ›","查看照片  ›"),13,GREEN,true));a.flex(card,info);
        card.setFocusable(true);card.setOnClickListener(v->open(p,IMAGE));
        TextView drill=a.button(a.label(p)+"  ›",GREEN,MINT,()->open(p,LIST));
        a.pad(drill,8,7);drill.setMaxWidth(a.dp(134));card.addView(drill);
        a.block(card,9);
    }
    void countCharts(List<Photo> subset) {
        List<Integer> values=new ArrayList<>();
        int total=0,max=0;
        for(Photo p:subset){values.add(p.heads());total+=p.heads();max=Math.max(max,p.heads());}
        a.block(a.text(String.format(Locale.US,a.s("Mean %.1f per record    /    Peak %d","每条平均 %.1f    /    最大 %d"),total/(double)subset.size(),max),16,INK,true),15);
        a.block(a.text(a.s("Includes zero counts and repeat runs. Tap a record to open its detections.","包含零计数和重复分析。点击记录查看检测结果。"),13,GRAY,false),6);
        LinearLayout panel=a.column();a.block(panel,0);
        bars(panel,a.s("Count distribution","计数分布"),Distribution.histogram(values),values.size());
        heading(panel,a.s("Counts by photo","按照片查看计数"));
        for(int i=0;i<Math.min(pageSize,subset.size());i++) {
            Photo p=subset.get(i);
            LinearLayout r=a.row();a.pad(r,12,6);a.round(r,WHITE,12);
            r.addView(a.text("#"+p.id(),14,INK,true),a.dp(66),a.dp(40));
            ProgressBar b=new ProgressBar(a,null,android.R.attr.progressBarStyleHorizontal);
            b.setMax(Math.max(1,max));b.setProgress(p.heads());a.flex(r,b);a.gap(r,12);
            r.addView(a.text(p.heads()+"  ›",15,GREEN,true));
            r.setOnClickListener(v->open(p,LIST));panel.addView(r);a.gap(panel,5);
        }
        if(subset.size()>pageSize)panel.addView(a.button(a.s("More photos","更多照片"),GREEN,MINT,()->{pageSize+=30;a.draw(true);}));
    }
    void photo(Photo p) {
        String group=p.options().group();
        String plural=group.equals(SPIKE)?a.s("Spikelets","小穗"):group.equals(HEAD)?a.s("Heads","麦穗"):a.s("Objects","目标");
        String note=p.note().isEmpty()?a.date(p):p.note();
        a.block(a.text(a.title()+"   /   "+p.sessionName()+"   /   "+note,14,GRAY,false),6);
        if(a.highlight>=0) {
            focused(p);
            return;
        }
        a.block(a.text(p.full() && section==IMAGE && a.layer==Profile.Pass.HEADS?a.s("Head masks","麦穗掩膜"):a.label(p),24,INK,true),4);
        a.block(a.text(p.full()?a.s("Full profile   ·   SPROUT 2","综合分析   ·   SPROUT 2"):Parameters.title(p.model())+"   /   "+p.options().summary(),13,GRAY,false),2);
        if(!p.full() && section==TRAITS)section=IMAGE;
        tabs(p.full()?new String[]{a.s("Image","图像"),plural,a.s("Traits","性状")}:new String[]{a.s("Image","图像"),plural},section,
                i->{section=i;redraw(0);});
        if(section==IMAGE) {
            a.showImage(p,this::inspect);
            a.block(a.button(a.s("Inspect ","查看")+plural.toLowerCase(Locale.US)+"  ›",WHITE,GREEN,()->{section=LIST;redraw(0);}),12);
        } else if(section==LIST) {
            if(p.heads()==0) {
                a.block(a.text(a.s("No detections in this saved result. Open Image to check the photo.","当前结果未检测到目标，请打开图像查看照片。"),15,GRAY,false),14);
                return;
            }
            if(p.full())a.block(a.text(a.s("¹ Tip overlap is experimental. It measures mask overlap, not a confirmed terminal spikelet.","¹ 顶端重叠率是实验性指标，仅表示掩膜重叠程度，不能确认顶端小穗。"),12,GRAY,false),8);
            new DetectionList(a,p);
        } else loadTraits(Collections.singletonList(p),true);
    }
    void focused(Photo p) {
        a.block(a.text(name(p)+" #"+a.highlight,22,INK,true),6);
        a.showImage(p,null);
        readItems(p);
    }
    String name(Photo p) {
        String group=p.options().group();
        return SPIKE.equals(group)?a.s("Spikelet","小穗"):HEAD.equals(group)?a.s("Head","麦穗"):a.s("Object","目标");
    }
    void readItems(Photo p) {
        int generation=a.generation;
        LinearLayout panel=a.column();a.block(panel,10);
        panel.addView(a.text(a.s("Reading saved detections…","正在读取检测结果…"),14,GRAY,false));
        io.execute(()->{
            try {
                JSONArray items=p.full()?new JSONObject(Profile.read(Profile.summary(p.result()))).getJSONArray("spikelets")
                        :new JSONObject(Profile.read(p.result())).getJSONArray("objects");
                a.runOnUiThread(()->{
                    if(a.generation!=generation||a.isDestroyed())return;
                    panel.removeAllViews();
                    showMetrics(panel,p,items);
                });
            }catch(Exception e){unavailable(panel,generation);}
        });
    }
    String measure(JSONObject item) {
        String key=item.has("area_px")?"area_px":"area";
        String area=item.isNull(key)?a.s("Area unavailable","面积未知"):item.optLong(key)+" px²";
        return area+(item.isNull("score")?"":String.format(Locale.US,a.s("   /   Score %.3f","   /   分数 %.3f"),item.optDouble("score")));
    }
    void showMetrics(LinearLayout panel,Photo p,JSONArray items) {
        int index=0;
        while(index<items.length() && items.optJSONObject(index).optInt("idx")!=a.highlight)index++;
        if(index==items.length()){panel.addView(a.text(a.s("Detection unavailable","检测结果不可用"),15,RED,true));return;}
        final int at=index;
        JSONObject item=items.optJSONObject(at);
        LinearLayout step=a.row();
        TextView prev=a.button(a.s("‹  Previous","‹  上一个"),GREEN,MINT,()->inspect(items.optJSONObject(at-1).optInt("idx")));
        TextView next=a.button(a.s("Next  ›","下一个  ›"),GREEN,MINT,()->inspect(items.optJSONObject(at+1).optInt("idx")));
        prev.setEnabled(at>0);next.setEnabled(at+1<items.length());
        if(!prev.isEnabled())prev.setAlpha(.45f);
        if(!next.isEnabled())next.setAlpha(.45f);
        a.flex(step,prev);TextView pos=a.text((at+1)+a.s(" of "," / ")+items.length(),14,INK,true);a.pad(pos,12,4);step.addView(pos);a.flex(step,next);
        panel.addView(step);a.gap(panel,10);
        if(p.full()) {
            LinearLayout labels=a.column();a.pad(labels,14,10);a.round(labels,DEEP,16);
            for(Profile.Pass pass:Profile.TRAITS) {
                LinearLayout line=a.row();a.pad(line,0,4);
                a.flex(line,a.text(a.passName(pass),14,WHITE,false));
                line.addView(a.text(a.traitName(item.optString(pass.id())),14,GOLD,true));
                labels.addView(line);
            }
            panel.addView(labels);
        }
        heading(panel,a.s("Measurements","测量数据"));
        panel.addView(a.text(measure(item),15,INK,true));
        panel.addView(a.text(a.s("Box [x, y, width, height] in pixels\n","边框 [x, y, 宽, 高]（像素）\n")+item.optJSONArray("bbox"),14,GRAY,false));
        if(!p.full())return;
        heading(panel,a.s("Trait coverage","性状覆盖率"));
        panel.addView(a.text(a.s("Share of the selected mask covered by each class. Over 50% is required for a label.","各类别覆盖当前掩膜的比例。超过 50% 才会分配标签。"),13,GRAY,false));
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
                if(failures>0)panel.addView(a.text(failures+a.s(" unreadable profiles excluded"," 份无法读取的综合分析已排除"),14,RED,true));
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
        hero.addView(a.text(single?a.s("PHOTO REVIEW","照片概览"):a.s("PROJECT REVIEW   /   ","结果概览   /   ")+data.perPhoto.size()+a.s(" PROFILES"," 份综合分析"),12,GOLD,true));
        hero.addView(a.text(n+a.s(" spikelets"," 个小穗"),27,WHITE,true));
        hero.addView(a.text(data.stressed+a.s(" stressed   ·   "," 个受胁迫   ·   ")+data.underdeveloped+a.s(" underdeveloped"," 个发育不全"),14,WHITE,false));
        panel.addView(hero);
        if(data.capped>0)panel.addView(a.text(data.capped+a.s(" profiles reached the 31-instance limit."," 份综合分析达到 31 个实例的上限。"),14,RED,true));
        if(n==0){panel.addView(a.text(a.s("No spikelets detected. Inspect the mask layers.","未检测到小穗，请检查掩膜图层。"),14,GRAY,false));return;}
        a.gap(panel,8);
        panel.addView(a.text(a.s("Each class must cover over half of a spikelet. ","类别覆盖率须超过小穗面积的一半。")+data.unassigned+
                a.s(" have at least one unassigned trait. Percentages include all spikelets."," 个小穗至少有一项性状未分类。百分比以全部小穗计算。"),13,GRAY,false));
        if(!single)panel.addView(a.text(a.s("Repeated runs count separately. Open Photos to inspect individual records.","重复分析分别计数。打开照片可查看单条记录。"),13,GRAY,false));
        for(Profile.Pass pass:Profile.TRAITS)bars(panel,a.passName(pass),data.counts.get(pass),n);
        if(!single)bars(panel,a.s("Spikelets per photo","每张照片的小穗数"),Distribution.histogram(data.perPhoto),data.perPhoto.size());
        bars(panel,a.s("Mask area (px²)","掩膜面积 (px²)"),Distribution.histogram(data.areas),n);
        panel.addView(a.text(a.s("Pixel areas depend on framing and resolution. Health describes visible stress only.","像素面积受取景和分辨率影响。健康状态仅描述可见的胁迫表现。"),13,GRAY,false));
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
