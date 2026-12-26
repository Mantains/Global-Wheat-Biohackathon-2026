package org.globalwheat.field;

import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.graphics.drawable.Drawable;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;
import static org.globalwheat.field.MainActivity.*;
import static org.globalwheat.field.Store.Photo;

/** Capture controls and session summary. Intake owns camera and picker results. */
final class CaptureScreen {
    private final MainActivity a;
    CaptureScreen(MainActivity activity) { a=activity; }
    private String s(String en,String zh) { return a.s(en,zh); }

    private boolean fullSelected() {
        return a.prefs.getBoolean("full", !a.prefs.contains("model"));
    }
    Parameters request() {
        if (a.captureOnly()) return null;
        if (a.prefs.getBoolean("perSpike",false)) return Parameters.spikeWorkflow();
        return fullSelected() ? ProfileSettings.preferred(a.prefs) : a.current(a.model());
    }
    void render() {
        a.field.render();
        modePicker();
        if (!a.captureOnly()) analysisControls();
        photoControls();
        if (!a.captureOnly()) analysisStatus();
        a.divider(14);
        LinearLayout recent=a.row();
        a.flex(recent,a.text(s("Records","记录"),19,INK,true));
        recent.addView(a.text(a.photos.size()+s(a.photos.size()==1?" record":" records"," 条记录"),14,GRAY,false));
        a.block(recent,14);
        a.records(false);
    }

    private void modePicker() {
        boolean local = a.captureOnly();
        LinearLayout row = a.row();
        a.round(row,PAPER,12);
        a.pad(row,3,3);
        TextView only = a.button(s("Capture only","仅采集"),local?GREEN:INK,PAPER,()->{
            if (!local && canSwitch()) {
                a.prefs.edit().putBoolean(Upload.CAPTURE_ONLY,true).apply();
                a.draw(true);
            }
        });
        TextView analysis = a.button(s("With analysis","采集并分析"),local?INK:GREEN,PAPER,()->{
            if (local && canSwitch()) confirmAnalysis();
        });
        a.mark(only,local);
        a.mark(analysis,!local);
        a.flex(row,only);
        a.gap(row,3);
        a.flex(row,analysis);
        a.block(row,12);
        if (local) a.block(a.text(s("WheatVision won’t upload these photos. Camera originals are saved to Gallery.",
                "WheatVision 不会上传这些照片。拍照原图仍保存到相册。"),14,GRAY,false),6);
    }

    private boolean canSwitch() {
        if (!a.intake.inProgress()) return true;
        a.toast(s("Finish saving the current batch before switching modes.","请等本批照片保存完毕后再切换模式。"));
        return false;
    }

    private void confirmAnalysis() {
        String warning = s("Analysis requires a working server and a team key. Existing uploads across projects may resume. Capture-only photos stay on this device.",
                "分析需要可用的服务器和团队密钥。所有项目的原有上传任务可能恢复。仅采集的照片仍保留在本机。");
        new AlertDialog.Builder(a).setTitle(s("Enable analysis?","开启分析？"))
                .setMessage(warning+"\n\n"+a.autoLabel())
                .setNegativeButton(s("Cancel","取消"),null)
                .setPositiveButton(s("Enable analysis","开启分析"),(dialog,which)->{
                    a.prefs.edit().putBoolean(Upload.CAPTURE_ONLY,false).apply();
                    Upload.schedule(a);
                    a.draw(true);
                }).show();
    }

