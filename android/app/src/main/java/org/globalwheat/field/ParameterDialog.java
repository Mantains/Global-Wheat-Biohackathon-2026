package org.globalwheat.field;

import android.app.AlertDialog;
import android.text.InputType;
import android.view.View;
import android.widget.*;
import java.util.*;
import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static org.globalwheat.field.MainActivity.*;
import static org.globalwheat.field.Store.Photo;

/** Shared form for capture defaults, a separate repeat, or an in-place queue edit. */
final class ParameterDialog {
    private final MainActivity a;
    private final List<Photo> items;
    private final Photo repeat, single;
    private final boolean editing, batch;
    private final Map<String,LinearLayout> drafts=new HashMap<>();
    private final Map<String,CatalogForm> forms=new HashMap<>();
    private Spinner size;
    private final Map<String,EditText> numbers=new HashMap<>();
    private EditText prompt,boxes,points;
    private TextView model,error,targetLabel;
    private LinearLayout fields,target;
    private String id,original;
    private boolean full;
    private ImageSettings processing;
    private AlertDialog dialog;

    ParameterDialog(MainActivity a,List<Photo> items,Photo repeat) {
        this.a=a;this.items=items;this.repeat=repeat;
        editing=!items.isEmpty();batch=items.size()>1;
        single=batch?null:editing?items.get(0):repeat;
    }
    private Parameters profileDraft;
    private String s(String en,String zh){return a.s(en,zh);}
    void show(String initial,int skipped) {
        Parameters first=editing?items.get(0).options():repeat==null?a.current(initial):repeat.options();
        profileDraft = editing && first.full ? first : ProfileSettings.preferred(a.prefs);
        original=first.prompt;
        boolean mixed=batch && items.stream().anyMatch(p->!p.options().prompt.equals(first.prompt));
        if(mixed)original="";
        if(!editing && original.isEmpty())original="wheat head";
        String title=editing?(batch?s("Edit parameters","编辑参数")+" · "+items.size():s("Edit ","编辑 ")+single.trace().displayLabel()):Parameters.title(initial);
        LinearLayout panel=a.column();a.pad(panel,22,10);
        String note=editing?(batch?s("Apply the model and values below to all editable records.","以下模型与参数将应用到所有可编辑记录。"):
                s("Only this record will change.","仅修改本条记录。")):
                repeat==null?s("Applies only to new photos.","仅应用于新照片。"):s("This creates a separate record. Your original result and capture settings stay unchanged.","将创建独立记录，保留原始结果和采集设置。");
        if(skipped>0)note+=" "+skipped+s(" with results will be skipped."," 条已有结果的记录将跳过。");
        if(batch && items.stream().anyMatch(p->!p.model().equals(first.model) || !p.options().json().equals(first.json())))
            note+=s(" Current settings differ. Check the values before applying."," 当前参数不一致，应用前请核对。");
        panel.addView(a.text(note,14,GRAY,false));
        if(!editing && ModelCatalog.get(initial).standard()) {
            Parameters defaults=Parameters.defaults(initial);
            a.gap(panel,8);
            panel.addView(a.text(s("Default   /   ","默认值   /   ")+defaults.target(
                    original.codePointCount(0,original.length())>120 && !Gateway.SAM.equals(initial)?"wheat head":original).summary(),14,GREEN,true));
        }
        if(editing) {
            a.gap(panel,8);
            model=a.button("",GREEN,MINT,this::choose);
            panel.addView(model);
        }
        if (repeat != null && repeat.original().available()) {
            TextView image = a.button(s("Image processing · Keep JPEG", "图像处理 · 沿用现有 JPEG"), GREEN, MINT, () -> {});
            image.setOnClickListener(v -> a.processing.show(processing,
                    s("Only the new record will change.", "仅应用于新记录。"), true, s("Apply", "应用"), value -> {
                        processing = value;
                        image.setText(a.processing.label(value));
                    }));
            panel.addView(image);
        }
        target=a.column();panel.addView(target);
        targetLabel=a.text("",14,INK,true);a.gap(target,10);target.addView(targetLabel);
        prompt=new EditText(a);prompt.setSingleLine();prompt.setText(original);prompt.setTextSize(16);
        if(mixed)prompt.setHint(s("Different targets · enter one for all","目标不同，请输入统一目标"));
        target.addView(prompt);
        fields=a.column();panel.addView(fields);
        error=a.text("",14,RED,true);panel.addView(error);
        select(initial,editing && first.full);
        ScrollView wrap=new ScrollView(a);wrap.addView(panel);
        dialog=new AlertDialog.Builder(a).setTitle(title).setView(wrap)
            .setNegativeButton(s("Cancel","取消"),null).setNeutralButton(s("Reset","重置"),null)
            .setPositiveButton(batch?s("Apply to ","应用到 ")+items.size():repeat!=null?s("Run","运行"):s("Save","保存"),null).show();
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v->reset());
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            try {
                save(read());
                dialog.dismiss();
            } catch(IllegalArgumentException ex) {
                error.setText(ex instanceof NumberFormatException?s("Enter a valid number.","请输入有效数字。"):ex.getMessage());
                wrap.post(()->wrap.fullScroll(View.FOCUS_DOWN));
            }
        });
    }
    private void choose() {
        a.modelPicker.choose(s("Model","模型"), true, next ->
                select(next == null ? Gateway.SPROUT : next, next == null));
    }
    private void select(String next,boolean profile) {
        id=next;full=profile;
        if(editing)model.setText(String.format(Locale.ROOT,s("Model  ·  %s  ▾","模型  ·  %s  ▾"),
                full?s("Full profile","综合分析"):Parameters.title(id)));
        error.setText("");fields.removeAllViews();
        ModelCatalog.Spec spec = ModelCatalog.get(id);
        target.setVisibility(full || !spec.standard() ? View.GONE : View.VISIBLE);
        if (full) {
            TextView recipe = a.button(ProfileSettings.label(a,profileDraft)+"  ▾",GREEN,MINT,()->{});
            recipe.setOnClickListener(v -> ProfileSettings.choose(a,profileDraft,value -> {
                profileDraft=value;recipe.setText(ProfileSettings.label(a,value)+"  ▾");
            }));
            fields.addView(recipe);
            return;
        }
        if (!spec.standard()) {
            CatalogForm form = forms.computeIfAbsent(id, key -> {
                Parameters initial = a.current(key);
                if (single != null && single.model().equals(key)) initial = single.options();
                else for (Photo p : items) if (p.model().equals(key)) { initial = p.options(); break; }
                return new CatalogForm(a, spec, initial, single);
            });
            fields.addView(form.panel);
            return;
        }
        targetLabel.setText(String.format(Locale.ROOT,s("Target in English  ·  %d characters","英文目标  ·  %d 个字符"),
                Gateway.SAM.equals(id)?200:120));
        fields.addView(drafts.computeIfAbsent(id,this::controls));
    }
    private LinearLayout controls(String key) {
        LinearLayout panel=a.column();
        Parameters initial=a.current(key);
        for(Photo p:items)if(!p.full() && key.equals(p.model())){initial=p.options();break;}
        if(Gateway.SAM.equals(key)) {
            numbers.put(key,a.field(panel,s("Confidence threshold  ·  0 to 1","置信度阈值  ·  0 到 1"),Double.toString(initial.threshold),
                    InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL));
            a.gap(panel,10);
            panel.addView(a.text(s("Model input size (px)","模型输入尺寸（像素）"),14,INK,true));
            size=new Spinner(a);
            ArrayAdapter<Integer> adapter=new ArrayAdapter<>(a,android.R.layout.simple_spinner_dropdown_item);
            for(int n:Parameters.SIZES)adapter.add(n);
            size.setAdapter(adapter);size.setSelection(adapter.getPosition(initial.size));
            panel.addView(size,MATCH_PARENT,a.dp(48));
            if(single!=null) {
                panel.addView(a.text(s("Optional examples in pixels for this ","可选示例，使用这张 ")+single.w()+" × "+single.h()+
                        s(" image. Label 1 includes and 0 excludes."," 图像上的像素坐标。标签 1 表示包含，0 表示排除。"),14,GRAY,false));
                boxes=a.field(panel,s("Boxes  ·  [[x,y,width,height,label]]","边框  ·  [[x,y,宽,高,标签]]"),initial.boxes,InputType.TYPE_CLASS_TEXT);
                points=a.field(panel,s("Points  ·  [[x,y,label]]","点  ·  [[x,y,标签]]"),initial.points,InputType.TYPE_CLASS_TEXT);
            } else panel.addView(a.text(batch?s("Each photo keeps its own SAM boxes and points.","每张照片保留各自的 SAM 框和点。"):
                    s("Add boxes or points with Edit parameters on a queued record.","在待上传记录中点击编辑参数，可添加框或点。"),14,GRAY,false));
        } else if(Gateway.WEVIS.equals(key)) {
            numbers.put(key,a.field(panel,s("Maximum instances  ·  1 to 100","最多实例数  ·  1 到 100"),""+initial.limit,InputType.TYPE_CLASS_NUMBER));
            panel.addView(a.text(s("Higher limits can take longer. This model returns no scores.","上限越大耗时可能越长。此模型不返回分数。"),14,GRAY,false));
        } else panel.addView(a.text(s("Use one target. SPROUT 2 returns up to 31 instances per photo.","请填写单个目标。SPROUT 2 每张照片最多返回 31 个实例。"),14,GRAY,false));
        return panel;
    }
    private void reset() {
        error.setText("");
        if(full){profileDraft=Parameters.profile();select(id,true);return;}
        if(forms.containsKey(id)) { forms.get(id).reset();return; }
        prompt.setText(original);
        Parameters defaults=Parameters.defaults(id);
        if(Gateway.SAM.equals(id)) {
            numbers.get(id).setText(String.format(Locale.ROOT,"%.2f",defaults.threshold));
            size.setSelection(Arrays.binarySearch(Parameters.SIZES,defaults.size));
            if(boxes!=null){boxes.setText("");points.setText("");}
        } else if(Gateway.WEVIS.equals(id))numbers.get(id).setText(String.format(Locale.ROOT,"%d",defaults.limit));
    }
    private Parameters read() {
        if(full)return profileDraft;
        if(forms.containsKey(id))return forms.get(id).read();
        boolean sam=Gateway.SAM.equals(id),wevis=Gateway.WEVIS.equals(id);
        String number=numbers.containsKey(id)?numbers.get(id).getText().toString():"";
        return new Parameters(id,prompt.getText().toString(),
                sam?Double.parseDouble(number.replace(',','.')):0.31,
                sam?(Integer)size.getSelectedItem():1008,wevis?Integer.parseInt(number):64,
                sam && boxes!=null?Parameters.geometry(boxes.getText().toString(),true,single.w(),single.h()):"",
                sam && points!=null?Parameters.geometry(points.getText().toString(),false,single.w(),single.h()):"");
    }
    private void save(Parameters opt) {
        if(editing) {
            if(a.db.updateParameters(items,opt)) {
                a.library.selected.clear();
                a.toast(s("Parameters saved","参数已保存"));
            } else a.toast(s("Records changed. Nothing saved. Select again.","记录状态已变化，未保存，请重新选择。"));
            a.draw(true);
        } else if(repeat!=null)a.rerun(repeat,opt,processing);
        else {
            android.content.SharedPreferences.Editor edit = a.prefs.edit().remove("pro."+id)
                    .putString("model",id).putString("params."+id,opt.json());
            if (opt.spec().standard()) edit.putString("target",opt.prompt);
            edit.apply();
            a.draw(true);
        }
    }
}
