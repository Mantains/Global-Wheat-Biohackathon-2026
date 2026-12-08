package org.globalwheat.field;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.text.*;
import android.view.*;
import android.widget.*;
import androidx.core.content.FileProvider;
import androidx.core.view.*;
import java.io.*;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.*;
import static android.view.ViewGroup.LayoutParams.*;
import static org.globalwheat.field.Store.Photo;

public class MainActivity extends Activity {
    static final int PAPER=0xfff5f6f0, INK=0xff142e26, GREEN=0xff126148, DEEP=0xff114c3c,
            MINT=0xffdeeee4, GRAY=0xff576e65, WHITE=Color.WHITE, GOLD=0xffffd477, RED=0xffa53e28;
    static final int CAMERA=10, PICK=11, ZIP=12;
    static final ExecutorService io=Executors.newSingleThreadExecutor();
    static final ExecutorService thumbs=Executors.newFixedThreadPool(2);
    static final android.util.LruCache<Long,Bitmap> cache=new android.util.LruCache<>(48);
    final Handler handler=new Handler(Looper.getMainLooper());
    Store db;
    SharedPreferences prefs;
    LinearLayout root, body;
    ScrollView scroll;
    long project, detail, pendingProject;
    String cameraPath, pendingModel, pendingOptions;
    int tab, limit=30;
    volatile int generation;
    final Review review=new Review(this);
    Profile.Pass layer=Profile.Pass.SPIKELETS;
    int highlight=-1;
    long layerRecord=-1;
    List<Photo> photos=Collections.emptyList();
    String lastStatus="";
    final Runnable tick=new Runnable() {
        public void run() {
            List<Photo> current=db.photos(project);
            if(!current.equals(photos) || !lastStatus.equals(status())) {
                // A background pass on another photo must not reset the current zoom or layer.
                if(detail!=0 && photos.stream().anyMatch(p->p.id()==detail && p.done())
                        && current.stream().anyMatch(p->p.id()==detail && p.done()))photos=current;
                else draw(true);
            }
            handler.postDelayed(this,1800);
        }
    };
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        db=Store.get(this);
        prefs=Vault.prefs(this);
        project=prefs.getLong("project",1);
        if(state!=null) {
            cameraPath=state.getString("camera");
            pendingProject=state.getLong("target");
            pendingModel=state.getString("model");
            pendingOptions=state.getString("options","{}");
            tab=state.getInt("tab");
            detail=state.getLong("detail");
            review.restore(state);
        }
        root=column();
        root.setBackgroundColor(PAPER);
        WindowCompat.setDecorFitsSystemWindows(getWindow(),false);
        ViewCompat.setOnApplyWindowInsetsListener(root,(v,insets)->{
            androidx.core.graphics.Insets bars=insets.getInsets(WindowInsetsCompat.Type.systemBars() |
                    WindowInsetsCompat.Type.displayCutout() | WindowInsetsCompat.Type.ime());
            v.setPadding(bars.left,bars.top,bars.right,bars.bottom);
            return insets;
        });
        setContentView(root);
        draw(false);

    }
    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putString("camera",cameraPath);
        out.putLong("target",pendingProject);
        out.putString("model",pendingModel);
        out.putString("options",pendingOptions);
        out.putInt("tab",tab);
        out.putLong("detail",detail);
        review.save(out);
    }
    @Override protected void onResume() { super.onResume(); handler.post(tick); }
    @Override protected void onPause() { handler.removeCallbacks(tick); super.onPause(); }
    @Override public void onBackPressed() {
        if(tab==2 && detail!=0)review.back();
        else if(detail!=0) { detail=0; draw(false); }
        else if(tab!=0) { tab=0; draw(false); }
        else super.onBackPressed();
    }
    int dp(float d) { return Math.round(d*getResources().getDisplayMetrics().density); }
    LinearLayout column() {
        LinearLayout l=new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }
    LinearLayout row() {
        LinearLayout l=new LinearLayout(this);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }
    void pad(View v,int x,int y) { v.setPadding(dp(x),dp(y),dp(x),dp(y)); }
    void round(View v,int color,int r) {
        GradientDrawable bg=new GradientDrawable();
        bg.setColor(color);
        bg.setCornerRadius(dp(r));
        v.setBackground(bg);
    }
    TextView text(String value,int size,int color,boolean bold) {
        TextView t=new TextView(this);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(color);
        if(bold)t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setGravity(Gravity.CENTER_VERTICAL);
        return t;
    }
    TextView button(String value,int fg,int bg,Runnable action) {
        TextView t=text(value,14,fg,true);
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(dp(48));
        pad(t,12,8);
        round(t,bg,14);
        t.setOnClickListener(v->action.run());
        t.setFocusable(true);
        return t;
    }
    void flex(LinearLayout l, View v) { l.addView(v,new LinearLayout.LayoutParams(0,WRAP_CONTENT,1)); }
    void gap(LinearLayout l,int n) { l.addView(new Space(this),dp(n),dp(n)); }
    void block(View v,int top) {
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(MATCH_PARENT,WRAP_CONTENT);
        lp.topMargin=dp(top);
        body.addView(v,lp);
    }
    void toast(String msg) { Toast.makeText(this,msg,Toast.LENGTH_LONG).show(); }
    String model() { return prefs.getString("model",Gateway.SPROUT); }
    boolean paused() { return prefs.getBoolean("paused",false); }
    String status() { return !prefs.contains("secret")?"Key needed":paused()?"Queue paused":"Auto-upload on"; }
    String displayName(String name) {
        if("首次采集".equals(name))return "First project";
        if("公开样图测试".equals(name))return "Public sample";
        return name;
    }
    String title() { return displayName(db.projects().get(project)); }
    void draw(boolean preserve) {
        int y=preserve && scroll!=null?scroll.getScrollY():0;
        generation++;
        photos=db.photos(project);
        lastStatus=status();
        root.removeAllViews();
        LinearLayout bar=row();
        pad(bar,16,6);
        if(tab==2) {
            review.header(bar);
        } else if(detail!=0) {
            bar.addView(button("‹  Back",GREEN,MINT,()->{detail=0;draw(false);}));
            gap(bar,12);
            flex(bar,text("Record #"+detail,19,INK,true));
        } else {
            ImageView logo=new ImageView(this);
            logo.setImageResource(R.drawable.wheat);
            bar.addView(logo,dp(34),dp(34));
            gap(bar,10);
            flex(bar,text("WheatField",19,INK,true));
        }
        if(tab!=2)bar.addView(button("Settings",GREEN,WHITE,this::settings));
        root.addView(bar);
        scroll=new ScrollView(this);
        body=column();
        body.setPadding(dp(18),0,dp(18),dp(28));
        scroll.addView(body);
        root.addView(scroll,new LinearLayout.LayoutParams(MATCH_PARENT,0,1));
        if(detail!=0) {
            Photo p=db.find(detail);
            if(p==null) { detail=0;draw(false);return; }
            if(tab==2)review.photo(p);else showPhoto(p);
        } else {
            LinearLayout projectBar=row();
            TextView select=text(title()+"  ▾",25,INK,true);
            select.setMaxLines(2);
            select.setEllipsize(TextUtils.TruncateAt.END);
            select.setMinHeight(dp(52));
            select.setOnClickListener(v->projects());
            flex(projectBar,select);
            if(tab!=2)projectBar.addView(button("Export ZIP",GREEN,MINT,this::export));
            block(projectBar,6);
            if(tab==0) home();
            if(tab==1) queue();
            if(tab==2) review.project();
            LinearLayout nav=row();
            nav.setBackgroundColor(WHITE);
            pad(nav,12,8);
            String[] tabs={"Capture","Queue","Review"};
            for(int i=0;i<tabs.length;i++) {
                int index=i;
                flex(nav,button(tabs[i],tab==i?GREEN:GRAY,tab==i?MINT:WHITE,()->{
                    if(tab==2 && index!=2)review.rememberProject();
                    tab=index;limit=30;draw(false);
                }));
            }
            root.addView(nav);
        }
        ScrollView target=scroll;
        if(tab==2)review.restoreScroll(target,y);
        else if(y>0)target.post(()->target.scrollTo(0,y));
    }
    void home() {
        LinearLayout hero=column();
        round(hero,DEEP,22);
        pad(hero,20,20);
        hero.addView(text("FIELD CAPTURE    /    "+new SimpleDateFormat("yyyy.MM.dd",Locale.US).format(new Date()),12,GOLD,true));
        gap(hero,12);
        hero.addView(text(photos.size()+(photos.size()==1?" photo":" photos"),30,WHITE,true));
        long done=photos.stream().filter(Photo::done).count();
        hero.addView(text(done+" analyzed   ·   "+status(),14,0xffcde6d7,false));
        gap(hero,20);
        LinearLayout buttons=row();
        flex(buttons,button("Camera",INK,GOLD,this::camera));
        gap(buttons,10);
        flex(buttons,button("Gallery",WHITE,0xff31715e,this::gallery));
        hero.addView(buttons);
        block(hero,12);
        LinearLayout targets=row();
        boolean full=prefs.getBoolean("full",false);
        String selected=full?"full":current(model()).group();
        for(String target:new String[]{"wheat head","wheat spikelet"}) {
            boolean active=target.equals(selected);
            if(targets.getChildCount()>0)gap(targets,8);
            flex(targets,button(target.equals("wheat head")?"Wheat heads":"Spikelets",
                    active?WHITE:GREEN,active?DEEP:WHITE,()->{
                prefs.edit().putBoolean("full",false).putString("target",target).apply();
                draw(true);
            }));
        }
        block(targets,14);
        block(button(full?"✓  Full profile   /   SPROUT 2":"Full profile   /   8 passes",full?INK:GREEN,full?GOLD:WHITE,()->{
            prefs.edit().putBoolean("full",!full).apply();
            draw(true);
        }),8);
        if(full) {
            block(text("One ear per photo. Eight requests per image cover spikelets, development, health, symptoms, black spots, peduncle, heads and experimental tip masks.",13,GRAY,false),8);
        } else {
            if(selected.equals("wheat spikelet"))
                block(text("Photograph one ear close up. Keep all visible spikelets in focus.",13,GRAY,false),6);
            LinearLayout models=row();
            flex(models,button("Model   /   "+Parameters.title(model())+"  ▾",GREEN,WHITE,()->choose(null)));
            gap(models,8);
            models.addView(button(pro()?"Pro mode  •":"Pro mode",pro()?WHITE:GREEN,pro()?GREEN:MINT,()->configure(model(),null)));
            block(models,12);
            block(text(current(model()).summary()+(model().equals(Gateway.WEVIS)?"  /  no scores":""),13,GRAY,false),7);
        }
        if(!prefs.contains("secret")) block(button("Add team key to start uploading  ›",GREEN,MINT,this::settings),12);
        List<Photo> eligible=new ArrayList<>();
        for(Photo saved:photos)if(!saved.full() && !saved.state().equals("active"))eligible.add(saved);
        if(!eligible.isEmpty())block(button("Run full profile on saved photos",GREEN,MINT,()->batch(eligible)),14);
        block(text("Recent records",18,INK,true),22);
        records(false);
    }
    void queue() {
        block(text(status()+"  ·  This project",17,INK,true),16);
        block(text("Uploads run in capture order across projects. Pausing lets the current request finish.",14,GRAY,false),8);
        LinearLayout actions=row();
        flex(actions,button(paused()?"Resume all":"Pause all",WHITE,GREEN,()->{
            if(!prefs.contains("secret")) { settings();return; }
            prefs.edit().putBoolean("paused",!paused()).apply();
            Upload.schedule(this);
            draw(false);
        }));
        gap(actions,8);
        flex(actions,button("Retry failed",GREEN,MINT,()->{
            for(Photo p:photos)if(p.state().equals("failed")) db.state(p.id(),"waiting","",0);
            Upload.schedule(this);
            draw(false);
        }));
        block(actions,16);
        records(true);
    }
    String label(Photo p) {
        if(p.done())return p.options().countLabel(p.heads());
        if(p.state().equals("active"))return "Analyzing";
        if(p.state().equals("failed"))return "Failed";
        return "Queued";
    }
    String date(Photo p) { return new SimpleDateFormat("MM/dd  HH:mm",Locale.US).format(new Date(p.stamp())); }
    void records(boolean queue) {
        int shown=0;
        for(Photo p:photos) {
            if(queue && p.done())continue;
            if(++shown>limit) {
                block(button("Load more",GREEN,MINT,()->{limit+=30;draw(true);}),12);
                break;
            }
            LinearLayout card=row();
            round(card,WHITE,16);
            pad(card,10,10);
            ImageView thumb=new ImageView(this);
            thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
            round(thumb,MINT,10);
            thumb.setClipToOutline(true);
            card.addView(thumb,dp(64),dp(64));
            Bitmap cached=cache.get(p.id());
            if(cached!=null)thumb.setImageBitmap(cached);
            else thumbs.execute(()->{
                BitmapFactory.Options opts=new BitmapFactory.Options();
                opts.inSampleSize=Math.max(2,Integer.highestOneBit(Math.max(p.w(),p.h())/120));
                Bitmap bmp=BitmapFactory.decodeFile(p.file().getPath(),opts);
                if(bmp!=null) {
                    cache.put(p.id(),bmp);
                    runOnUiThread(()->thumb.setImageBitmap(bmp));
                }
            });
            gap(card,12);
            LinearLayout info=column();
            TextView name=text(p.note().isEmpty()?"Sample #"+p.id():p.note(),16,INK,true);
            name.setMaxLines(1);
            name.setEllipsize(TextUtils.TruncateAt.END);
            info.addView(name);
            gap(info,4);
            info.addView(text(date(p)+"   "+(p.full()?"Full profile":Parameters.title(p.model())),12,GRAY,false));
            if(!p.error().isEmpty())info.addView(text(p.error(),12,p.state().equals("active")?GREEN:RED,false));
            flex(card,info);
            TextView badge=text(label(p),13,p.state().equals("failed")?RED:GREEN,true);
            round(badge,p.done()?MINT:PAPER,10);
            pad(badge,9,6);
            card.addView(badge);
            card.setOnClickListener(v->{ detail=p.id();draw(false); });
            block(card,10);
        }
        if(shown==0) {
            TextView empty=text(queue?"No pending photos in this project.":"Take a photo or select several from your gallery. Tap a record to add plot and cultivar notes.",15,GRAY,false);
            pad(empty,18,26);
            round(empty,WHITE,16);
            block(empty,12);
        }
    }
    void batch(List<Photo> photos) {
        String[] names=new String[photos.size()];
        boolean[] checked=new boolean[photos.size()];
        for(int i=0;i<photos.size();i++) {
            Photo p=photos.get(i);
            names[i]="#"+p.id()+"   "+(p.note().isEmpty()?date(p):p.note());
        }
        AlertDialog d=new AlertDialog.Builder(this).setTitle("Profile photos · 8 calls each")
            .setMultiChoiceItems(names,checked,(dialog,i,on)->checked[i]=on)
            .setNeutralButton("Select all",null).setNegativeButton("Cancel",null)
            .setPositiveButton("Run profiles",null).show();
        d.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v->{
            boolean all=true;
            for(boolean on:checked)all&=on;
            for(int i=0;i<checked.length;i++){checked[i]=!all;d.getListView().setItemChecked(i,!all);}
        });
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            List<Photo> batch=new ArrayList<>();
            for(int i=0;i<checked.length;i++)if(checked[i])batch.add(photos.get(i));
            if(batch.isEmpty()){toast("Select at least one photo.");return;}
            d.dismiss();
            toast("Preparing "+batch.size()+" profiles");
            io.execute(()->{
                int added=0;
                for(Photo p:batch)try {db.rerun(p,Parameters.profile());added++;}catch(Exception ignored){}
                if(added>0)Upload.schedule(this);
                String message="Queued "+added+" of "+batch.size()+" profiles";
                runOnUiThread(()->{
                    if(!isDestroyed()){toast(message);if(tab==0 && detail==0){tab=1;draw(false);}}
                });
            });
        });
    }
    void showPhoto(Photo p) {
        block(text(title()+"  /  "+date(p)+"  ·  "+p.w()+" × "+p.h(),14,GRAY,false),10);
        block(text(label(p)+"    "+p.model(),20,INK,true),8);
        block(text(p.options().summary(),14,GRAY,false),4);
        if(p.done())block(button("Open in Review  ›",WHITE,DEEP,()->{
            tab=2;review.open(p,Review.IMAGE);
        }),10);
        showImage(p,null);
        if(!p.full() && !p.state().equals("active"))
            block(button("Run full profile   /   8 passes",WHITE,GREEN,()->rerun(p,Parameters.profile())),12);
        if(p.done() && p.heads()>=(p.model().equals(Gateway.SPROUT)?31:p.model().equals(Gateway.WEVIS)?p.options().limit:Integer.MAX_VALUE))
            block(text("Instance limit reached. Some targets may be missing.",14,RED,true),8);
        if(p.done()) {
            if(!p.options().group().equals("wheat spikelet"))
                block(button("Count spikelets",INK,GOLD,()->rerun(p,Parameters.defaults(Gateway.SPROUT).target("wheat spikelet"))),12);
            block(button("Run again with another model or settings",WHITE,GREEN,()->choose(p)),10);
        }
        if(!p.error().isEmpty())block(text(p.error(),14,p.state().equals("active")?GREEN:RED,false),8);
        if(p.state().equals("failed"))block(button("Retry upload",WHITE,GREEN,()->{
            db.state(p.id(),"waiting","",0); Upload.schedule(this);draw(false);
        }),10);
        block(button(p.note().isEmpty()?"+  Add plot, cultivar or sample notes":p.note()+"   ·   Edit",GREEN,MINT,
                ()->edit("Record notes",p.note(),value->{db.note(p.id(),value);draw(true);})),14);
        if(!p.state().equals("active"))block(button("Delete record",RED,WHITE,()->
            new AlertDialog.Builder(this).setTitle("Delete this photo and result?").setMessage("This cannot be undone.")
                .setNegativeButton("Cancel",null).setPositiveButton("Delete",(d,w)->{
                    if(db.delete(p)) {cache.remove(p.id());detail=0;draw(false);}
                    else toast("Upload in progress. Try again later.");
                }).show()),10);
    }
    void showImage(Photo p,java.util.function.IntConsumer onHit) {
        if(layerRecord!=p.id()){layerRecord=p.id();layer=Profile.Pass.SPIKELETS;highlight=-1;}
        boolean profile=p.full() && p.done();
        Profile.Pass shown=profile?layer:Profile.Pass.SPIKELETS;
        int focus=highlight;
        if(profile && focus<0) {
            block(button("Layer   /   "+shown.title+"  ▾",GREEN,MINT,()->{
                Profile.Pass[] passes=Profile.Pass.values();
                String[] labels=new String[passes.length];
                for(int i=0;i<passes.length;i++)labels[i]=passes[i].title;
                new AlertDialog.Builder(this).setTitle("Inspect raw masks").setItems(labels,(d,i)->{
                    layer=passes[i];highlight=-1;draw(false);
                }).show();
            }),10);

            if(shown==Profile.Pass.TERMINAL || shown==Profile.Pass.HEADS)
                block(text("Exploratory layer. Excluded from spikelet statistics.",13,RED,true),8);
        }
        FrameLayout frame=new FrameLayout(this);
        frame.setBackgroundColor(DEEP);
        block(frame,12);
        frame.getLayoutParams().height=dp(focus>=0?235:320);
        LinearLayout layers=row();
        block(layers,8);
        LinearLayout extra=column();
        block(extra,4);
        int pass=generation;
        io.execute(()->{
            if(pass!=generation)return;
            try {
                Bitmap bmp=BitmapFactory.decodeFile(p.file().getPath());
                if(bmp==null) throw new IOException();
                String raw=p.done()?Profile.read(shown.file(p.result())):null;
                Prediction data=raw==null?null:new Prediction(raw,p.w(),p.h());
                if(data!=null && focus>=0)data.heads.removeIf(head->head.idx()!=focus);
                List<String> legend=new ArrayList<>();
                Map<Integer,Integer> palette=new HashMap<>();
                if(profile && shown.model().equals("sprout2-semantic")) {
                    org.json.JSONArray objects=new org.json.JSONObject(raw).getJSONArray("objects");
                    for(int i=0;i<objects.length();i++) {
                        String category=objects.getJSONObject(i).optString("category","Mask");
                        legend.add(category);
                        palette.put(data.heads.get(i).idx(),Overlay.traitColor(category));
                    }
                }
                Bitmap masks=data==null?null:Overlay.renderMasks(p.w(),p.h(),data,palette);
                runOnUiThread(()->{
                    if(pass!=generation || isDestroyed())return;
                    Overlay overlay=new Overlay(this,bmp,masks,data,palette);
                    overlay.showIds=(profile || onHit!=null) && shown==Profile.Pass.SPIKELETS;
                    if(shown==Profile.Pass.SPIKELETS && focus<0)overlay.onHit=onHit;
                    if(focus>=0)overlay.focusSelection();
                    frame.addView(overlay,MATCH_PARENT,MATCH_PARENT);
                    if(data==null)return;
                    String[] names={"Mask","Boxes","Score"};
                    for(int i=0;i<3;i++) {
                        int layer=i;
                        CheckBox check=new CheckBox(this);
                        if(layer==2 && data.heads.stream().noneMatch(head->head.score()!=null)) {
                            check.setEnabled(false);
                            check.setAlpha(0.5f);
                        }
                        boolean dense=onHit!=null && focus<0 && data.heads.size()>5;
                        if(dense && layer==2)overlay.score=false;
                        if(dense && layer==1)overlay.box=false;
                        check.setChecked(check.isEnabled() && (!dense || layer==0));
                        check.setText(names[i]);
                        check.setOnCheckedChangeListener((v,on)->{
                            if(layer==0)overlay.mask=on;
                            if(layer==1)overlay.box=on;
                            if(layer==2)overlay.score=on;
                            overlay.invalidate();
                        });
                        flex(layers,check);
                    }
                    if(!legend.isEmpty()) {
                        LinearLayout key=column();round(key,DEEP,12);pad(key,12,8);
                        for(int i=0;i<legend.size();i++)key.addView(text("●  "+legend.get(i),14,Overlay.color(data.heads.get(i),palette),true));
                        extra.addView(key);
                    }
                    extra.addView(text(data.heads.isEmpty()?"No matches. Try a different model or target.":overlay.onHit==null?"Pinch to zoom. Drag to inspect details.":"Tap a target for details. Pinch to zoom.",13,GRAY,false));
                    if(!data.warnings.isEmpty())extra.addView(text(data.warnings,13,RED,false));
                });
            } catch(Exception e) { runOnUiThread(()->{
                if(pass==generation)extra.addView(text("Saved image or layer unavailable on this device.",14,RED,true));
            }); }
        });
    }
    void edit(String name,String value,java.util.function.Consumer<String> save) {
        EditText input=new EditText(this);
        input.setText(value);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(160)});
        input.setSingleLine();
        new AlertDialog.Builder(this).setTitle(name).setView(input).setNegativeButton("Cancel",null)
                .setPositiveButton("Save",(d,w)->save.accept(input.getText().toString().trim())).show();
    }
    void projects() {
        Map<Long,String> map=db.projects();
        List<Long> ids=new ArrayList<>(map.keySet());
        List<String> names=new ArrayList<>();
        for(String name:map.values())names.add(displayName(name));
        if(tab!=2) {
            names.add("+ New project");
            names.add("Rename current project");
        }
        new AlertDialog.Builder(this).setTitle("Projects").setItems(names.toArray(new String[0]),(d,i)->{
            if(i<ids.size()) switchTo(ids.get(i));
            else {
                boolean add=i==ids.size();
                edit(add?"New project":"Rename project",add?"":title(),v->{
                    if(v.isEmpty()) {toast("Enter a project name.");return;}
                    switchTo(db.project(add?0:project,v));
                });
            }
        }).show();
    }
    void switchTo(long id) {
        review.clear();
        project=id;
        prefs.edit().putLong("project",id).apply();
        limit=30;if(tab!=2)tab=0;draw(false);
    }
    boolean pro() { return prefs.getBoolean("pro."+model(),false); }
    Parameters current(String id) {
        Parameters settings=prefs.getBoolean("pro."+id,false)
                ?Parameters.read(id,prefs.getString("params."+id,"{}")):Parameters.defaults(id);
        String target=prefs.getString("target","wheat head");
        if(target.codePointCount(0,target.length())>120 && !id.equals(Gateway.SAM))target="wheat head";
        return settings.target(target);
    }
    void choose(Photo repeat) {
        String[] names={"SPROUT 2   /   Up to 31 instances","SAM 3.1   /   Scores and examples","WeVisOne   /   Up to 100, no scores"};
        new AlertDialog.Builder(this).setTitle(repeat==null?"Model for new photos":"Reanalyze #"+repeat.id())
            .setItems(names,(d,i)->{
                String id=Parameters.MODELS[i];
                if(repeat!=null)configure(id,repeat);
                else {
                    String target=prefs.getString("target","wheat head");
                    if(!id.equals(Gateway.SAM) && target.codePointCount(0,target.length())>120) {
                        toast("Choose a shorter target first. This model allows 120 characters.");
                        return;
                    }
                    prefs.edit().putString("model",id).apply();
                    draw(true);
                }
            }).setNegativeButton("Cancel",null).show();
    }
    EditText field(LinearLayout panel,String label,String initial,int type) {
        gap(panel,10);
        panel.addView(text(label,14,INK,true));
        EditText edit=new EditText(this);
        edit.setInputType(type);
        edit.setSingleLine();
        edit.setText(initial);
        edit.setTextSize(16);
        panel.addView(edit);
        return edit;
    }
    void configure(String id,Photo repeat) {
        boolean sam=id.equals(Gateway.SAM), wevis=id.equals(Gateway.WEVIS);
        Parameters initial=Parameters.read(id,prefs.getString("params."+id,"{}"));
        String target=repeat==null?current(id).prompt:repeat.options().prompt;
        if(target.isEmpty())target="wheat head";
        Parameters standard=Parameters.defaults(id).target(target.codePointCount(0,target.length())>120 && !sam?"wheat head":target);
        LinearLayout panel=column();
        pad(panel,22,10);
        Switch enabled=new Switch(this);
        enabled.setText(R.string.pro_mode);
        enabled.setMinHeight(dp(48));
        enabled.setChecked(repeat!=null || prefs.getBoolean("pro."+id,false));
        panel.addView(enabled);
        panel.addView(text(repeat==null?"Applies only to new photos. Turn off to use app defaults.":"This creates a separate record. Your original result and capture settings stay unchanged.",14,GRAY,false));
        TextView defaults=text("Default   /   "+standard.summary(),14,GREEN,true);
        pad(defaults,0,10);
        panel.addView(defaults);
        LinearLayout fields=column();
        panel.addView(fields);
        EditText prompt=field(fields,"Target in English  ·  "+(sam?200:120)+" characters",standard.prompt,InputType.TYPE_CLASS_TEXT);
        EditText threshold=sam?field(fields,"Confidence threshold  ·  0 to 1",Double.toString(initial.threshold),
                InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL):null;
        Spinner sizes=new Spinner(this);
        if(sam) {
            gap(fields,10);
            fields.addView(text("Model input size (px)",14,INK,true));
            ArrayAdapter<Integer> adapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item);
            for(int size:Parameters.SIZES)adapter.add(size);
            sizes.setAdapter(adapter);
            sizes.setSelection(adapter.getPosition(initial.size));
            fields.addView(sizes,MATCH_PARENT,dp(48));
            fields.addView(text(repeat==null?"To add example boxes or points, open a record and choose Run again.":"Use pixels in this "+repeat.w()+" × "+repeat.h()+" image. Label 1 includes an example and 0 excludes it. Leave blank for text only.",13,GRAY,false));
        }
        EditText boxes=sam && repeat!=null?field(fields,"Boxes  ·  [[x,y,width,height,label]]","",InputType.TYPE_CLASS_TEXT):null;
        EditText points=sam && repeat!=null?field(fields,"Points  ·  [[x,y,label]]","",InputType.TYPE_CLASS_TEXT):null;
        EditText limit=wevis?field(fields,"Maximum instances  ·  1 to 100",""+initial.limit,InputType.TYPE_CLASS_NUMBER):null;
        if(!sam)fields.addView(text(wevis?"Higher limits can take longer. This model returns no scores.":"Use one target. SPROUT 2 returns up to 31 instances per photo.",13,GRAY,false));
        fields.setVisibility(enabled.isChecked()?View.VISIBLE:View.GONE);
        enabled.setOnCheckedChangeListener((v,on)->fields.setVisibility(on?View.VISIBLE:View.GONE));
        TextView error=text("",14,RED,true);
        panel.addView(error);
        ScrollView wrap=new ScrollView(this);
        wrap.addView(panel);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(Parameters.title(id)).setView(wrap)
            .setNegativeButton("Cancel",null).setNeutralButton("Reset",null)
            .setPositiveButton(repeat==null?"Save":"Run",null).show();
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v->{
            prompt.setText(standard.prompt);
            if(sam) {threshold.setText(Double.toString(standard.threshold));sizes.setSelection(Arrays.binarySearch(Parameters.SIZES,standard.size));}
            if(wevis)limit.setText(Integer.toString(standard.limit));
            if(boxes!=null) {boxes.setText("");points.setText("");}
            error.setText("");
        });
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            try {
                Parameters opt=enabled.isChecked()?new Parameters(id,prompt.getText().toString(),
                    sam?Double.parseDouble(threshold.getText().toString().replace(',','.')):0.31,
                    sam?(Integer)sizes.getSelectedItem():1008,wevis?Integer.parseInt(limit.getText().toString()):64,
                    boxes==null?"":Parameters.geometry(boxes.getText().toString(),true,repeat.w(),repeat.h()),
                    points==null?"":Parameters.geometry(points.getText().toString(),false,repeat.w(),repeat.h()))
                    :standard;
                if(repeat==null) {
                    SharedPreferences.Editor edit=prefs.edit().putBoolean("pro."+id,enabled.isChecked());
                    if(enabled.isChecked())edit.putString("params."+id,opt.json()).putString("target",opt.prompt);
                    edit.apply();
                    draw(true);
                } else {
                    rerun(repeat,opt);
                }
                dialog.dismiss();
            } catch(IllegalArgumentException ex) {
                error.setText(ex instanceof NumberFormatException?"Enter a valid number.":ex.getMessage());
                wrap.post(()->wrap.fullScroll(View.FOCUS_DOWN));
            }
        });
    }
    void rerun(Photo source,Parameters options) {
        io.execute(()->{
            try {
                long created=db.rerun(source,options);
                Upload.schedule(this);
                runOnUiThread(()->{
                    if(!isDestroyed() && detail==source.id()){detail=created;draw(false);}
                });
            } catch(Exception e) {runOnUiThread(()->toast("Could not copy the photo for analysis."));}
        });
    }
    void settings() {
        LinearLayout panel=column();
        pad(panel,22,10);
        panel.addView(text("Team key  /  "+status(),14,INK,true));
        EditText key=new EditText(this);
        key.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        key.setSingleLine();
        key.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        key.setHint(prefs.contains("secret")?"Leave blank to keep current key":"Enter X-API-Key");
        panel.addView(key);
        panel.addView(text("Android Keystore protects your key. Adding a key starts uploads for all projects to api.global-wheat.com.",13,GRAY,false));
        ScrollView wrap=new ScrollView(this);
        wrap.addView(panel);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Settings").setView(wrap)
            .setNegativeButton("Cancel",null).setNeutralButton("Clear key",(d,w)->{
                try { Vault.save(this,"");draw(true); }catch(Exception e){toast("Could not clear the key.");}
            }).setPositiveButton("Save",(d,w)->{
                String value=key.getText().toString().trim();
                try {
                    if(!value.isEmpty()) {
                        if(!value.matches("[!-~]+")) { toast("Enter only the key value.");return; }
                        Vault.save(this,value);
                        prefs.edit().putBoolean("paused",false).apply();
                    }

                    Upload.schedule(this);
                    draw(true);
                }catch(Exception e){toast("Could not store the key securely.");}
            }).create();
        dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        dialog.show();
    }
    void launch(Intent intent,int code) {
        pendingProject=project;
        Parameters capture=prefs.getBoolean("full",false)?Parameters.profile():current(model());
        pendingModel=capture.model;
        pendingOptions=capture.json();
        try {startActivityForResult(intent,code);}
        catch(ActivityNotFoundException e) {toast("No app can perform this action.");}
    }
    void camera() {
        try {
            File dir=new File(getCacheDir(),"capture");
            dir.mkdirs();
            File f=File.createTempFile("photo_",".jpg",dir);
            cameraPath=f.getPath();
            Uri uri=FileProvider.getUriForFile(this,getPackageName()+".photos",f);
            Intent i=new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
            i.putExtra(MediaStore.EXTRA_OUTPUT,uri);
            i.setClipData(ClipData.newRawUri("capture",uri));
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            launch(i,CAMERA);
        } catch(Exception e) { toast("Could not open the camera. Check available storage."); }
    }
    void gallery() {
        launch(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("image/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true),PICK);
    }
    void export() {
        if(photos.isEmpty()) {toast("This project has no photos.");return;}
        launch(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("application/zip").putExtra(Intent.EXTRA_TITLE,"WheatField-"+project+"-"+System.currentTimeMillis()+".zip"),ZIP);
    }
    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        File capture=request==CAMERA && cameraPath!=null?new File(cameraPath):null;
        if(request==CAMERA)cameraPath=null;
        if(result!=RESULT_OK) { if(capture!=null)capture.delete();return; }
        long target=pendingProject;
        Parameters selected=Parameters.read(pendingModel,pendingOptions);
        if(request==ZIP && data!=null && data.getData()!=null) {
            Uri dest=data.getData();
            List<Photo> snapshot=db.photos(target);
            String name=db.projects().get(target);
            toast("Exporting "+snapshot.size()+" records");
            io.execute(()->{
                try(OutputStream out=getContentResolver().openOutputStream(dest,"wt")) {
                    Export.write(out,name,snapshot);
                    runOnUiThread(()->toast("Project ZIP exported."));
                } catch(Exception e) { runOnUiThread(()->toast("Export failed. Check permissions and storage.")); }
            });
            return;
        }
        List<Uri> uris=new ArrayList<>();
        if(capture!=null)uris.add(Uri.fromFile(capture));
        else if(request==PICK && data!=null) {
            ClipData clip=data.getClipData();
            if(clip!=null)for(int i=0;i<clip.getItemCount();i++)uris.add(clip.getItemAt(i).getUri());
            else if(data.getData()!=null)uris.add(data.getData());
        }
        if(uris.isEmpty())return;
        toast("Processing "+uris.size()+" photos");
        io.execute(()->{
            int ok=0;
            for(Uri uri:uris) {
                try { db.add(target,uri,selected);ok++; }
                catch(Exception ignored) { /* Report the failed count after the batch. */ }
            }
            if(capture!=null)capture.delete();
            if(ok>0)Upload.schedule(this);
            String message="Saved "+ok+" of "+uris.size()+(ok==uris.size()?"":". Check file formats and storage.");
            runOnUiThread(()->{if(!isDestroyed()){draw(false);toast(message);}});
        });
    }
}
