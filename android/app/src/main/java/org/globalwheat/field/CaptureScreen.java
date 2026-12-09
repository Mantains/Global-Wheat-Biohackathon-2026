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

    Parameters request() {
        if (a.prefs.getBoolean("perSpike",false)) return Parameters.spikeWorkflow();
        return a.prefs.getBoolean("full",false) ? Parameters.profile() : a.current(a.model());
    }
    void render() {
        a.field.render();
        LinearLayout targets=a.row();a.round(targets,PAPER,12);a.pad(targets,3,3);
        boolean full=a.prefs.getBoolean("full",false);
        boolean perSpike=a.prefs.getBoolean("perSpike",false);
        String selected=full?"full":a.current(a.model()).group();
        String[] options={"wheat head","wheat spikelet","full"};
        String[] labels={s("Wheat heads","麦穗"),s("Spikelets","小穗"),s("Full profile","综合分析")};
        if (!ModelCatalog.get(a.model()).standard()) {
            selected = full ? "full" : "single";
            options = new String[]{"single", "full"};
            labels = new String[]{s("Single model","单模型"), s("Full profile","综合分析")};
        }
        for(int i=0;i<options.length;i++) {
            String target=options[i];
            boolean active=!perSpike && target.equals(selected);
            if(i>0)a.gap(targets,3);
            TextView choice=a.button(labels[i],active?GREEN:INK,active?MINT:PAPER,()->{
                SharedPreferences.Editor edit=a.prefs.edit().putBoolean("perSpike",false).putBoolean("full",target.equals("full"));
                if(target.startsWith("wheat "))edit.putString("target",target);
                edit.apply();a.draw(true);
            });
            a.mark(choice,active);a.pad(choice,3,6);a.flex(targets,choice);
        }
        a.block(targets,10);
        TextView multi=a.button(s("Count spikelets per spike","逐穗小穗计数"),perSpike?WHITE:GREEN,perSpike?GREEN:MINT,()->{
            a.prefs.edit().putBoolean("perSpike",true).putBoolean("full",false).apply();a.draw(true);
        });
        a.mark(multi,perSpike);a.block(multi,4);
        LinearLayout models=a.row();
        if(perSpike) {
            a.flex(models,a.text(s("SPROUT 2 · Detect spikes, then count spikelets in each spike.",
                    "SPROUT 2 · 先检测麦穗，再逐穗检测小穗。"),15,INK,true));
        } else if(full) {
            a.flex(models,a.text("SPROUT 2",15,INK,true));
            TextView prompts=a.button(s("8 requests / photo  ›","每张 8 次请求  ›"),GREEN,WHITE,()->{
                StringBuilder info=new StringBuilder(s("One ear per photo. These eight prompts are fixed. Choose a single target to edit parameters.","每张照片拍摄一个麦穗。以下八组提示词固定，选择单个目标即可编辑参数。"));
                for(Profile.Pass pass:Profile.Pass.values())info.append("\n\n").append(a.passName(pass)).append("  ·  ").append(pass.model()).append("\n").append(pass.prompt());
                new AlertDialog.Builder(a).setTitle(s("Full profile","综合分析")).setMessage(info)
                        .setPositiveButton(s("Close","关闭"),null).show();
            });
            prompts.setContentDescription(s("View eight fixed prompts per photo","查看每张照片的八组固定提示词"));
            models.addView(prompts);
        } else {
            TextView modelPicker=a.button(Parameters.title(a.model())+"  ▾",INK,WHITE,()->a.choose(null));
            modelPicker.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);a.pad(modelPicker,0,4);
            modelPicker.setContentDescription(s("Model, ","模型，")+Parameters.title(a.model()));
            a.flex(models,modelPicker);a.gap(models,8);
            models.addView(a.button(s("Parameters","参数"),GREEN,WHITE,()->a.configure(a.model(),null)));
        }
        a.block(models,4);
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
        ImageSettings settings = ImagePreferences.read(a.prefs, full || perSpike);
        TextView processing = a.button(s("Image processing", "图像处理") + "   ·   " +
                a.processing.label(settings) + "  ›", GREEN, WHITE, () -> a.processing.capture(full || perSpike));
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
        long done=a.photos.stream().filter(Photo::done).count();
        LinearLayout stats=a.row();
        a.flex(stats,a.text(a.autoLabel(),14,GRAY,false));
        stats.addView(a.text(done+" / "+a.photos.size()+s(" analyzed"," 已分析"),14,INK,true));
        a.block(stats,12);
        if(a.automatic() && !a.prefs.contains("secret"))a.block(a.button(s("Add team key  ›","添加团队密钥  ›"),GREEN,MINT,a::settings),8);
        if(a.paused() || done!=a.photos.size()) {
            long failed=a.photos.stream().filter(p->p.state().equals("failed")).count();
            String pending=(a.photos.size()-done-failed)+s(" pending"," 待处理");
            if(failed>0)pending+="  ·  "+failed+s(" failed"," 失败");
            a.block(a.button((a.paused()?a.queueState()+"  ·  ":"")+pending+s("   /   Queue  ›","   /   队列  ›"),failed>0?RED:GREEN,PAPER,a::goQueue),8);
        }
        a.divider(14);
        LinearLayout recent=a.row();
        a.flex(recent,a.text(s("Records","记录"),19,INK,true));
        recent.addView(a.text(a.photos.size()+s(a.photos.size()==1?" record":" records"," 条记录"),14,GRAY,false));
        a.block(recent,14);
        a.records(false);
    }
}
