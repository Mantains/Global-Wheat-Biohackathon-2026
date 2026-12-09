package org.globalwheat.field;

import android.app.AlertDialog;
import android.graphics.*;
import android.widget.*;
import java.util.List;
import java.util.Locale;
import static org.globalwheat.field.MainActivity.*;

final class SpikeReview {
    static void render(MainActivity a,Store.Photo p) {
        LinearLayout panel = a.column(); a.block(panel,8);
        int generation = a.generation;
        boolean showPhoto = a.tab==2;
        io.execute(() -> {
            try {
                List<SpikeResults.Spike> spikes = SpikeResults.read(p);
                Bitmap image = BitmapFactory.decodeFile(p.file().getPath());
                if (image == null) throw new java.io.IOException();
                Prediction parent = showPhoto ? new Prediction(Profile.read(p.result()),p.w(),p.h()) : null;
                if(parent!=null) {
                    // Ordinals match the spike rows and export; the raw detector index is preserved in JSON.
                    for(SpikeResults.Spike spike:spikes) {
                        Prediction.Head h=spike.head();
                        parent.heads.set(spike.id()-1,new Prediction.Head(spike.id(),h.x(),h.y(),h.w(),h.h(),h.score(),h.mask()));
                    }
                }
                java.util.Map<Integer,Integer> palette=java.util.Collections.emptyMap();
                Bitmap masks=parent!=null && parent.heads.stream().anyMatch(h->h.mask()!=null)
                        ? Overlay.renderMasks(p.w(),p.h(),parent,palette) : null;
                a.runOnUiThread(() -> {
                    if(a.generation != generation || a.isDestroyed()) { image.recycle(); return; }
                    if(parent!=null) {
                        Overlay overview=new Overlay(a,image,masks,parent,palette);
                        overview.showIds=true;
                        overview.onHit=id->{ if(id>0 && id<=spikes.size()) children(a,image,spikes.get(id-1)); };
                        panel.addView(overview,-1,a.dp(300));
                    }
                    int done=0, total=0;
                    for (SpikeResults.Spike spike : spikes) if(spike.spikelets()!=null) {
                        done++; total+=spike.spikelets().heads.size();
                    }
                    String title = done+"/"+spikes.size()+a.s(" spikes analyzed"," 个穗已分析");
                    if(done==spikes.size()) title += " · "+total+a.s(" spikelets"," 个小穗");
                    panel.addView(a.text(title,18,INK,true));
                    for(SpikeResults.Spike spike : spikes) {
                        LinearLayout row = a.row();
                        row.addView(new CropView(a,image,spike.box(),null,false),a.dp(70),a.dp(62));
                        String count=spike.spikelets()==null ? a.s("Pending","待处理")
                                : spike.spikelets().heads.size()+a.s(" spikelets"," 个小穗");
                        a.flex(row,a.button(a.s("Spike ","麦穗 ")+spike.id()+" · "+count+"  ›",GREEN,WHITE,
                                ()->children(a,image,spike)));
                        panel.addView(row);
                    }
                });
            } catch(Exception e) { a.runOnUiThread(()->{
                if(a.generation==generation && !a.isDestroyed()) panel.addView(a.text(a.s("Cannot read saved spike results.","无法读取已保存的逐穗结果。"),15,RED,false));
            }); }
        });
    }

    private static void children(MainActivity a,Bitmap image,SpikeResults.Spike spike) {
        LinearLayout list=a.column(); a.pad(list,16,8);
        FrameLayout preview=new FrameLayout(a);
        list.addView(preview,-1,a.dp(210));
        preview.addView(new CropView(a,image,spike.box(),null,false));
        if(spike.spikelets()==null) list.addView(a.text(a.s("Pending analysis","等待分析"),16,GRAY,false));
        else {
            list.addView(a.text(spike.spikelets().heads.size()+a.s(" spikelets"," 个小穗"),17,INK,true));
            for(Prediction.Head child : spike.spikelets().heads) {
                Rect rect=SpikeRun.bounds(child,spike.box().width(),spike.box().height());
                rect.offset(spike.box().left,spike.box().top);
                LinearLayout row=a.row();
                row.addView(new CropView(a,image,rect,null,false),a.dp(62),a.dp(54));
                String score=child.score()==null ? "" : String.format(Locale.ROOT," · %.2f",child.score());
                row.addView(a.text(a.s("Spikelet #","小穗 #")+child.idx()+score+"\n"
                        +rect.width()+" × "+rect.height()+" px",15,INK,false));
                list.addView(row);
            }
        }
        ScrollView scroll=new ScrollView(a); scroll.addView(list);
        AlertDialog dialog=new AlertDialog.Builder(a).setTitle(a.s("Spike ","麦穗 ")+spike.id()).setView(scroll)
                .setPositiveButton(a.s("Back to spikes","返回麦穗列表"),null).show();
        if(spike.spikelets()!=null) io.execute(()->{
            Rect box=spike.box();
            Bitmap local=Bitmap.createBitmap(image,box.left,box.top,box.width(),box.height());
            java.util.Map<Integer,Integer> palette=java.util.Collections.emptyMap();
            boolean hasMasks=spike.spikelets().heads.stream().anyMatch(h->h.mask()!=null);
            Bitmap masks=hasMasks ? Overlay.renderMasks(box.width(),box.height(),spike.spikelets(),palette) : null;
            a.runOnUiThread(()->{
                if(a.isDestroyed() || !dialog.isShowing()){
                    if(masks!=null)masks.recycle();
                    if(local!=image)local.recycle();
                    return;
                }
                Overlay overlay=new Overlay(a,local,masks,spike.spikelets(),palette);
                overlay.showIds=true;
                preview.removeAllViews();preview.addView(overlay);
            });
        });
    }
}