    private void analysisControls() {
        LinearLayout modes=a.column();a.round(modes,PAPER,12);a.pad(modes,3,3);
        LinearLayout targets=a.row();modes.addView(targets);
        boolean full=fullSelected();
        boolean perSpike=a.prefs.getBoolean("perSpike",false);
        String selected=full?"full":a.current(a.model()).group();
        String[] options={"wheat head","wheat spikelet","full","perSpike"};
        String[] labels={s("Wheat heads","麦穗"),s("Spikelets","小穗"),s("Full profile","综合分析"),s("Spikelets per spike","逐穗小穗计数")};
        if (!ModelCatalog.get(a.model()).standard()) {
            selected = full ? "full" : "single";
            options = new String[]{"single", "full","perSpike"};
            labels = new String[]{s("Single model","单模型"), s("Full profile","综合分析"),s("Spikelets per spike","逐穗小穗计数")};
        }
        for(int i=0;i<options.length;i++) {
            String target=options[i];
            boolean active=perSpike ? target.equals("perSpike") : target.equals(selected);
            if(i==2){a.gap(modes,3);targets=a.row();modes.addView(targets);}
            if(i%2==1)a.gap(targets,3);
            TextView choice=a.button(labels[i],active?GREEN:INK,active?MINT:PAPER,()->{
                SharedPreferences.Editor edit=a.prefs.edit().putBoolean("perSpike",target.equals("perSpike")).putBoolean("full",target.equals("full"));
                if(target.startsWith("wheat "))edit.putString("target",target);
                edit.apply();a.draw(true);
            });
            a.mark(choice,active);a.pad(choice,3,6);a.flex(targets,choice);
        }
        a.block(modes,10);
        LinearLayout models=a.row();
        if(perSpike) {
            a.flex(models,a.text(s("SPROUT 2 · Detect spikes, then count spikelets in each spike.",
                    "SPROUT 2 · 先检测麦穗，再逐穗检测小穗。"),15,INK,true));
        } else if(full) {
            Parameters recipe = ProfileSettings.preferred(a.prefs);
            a.flex(models,a.text(ProfileSettings.label(a,recipe),15,INK,true));
            models.addView(a.button(s("Parameters","参数"),GREEN,WHITE,()->
                    ProfileSettings.choose(a,recipe,value->{ProfileSettings.save(a.prefs,value);a.draw(true);})));
        } else {
            TextView modelPicker=a.button(Parameters.title(a.model())+"  ▾",INK,WHITE,()->a.choose(null));
            modelPicker.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);a.pad(modelPicker,0,4);
            modelPicker.setContentDescription(s("Model, ","模型，")+Parameters.title(a.model()));
            a.flex(models,modelPicker);a.gap(models,8);
            models.addView(a.button(s("Parameters","参数"),GREEN,WHITE,()->a.configure(a.model(),null)));
        }
        a.block(models,4);
        if (full && !perSpike) a.block(a.text(s("Frame one ear per photo.","每张照片拍摄一个麦穗。"),14,GRAY,false),0);
        if (!full && !perSpike) {
            Parameters current = a.current(a.model());
            String summary = current.summary();
            if (current.spec().controls().isEmpty() && !current.spec().standard())
                summary = current.spec().description(a.chinese);
            if (current.model.equals(Gateway.WEVIS)) summary += s("  /  no scores","  /  无分数");
            if (current.spec().output() == ModelCatalog.Output.COUNT)
                summary = s("Add example boxes to each photo after capture.", "拍摄后请为每张照片补充示例框。");
            if (current.spec().external()) summary = s("Google Vertex AI · ", "Google Vertex AI · ") + summary;
            a.block(a.text(summary,14,GRAY,false),0);
        }
    }

    private void photoControls() {
        ImagePreferences preset = ImagePreferences.forRequest(request());
        ImageSettings settings = preset.read(a.prefs);
        TextView processing = a.button(s("Image processing", "图像处理") + "   ·   " +
                a.processing.label(settings) + "  ›", GREEN, WHITE, () -> a.processing.capture(preset));
        processing.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        a.pad(processing, 0, 4);
        a.block(processing, 2);
        LinearLayout buttons=a.row();
        TextView camera=a.button(s("Camera","拍照"),INK,BRAND,a.intake::camera);
        camera.setTextSize(16);camera.setMinHeight(a.dp(54));
        camera.setCompoundDrawablesWithIntrinsicBounds(R.drawable.capture,0,0,0);
        camera.setGravity(Gravity.CENTER);
        camera.setCompoundDrawablePadding(a.dp(5));
        a.pad(camera,12,8);
        a.flex(buttons,camera);a.gap(buttons,8);
        TextView gallery=a.button(s("Gallery","相册"),GREEN,MINT,a.intake::gallery);
        Drawable photoIcon=a.getDrawable(R.drawable.gallery).mutate();photoIcon.setTint(GREEN);
        gallery.setCompoundDrawablesWithIntrinsicBounds(photoIcon,null,null,null);
        gallery.setMinHeight(a.dp(54));gallery.setTextSize(16);a.flex(buttons,gallery);a.block(buttons,10);
        if(a.intake.unsaved>0) {
            a.block(a.button(s("Retry saving originals to Gallery","重试保存原图到相册")+" · "+a.intake.unsaved,
                    RED,WHITE,a.intake::retry),6);
        }
    }

    private void analysisStatus() {
        long done=a.photos.stream().filter(Photo::done).count();
        long analyses=a.photos.stream().filter(p->!p.local()).count();
        LinearLayout stats=a.row();
        a.flex(stats,a.text(a.autoLabel(),14,GRAY,false));
        stats.addView(a.text(done+" / "+analyses+s(" analyzed"," 已分析"),14,INK,true));
        a.block(stats,12);
        if(a.automatic() && !a.prefs.contains("secret"))a.block(a.button(s("Add team key  ›","添加团队密钥  ›"),GREEN,MINT,a::settings),8);
        if(a.paused() || done!=analyses) {
            long failed=a.photos.stream().filter(p->p.state().equals("failed")).count();
            String pending=(analyses-done-failed)+s(" pending"," 待处理");
            if(failed>0)pending+="  ·  "+failed+s(" failed"," 失败");
            a.block(a.button((a.paused()?a.queueState()+"  ·  ":"")+pending+s("   /   Queue  ›","   /   队列  ›"),failed>0?RED:GREEN,PAPER,a::goQueue),8);
        }
    }
}
