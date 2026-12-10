package org.globalwheat.field;

import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import org.json.*;
import static org.globalwheat.field.MainActivity.*;
import static org.globalwheat.field.Store.Photo;

/** One transient view of the currently open JPEG. No cache survives navigation. */
final class DetectionList {
    final MainActivity a;
    final Photo photo;
    final boolean full;
    final int generation;
    final LinearLayout panel;
    final List<CropView> crops=new ArrayList<>();
    final CheckBox focus;
    record Preview(JSONObject item,JSONObject raw,CropData.Bounds box,Path mask,String tip) {}

    DetectionList(MainActivity a,Photo p) {
        this.a=a;photo=p;full=p.full();generation=a.generation;
        LinearLayout tools=a.row();
        a.flex(tools,a.text(a.s("Tap a row for details","点击条目查看详情"),14,GRAY,false));
        focus=new CheckBox(a);
        focus.setText(a.s(a.getString(R.string.focus_mask),"突出掩膜"));focus.setTextColor(GREEN);focus.setTextSize(14);focus.setMinHeight(a.dp(48));
        focus.setChecked(a.review.focusMasks);focus.setEnabled(false);
        focus.setOnCheckedChangeListener((v,on)->{
            a.review.focusMasks=on;
            for(CropView crop:crops)crop.focus(on);
        });
        tools.addView(focus);a.block(tools,6);
        panel=a.column();a.block(panel,4);
        panel.addView(a.text(a.s("Reading saved detections…","正在读取检测结果…"),14,GRAY,false));
        io.execute(this::load);
    }
    private BitSet terminal() {
        if(!full || photo.options().gwhs())return null;
        try {
            JSONArray objects=new JSONObject(Profile.read(Profile.Pass.TERMINAL.file(photo.result()))).getJSONArray("objects");
            for(int i=0;i<objects.length();i++) {
                JSONObject o=objects.getJSONObject(i);
                if(Profile.Pass.TERMINAL.classes[0].equals(o.optString("category")))
                    return CropData.mask(o,photo.w(),photo.h());
            }
            return new BitSet();
        }catch(Exception e){return null;}
    }
    private void load() {
        if(a.generation!=generation)return;
        try {
            JSONArray raw;
            try {raw=new JSONObject(Profile.read(photo.result())).getJSONArray("objects");}
            catch(Exception missing) {
                if(!full)throw missing;
                raw=new JSONArray(); // Saved summary still supplies boxes and traits.
            }
            Map<Integer,JSONObject> byId=CropData.byId(raw);
            JSONArray items=full?new JSONObject(Profile.read(Profile.summary(photo.result()))).getJSONArray("spikelets"):raw;
            Bitmap source=BitmapFactory.decodeFile(photo.file().getPath());
            BitSet tip=terminal();
            List<Preview> rows=new ArrayList<>();
            for(int i=0;i<items.length();i++) {
                if(a.generation!=generation)return;
                JSONObject item=items.getJSONObject(i);
                JSONObject original=byId.get(item.getInt("idx"));
                CropData.Bounds b=CropData.bounds(item.optJSONArray("bbox"),photo.w(),photo.h());
                BitSet bits=CropData.mask(original,photo.w(),photo.h());
                Path path=bits==null || bits.isEmpty()?null:CropView.outline(bits,photo.h());
                rows.add(new Preview(item,original,b,path,CropData.tipOverlap(bits,tip)));
            }
            a.runOnUiThread(()->{
                if(a.isDestroyed()||generation!=a.generation)return;
                panel.removeAllViews();
                for(Preview row:rows)card(source,row);
                focus.setEnabled(source!=null && rows.stream().anyMatch(r->r.mask()!=null));
                if(!full && photo.options().group().equals(Review.SPIKE))
                    panel.addView(a.text(a.s("No saved trait labels for this count. Full profile is available in Capture.","此计数没有性状标签，可在采集页使用综合分析。"),14,GRAY,false));
            });
        }catch(Exception e){a.review.unavailable(panel,generation);}
    }
    private void tag(LinearLayout info,String field,String value,int ink,int fill) {
        LinearLayout line=a.row();
        TextView key=a.text(field,14,GRAY,false);
        line.addView(key,new LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,1f));
        TextView label=a.text(value,14,ink,true);
        label.setMaxWidth(a.dp(112));
        a.pad(label,6,2);a.round(label,fill,6);
        line.addView(label);
        info.addView(line);a.gap(info,3);
    }
    private void trait(LinearLayout info,JSONObject item,Profile.Pass pass) {
        String key=item.optString(pass.id(),Profile.UNKNOWN);
        String label=a.traitName(key);
        if(pass==Profile.Pass.SPOTS) {
            if(key.equals(pass.classes[0]))label=a.s("Present","有");
            if(key.equals(pass.classes[1]))label=a.s("Other","其他");
        }
        boolean muted=key.equals(Profile.UNKNOWN)||key.isEmpty();
        boolean warn=key.startsWith("stressed")||key.startsWith("underdeveloped")||key.startsWith("bleached")||key.startsWith("brown");
        boolean dark=key.startsWith("black");
        int ink=muted?GRAY:dark?0xff79375c:warn?0xff8d4616:GREEN;
        int fill=muted?PAPER:dark?0xfff9e6ef:warn?0xffffeedc:MINT;
        tag(info,a.passName(pass),label,ink,fill);
    }
    private void card(Bitmap source,Preview row) {
        JSONObject item=row.item();
        int idx=item.optInt("idx");
        String title=a.review.name(photo)+" #"+idx;
        LinearLayout card=a.row();a.pad(card,10,10);a.round(card,WHITE,12);a.feedback(card,12);
        CropData.Bounds b=row.box();
        int width=Math.max(80,Math.min(116,(int)(a.getResources().getConfiguration().screenWidthDp*.24f)));
        View preview;
        if(source!=null && b!=null && source.getWidth()==photo.w() && source.getHeight()==photo.h()) {
            CropView crop=new CropView(a,source,new Rect(b.left(),b.top(),b.right(),b.bottom()),row.mask(),focus.isChecked());
            crops.add(crop);preview=crop;
            preview.setContentDescription(title+" crop");
        } else {
            TextView missing=a.text(a.s("No preview","无预览"),14,GRAY,false);missing.setGravity(Gravity.CENTER);preview=missing;
        }
        a.round(preview,PAPER,10);
        card.addView(preview,a.dp(width),a.dp(full?170:105));a.gap(card,12);
        LinearLayout info=a.column();
        LinearLayout nameRow=a.row();
        a.flex(nameRow,a.text(title,16,INK,true));nameRow.addView(a.text("›",22,GREEN,true));info.addView(nameRow);
        info.addView(a.text(a.review.measure(item),14,GRAY,false));a.gap(info,7);
        if(photo.options().gwhs()) {
            GwhsTraits.details(a,info,item,false);
        } else if(full) {
            for(Profile.Pass pass:Profile.TRAITS)trait(info,item,pass);
            a.gap(info,5);
            View rule=new View(a);rule.setBackgroundColor(LINE);
            info.addView(rule,ViewGroup.LayoutParams.MATCH_PARENT,a.dp(1));a.gap(info,6);
            tag(info,a.s("Tip overlap¹","顶端重叠率¹"),row.tip().equals("Unavailable")?a.s("Unavailable","不可用"):row.tip(),GRAY,PAPER);
        }
        if(row.raw()!=null) {
            String category=row.raw().isNull("category")?"":row.raw().optString("category");
            if(!photo.options().gwhs() && !category.isEmpty() && (!full || !category.equalsIgnoreCase("wheat spikelet")))
                info.addView(a.text(category,13,GREEN,true));
            String attrs=CropData.attributes(row.raw());
            if(!attrs.isEmpty())info.addView(a.text(attrs,13,INK,false));
        }
        a.flex(card,info);
        card.setFocusable(true);card.setOnClickListener(v->a.review.inspect(idx));
        panel.addView(card);a.gap(panel,10);
    }
}
