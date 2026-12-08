package org.globalwheat.field;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.content.res.ColorStateList;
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
    // GWHS brand green needs dark text. Use the darker action green on white.
    static final int PAPER=0xfff3f4f5, INK=0xff282f34, GREEN=0xff167549, BRAND=0xff2eb872,
            MINT=0xffe6f6ee, GRAY=0xff53616a, WHITE=Color.WHITE, RED=0xffa43227,
            LINE=0xffdce3e0, DEEP=INK;
    LinearLayout nav,footer;
    final Map<Long,CheckBox> recordChecks=new LinkedHashMap<>();
    static final int CAMERA=10, PICK=11, ZIP=12;
    static final ExecutorService io=Executors.newSingleThreadExecutor();
    static final ExecutorService thumbs=Executors.newFixedThreadPool(2);
    static final android.util.LruCache<Long,Bitmap> cache=new android.util.LruCache<>(48);
    final Handler handler=new Handler(Looper.getMainLooper());
    Store db;
    SharedPreferences prefs;
    LinearLayout root, body;
    ScrollView scroll;
    long project, detail, pendingProject, pendingSession;
    final Library library=new Library(this);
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
            List<Photo> current=scope();
            if(!current.equals(photos) || !lastStatus.equals(status())) {
                // A background pass on another photo must not reset the current zoom or layer.
                if(detail!=0 && photos.stream().anyMatch(p->p.id()==detail && p.done())
                        && current.stream().anyMatch(p->p.id()==detail && p.done()))photos=current;
                else draw(true);
            }
            handler.postDelayed(this,1800);
        }
    };
    boolean chinese;
    String s(String en,String zh){return chinese?zh:en;}
    List<Photo> scope(){
        List<Photo> list=db.photos(project);
        if(tab==0 || (tab==2 && !library.all))list.removeIf(p->p.session()!=library.session);
        if(prefs.getBoolean("oldest",false) && tab!=1)Collections.reverse(list);
        return list;
    }
    String passName(Profile.Pass pass) {
        if(!chinese)return pass.title;
        return switch(pass) {
            case SPIKELETS -> "小穗";
            case DEVELOPMENT -> "发育";
            case HEALTH -> "健康";
            case SYMPTOMS -> "症状";
            case SPOTS -> "黑斑";
            case PEDUNCLE -> "穗下节";
            case HEADS -> "麦穗";
            case TERMINAL -> "顶端小穗（实验性）";
        };
    }
    String traitName(String raw) {
        String name=Profile.shortName(raw);
        if(!chinese)return name;
        return switch(name) {
            case "Healthy" -> "健康";
            case "Stressed" -> "受胁迫";
            case "Normal" -> "正常";
            case "Underdeveloped" -> "发育不全";
            case "Black spotted" -> "有黑斑";
            case "Blackened" -> "发黑";
            case "Bleached" -> "白化";
            case "Brown" -> "褐色";
            case "Green" -> "绿色";
            case "Other" -> "其他";
            case "Unassigned" -> "未分类";
            default -> name;
        };
    }
    void language() {
        String lang=prefs.getString("language","en");
        chinese=lang.equals("zh") || (lang.equals("system") && Locale.getDefault().getLanguage().equals("zh"));
    }
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        db=Store.get(this);
        prefs=Vault.prefs(this);
        project=prefs.getLong("project",1);
        if(!db.projects().containsKey(project)) {
            project=db.projects().keySet().iterator().next();
            prefs.edit().putLong("project",project).apply();
        }
        language();library.restore();
        review.focusMasks=prefs.getBoolean("focus",true);
        if(state!=null) {
            cameraPath=state.getString("camera");
            pendingProject=state.getLong("target");
            pendingSession=state.getLong("pendingSession",library.session);
            library.all=state.getBoolean("allSessions");
            library.kind=state.getString("kind");
            limit=state.getInt("limit",30);
            long[] checked=state.getLongArray("checkedRecords");
            if(checked!=null)for(long id:checked)library.selected.add(id);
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
        out.putLong("pendingSession",pendingSession);
        out.putBoolean("allSessions",library.all);
        out.putString("kind",library.kind);
        out.putInt("limit",limit);
        out.putLongArray("checkedRecords",library.selected.stream().mapToLong(Long::longValue).toArray());
        out.putString("model",pendingModel);
        out.putString("options",pendingOptions);
        out.putInt("tab",tab);
        out.putLong("detail",detail);
        review.save(out);
    }
    @Override protected void onResume() { super.onResume(); handler.post(tick); }
    @Override protected void onPause() { handler.removeCallbacks(tick); super.onPause(); }
    @Override public void onBackPressed() {
        if(!library.selected.isEmpty()){library.clearSelection();return;}
        if(tab==2 && detail!=0)review.back();
        else if(detail!=0) { detail=0; draw(false); }
        else if(tab==3 && library.kind!=null){library.kind=null;draw(false);}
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
    void feedback(View v,int radius) {
        GradientDrawable mask=new GradientDrawable();
        mask.setColor(WHITE);mask.setCornerRadius(dp(radius));
        v.setForeground(new RippleDrawable(ColorStateList.valueOf(0x302eb872),null,mask));
        v.setFocusable(true);
    }
    void divider(int top) {
        View line=new View(this);line.setBackgroundColor(LINE);
        block(line,top);line.getLayoutParams().height=dp(1);
    }
    void mark(TextView t,boolean active) {
        t.setSelected(active);
        if(active) {
            GradientDrawable fill=new GradientDrawable();
            fill.setColor(MINT);fill.setCornerRadius(dp(10));fill.setStroke(dp(2),GREEN);
            t.setBackground(fill);
        }
    }
    TextView text(String value,int size,int color,boolean bold) {
        TextView t=new TextView(this);
        t.setText(value);
        t.setTextSize(size);
        t.setTypeface(Typeface.create("sans-serif",bold?Typeface.BOLD:Typeface.NORMAL));
        t.setFontFeatureSettings("tnum");
        t.setTextColor(color);

        t.setGravity(Gravity.CENTER_VERTICAL);
        return t;
    }
    TextView button(String value,int fg,int bg,Runnable action) {
        TextView t=text(value,14,fg,true);
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(dp(48));
        pad(t,12,8);
        round(t,bg,10);feedback(t,10);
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
    boolean automatic(){return Upload.automatic(prefs);}
    String autoLabel(){return automatic()?s("Auto-upload on","自动上传已开启"):s("Auto-upload off","自动上传已关闭");}
    String status() {
        return autoLabel()+" / "+queueState();
    }
    String queueState() {
        if(paused())return s("Queue paused","队列已暂停");
        if(!prefs.contains("secret"))return s("Key needed","需要密钥");
        return automatic()?s("Ready","已就绪"):s("Manual upload","手动上传");
    }
    void goQueue(){
        if(tab==2 && detail==0)review.rememberProject();
        detail=0;tab=1;highlight=-1;layerRecord=-1;limit=30;draw(false);
    }
    void updateSelection() {
        for(Map.Entry<Long,CheckBox> e:recordChecks.entrySet()){
            CheckBox check=e.getValue();
            boolean on=library.selected.contains(e.getKey());
            check.setChecked(on);
            View card=(View)check.getParent();
            round(card,on?MINT:WHITE,10);
        }
        footer.removeAllViews();
        footer.addView(library.selected.isEmpty()?nav:library.toolbar());
    }
    String displayName(String name) {
        if("首次采集".equals(name))return s("First project","首次采集");
        if("公开样图测试".equals(name))return s("Public sample","公开样图测试");
        return name;
    }
    String title() { return displayName(db.projects().get(project)); }
    void draw(boolean preserve) {
        int y=preserve && scroll!=null?scroll.getScrollY():0;
        generation++;
        photos=scope();
        if(detail!=0 || !(tab==0 || (tab==3 && library.kind!=null)))library.selected.clear();
        lastStatus=status();
        root.removeAllViews();
        recordChecks.clear();review.detach();footer=null;nav=null;
        LinearLayout bar=row();
        pad(bar,16,4);bar.setBackgroundColor(WHITE);
        if(tab==2) {
            review.header(bar);
        } else if(detail!=0) {
            bar.addView(button(s("‹  Back","‹  返回"),GREEN,MINT,()->{detail=0;draw(false);}));
            gap(bar,12);
            flex(bar,text(s("Record #","记录 #")+detail,19,INK,true));
        } else {
            View accent=new View(this);round(accent,BRAND,2);bar.addView(accent,dp(5),dp(26));gap(bar,9);
            flex(bar,text(tab==3?s("Library","资料库"):tab==1?s("Queue","队列"):"WheatField",21,INK,true));
        }
        bar.addView(button(s("Settings","设置"),GREEN,WHITE,this::settings));
        root.addView(bar);
        scroll=new ScrollView(this);
        body=column();body.setBackgroundColor(tab==0?WHITE:PAPER);
        body.setPadding(dp(16),0,dp(16),dp(24));
        scroll.addView(body);
        root.addView(scroll,new LinearLayout.LayoutParams(MATCH_PARENT,0,1));
        if(detail!=0) {
            Photo p=db.find(detail);
            if(p==null) { detail=0;draw(false);return; }
            if(tab==2)review.photo(p);else showPhoto(p);
        } else {
            library.bar();
            if(tab==0) home();
            if(tab==1) queue();
            if(tab==2) review.project();
            if(tab==3) library.tree();
            nav=row();
            nav.setBackgroundColor(WHITE);
            pad(nav,8,6);
            String[] tabs={s("Capture","采集"),s("Queue","队列"),s("Review","查看结果"),s("Library","资料库")};
            for(int i=0;i<tabs.length;i++) {
                int index=i;
                TextView navButton=button(tabs[i],tab==i?GREEN:GRAY,tab==i?MINT:WHITE,()->{
                    if(tab==2 && index!=2)review.rememberProject();
                    if(index==3)library.kind=null;
                    tab=index;limit=30;draw(false);
                });
                int[] icons={R.drawable.capture,R.drawable.queue,R.drawable.review,R.drawable.library};
                Drawable icon=getDrawable(icons[i]).mutate();icon.setTint(tab==i?GREEN:GRAY);
                navButton.setCompoundDrawablesWithIntrinsicBounds(null,icon,null,null);
                navButton.setCompoundDrawablePadding(dp(2));navButton.setSelected(index==tab);
                pad(navButton,2,5);flex(nav,navButton);
            }
            footer=column();root.addView(footer);updateSelection();
        }
        ScrollView target=scroll;
        if(tab==2)review.restoreScroll(target,y);
        else if(y>0)target.post(()->target.scrollTo(0,y));
    }
    void home() {
        LinearLayout targets=row();round(targets,PAPER,12);pad(targets,3,3);
        boolean full=prefs.getBoolean("full",false);
        String selected=full?"full":current(model()).group();
        String[] options={"wheat head","wheat spikelet","full"};
        String[] labels={s("Wheat heads","麦穗"),s("Spikelets","小穗"),s("Full profile","综合分析")};
        for(int i=0;i<options.length;i++) {
            String target=options[i];
            boolean active=target.equals(selected);
            if(i>0)gap(targets,3);
            TextView choice=button(labels[i],active?GREEN:INK,active?MINT:PAPER,()->{
                SharedPreferences.Editor edit=prefs.edit().putBoolean("full",target.equals("full"));
                if(!target.equals("full"))edit.putString("target",target);
                edit.apply();draw(true);
            });
            mark(choice,active);pad(choice,3,6);flex(targets,choice);
        }
        block(targets,10);
        LinearLayout models=row();
        if(full) {
            flex(models,text("SPROUT 2",15,INK,true));
            TextView prompts=button(s("8 requests / photo  ›","每张 8 次请求  ›"),GREEN,WHITE,()->{
                StringBuilder info=new StringBuilder(s("One ear per photo. These eight prompts are fixed. Choose a single target to edit parameters.","每张照片拍摄一个麦穗。以下八组提示词固定，选择单个目标即可编辑参数。"));
                for(Profile.Pass pass:Profile.Pass.values())info.append("\n\n").append(passName(pass)).append("  ·  ").append(pass.model()).append("\n").append(pass.prompt());
                new AlertDialog.Builder(this).setTitle(s("Full profile","综合分析")).setMessage(info)
                        .setPositiveButton(s("Close","关闭"),null).show();
            });
            prompts.setContentDescription(s("View eight fixed prompts per photo","查看每张照片的八组固定提示词"));
            models.addView(prompts);
        } else {
            TextView modelPicker=button(Parameters.title(model())+"  ▾",INK,WHITE,()->choose(null));
            modelPicker.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);pad(modelPicker,0,4);
            modelPicker.setContentDescription(s("Model, ","模型，")+Parameters.title(model()));
            flex(models,modelPicker);gap(models,8);
            models.addView(button(s("Parameters","参数"),GREEN,WHITE,()->configure(model(),null)));
        }
        block(models,4);
        if(!full)block(text(current(model()).summary()+(model().equals(Gateway.WEVIS)?s("  /  no scores","  /  无分数"):""),14,GRAY,false),0);
        LinearLayout buttons=row();
        TextView camera=button(s("Camera","拍照"),INK,BRAND,this::camera);
        camera.setTextSize(16);camera.setMinHeight(dp(54));
        camera.setCompoundDrawablesWithIntrinsicBounds(R.drawable.capture,0,0,0);
        camera.setGravity(Gravity.CENTER);
        camera.setCompoundDrawablePadding(dp(5));
        pad(camera,12,8);
        flex(buttons,camera);gap(buttons,8);
        TextView gallery=button(s("Gallery","相册"),GREEN,MINT,this::gallery);
        Drawable photoIcon=getDrawable(R.drawable.gallery).mutate();photoIcon.setTint(GREEN);
        gallery.setCompoundDrawablesWithIntrinsicBounds(photoIcon,null,null,null);
        gallery.setMinHeight(dp(54));gallery.setTextSize(16);flex(buttons,gallery);block(buttons,10);
        long done=photos.stream().filter(Photo::done).count();
        LinearLayout stats=row();
        flex(stats,text(autoLabel(),14,GRAY,false));
        stats.addView(text(done+" / "+photos.size()+s(" analyzed"," 已分析"),14,INK,true));
        block(stats,12);
        if(automatic() && !prefs.contains("secret"))block(button(s("Add team key  ›","添加团队密钥  ›"),GREEN,MINT,this::settings),8);
        if(paused() || done!=photos.size()) {
            long failed=photos.stream().filter(p->p.state().equals("failed")).count();
            String pending=(photos.size()-done-failed)+s(" pending"," 待处理");
            if(failed>0)pending+="  ·  "+failed+s(" failed"," 失败");
            block(button((paused()?queueState()+"  ·  ":"")+pending+s("   /   Queue  ›","   /   队列  ›"),failed>0?RED:GREEN,PAPER,this::goQueue),8);
        }
        divider(14);
        LinearLayout recent=row();
        flex(recent,text(s("Records","记录"),19,INK,true));
        recent.addView(text(photos.size()+s(photos.size()==1?" record":" records"," 条记录"),14,GRAY,false));
        block(recent,14);
        records(false);
    }
    void queue() {
        LinearLayout summary=column();round(summary,WHITE,12);pad(summary,16,14);
        summary.addView(text(autoLabel(),16,INK,true));
        gap(summary,6);
        long pending=photos.stream().filter(p->!p.done()).count();
        long failures=photos.stream().filter(p->p.state().equals("failed")).count();
        long active=photos.stream().filter(p->p.state().equals("active")).count();
        String state=paused() || !prefs.contains("secret")?queueState():active>0?s("Analyzing","分析中"):
                pending==0?s("Queue empty","队列为空"):automatic()?s("Automatic queue","自动队列"):s("Manual upload","手动上传");
        summary.addView(text(state+"  ·  "+(pending-failures-active)+s(" waiting"," 等待中")+"  ·  "+failures+s(" failed"," 失败"),14,failures>0?RED:GRAY,false));
        block(summary,12);
        if(automatic())block(text(s("Uploads run in capture order across projects. Pausing lets the current request finish.","所有项目按采集顺序上传。暂停后，当前请求会继续完成。"),14,GRAY,false),8);
        else block(text(s("New photos stay on this phone. Upload waiting records in this project once, or enable Auto-upload in Settings.","新照片只保存在手机上。可单次上传此项目待处理的记录，或在设置中开启自动上传。"),14,GRAY,false),8);
        long[] waiting=photos.stream().filter(p->p.state().equals("waiting") || p.state().equals("active")).mapToLong(Photo::id).sorted().toArray();
        if(!automatic() && waiting.length>0) {
            String upload=prefs.contains("secret")?s("Upload once","单次上传")+" · "+waiting.length:s("Add team key","添加团队密钥");
            TextView once=button(upload,INK,BRAND,()->{
                if(!prefs.contains("secret")){settings();return;}
                Upload.once(this,project,waiting);
                toast(s("Scheduled for upload when connected","已安排联网后上传"));
            });
            once.setEnabled(!paused());if(paused())once.setAlpha(.45f);
            block(once,12);
            if(paused())block(text(s("Resume the queue to upload once.","请先恢复队列再单次上传。"),14,GRAY,false),6);
        }
        LinearLayout actions=row();
        flex(actions,button(paused()?s("Resume all","全部恢复"):s("Pause all","全部暂停"),paused()?WHITE:GREEN,paused()?GREEN:WHITE,()->{
            if(paused() && !prefs.contains("secret")) { settings();return; }
            prefs.edit().putBoolean("paused",!paused()).apply();
            Upload.schedule(this);
            draw(false);
        }));
        if(failures>0)gap(actions,8);
        if(failures>0)flex(actions,button(automatic()?s("Retry failed","重试失败记录"):s("Requeue failed","失败记录重新排队"),GREEN,MINT,()->{
            for(Photo p:photos)if(p.state().equals("failed")) db.state(p.id(),"waiting","",0);
            Upload.schedule(this);
            draw(false);
        }));
        block(actions,16);
        records(true);
    }
    String label(Photo p) {
        if(p.done())return chinese?p.heads()+" "+review.unit(p.options().group(),p.heads()):p.options().countLabel(p.heads());
        if(p.state().equals("active"))return s("Analyzing","分析中");
        if(p.state().equals("failed"))return s("Failed","分析失败");
        return s("Queued","待分析");
    }
    String date(Photo p) { return new SimpleDateFormat("MM/dd  HH:mm",Locale.US).format(new Date(p.stamp())); }
    String analysisTime(Photo p) {
        long time=p.analyzed();
        if(time==0)time=(p.full()?Profile.summary(p.result()):p.result()).lastModified();
        if(time==0)return s("Analyzed · time unavailable","已分析 · 时间未知");
        return (p.analyzed()>0?s("Analyzed ","分析完成 "):s("Result saved ","结果保存 "))+new SimpleDateFormat("yyyy-MM-dd HH:mm",Locale.US).format(new Date(time));
    }
    String compactTime(Photo p) {
        long time=p.analyzed()>0?p.analyzed():(p.full()?Profile.summary(p.result()):p.result()).lastModified();
        if(time==0)return s("Analyzed","已分析");
        java.time.LocalDate day=java.time.Instant.ofEpochMilli(time).atZone(java.time.ZoneId.systemDefault()).toLocalDate();
        String pattern=day.equals(java.time.LocalDate.now())?"HH:mm":day.getYear()==java.time.LocalDate.now().getYear()?"MM/dd HH:mm":"yyyy/MM/dd HH:mm";
        return (p.analyzed()>0?s("Analyzed","已分析"):s("Result saved","结果保存"))+" · "+new SimpleDateFormat(pattern,Locale.US).format(new Date(time));
    }
    void records(boolean queue){records(queue,photos);}
    void records(boolean queue,List<Photo> records) {
        if(!queue){
            library.scope(records);
            if(records.stream().anyMatch(p->p.state().equals("active")))
                block(text(s("Records being analyzed cannot be selected.","正在分析的记录暂时无法选择。"),12,GRAY,false),6);
        }
        int shown=0;
        for(Photo p:records) {
            if(queue && p.done())continue;
            if(++shown>limit) {
                block(button(s("Load more","加载更多"),GREEN,MINT,()->{limit+=30;draw(true);}),12);
                break;
            }
            LinearLayout card=row();
            round(card,WHITE,10);feedback(card,10);
            pad(card,tab==0?4:10,12);
            ImageView thumb=new ImageView(this);
            thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
            round(thumb,MINT,10);
            thumb.setClipToOutline(true);
            card.addView(thumb,dp(60),dp(72));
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
            TextView name=text("#"+p.id()+"  "+(p.note().isEmpty()?library.label(p.kind()):p.note()),16,INK,true);
            name.setMaxLines(1);
            name.setEllipsize(TextUtils.TruncateAt.END);
            info.addView(name);
            gap(info,4);
            String model=p.full()?s("Full profile","综合分析"):Parameters.title(p.model());
            if(queue)info.addView(text(p.sessionName()+"  ·  "+date(p),14,GRAY,false));
            if(p.done()) {
                info.addView(text(model+"  ·  "+label(p),14,GRAY,false));
                info.addView(text(compactTime(p),14,GREEN,false));
            }else{
                info.addView(text(model+(queue?"":"  ·  "+date(p)),14,GRAY,false));
                info.addView(text(label(p),14,p.state().equals("failed")?RED:GREEN,true));
            }
            if(!p.error().isEmpty())info.addView(text(p.error(),14,p.state().equals("active")?GREEN:RED,false));
            flex(card,info);
            if(!queue) {
                CheckBox check=new CheckBox(this);
                check.setChecked(library.selected.contains(p.id()));
                check.setEnabled(!p.state().equals("active"));
                check.setContentDescription(s("Select record #","选择记录 #")+p.id());
                check.setOnClickListener(v->library.toggle(p));
                card.addView(check,dp(48),dp(48));
                recordChecks.put(p.id(),check);
                card.setOnLongClickListener(v->{library.toggle(p);return true;});
            }
            else card.addView(text("›",24,GREEN,true));
            card.setOnClickListener(v->{
                if(!library.selected.isEmpty())library.toggle(p);
                else {detail=p.id();draw(false);}
            });
            if(tab==0 && shown>1)divider(0);
            block(card,tab==0?2:8);
        }
        if(shown==0) {
            TextView empty=text(queue?s("No pending photos in this project.","此项目没有待处理的照片。"):s("Take a photo or select several from your gallery. Tap a record to add plot and cultivar notes.","拍照或从相册选择照片。点击记录可添加地块和品种备注。"),15,GRAY,false);
            pad(empty,18,26);
            round(empty,WHITE,16);
            block(empty,12);
        }
    }
    void batch(List<Photo> batch) {
        new AlertDialog.Builder(this).setTitle(s("Run full profiles?","开始综合分析？"))
            .setMessage(batch.size()+s(" records · 8 requests each. Originals are kept."," 条记录，每条 8 次请求，原记录保留。")
                +(automatic()?"":s(" Auto-upload is off. Start uploads in Queue.","自动上传已关闭，请在队列中手动上传。")))
            .setNegativeButton(s("Cancel","取消"),null).setPositiveButton(s("Queue","加入队列"),(d,w)->{
            library.clearSelection();
            toast(s("Preparing ","正在准备 ")+batch.size()+s(" profiles"," 份综合分析"));
            io.execute(()->{
                int added=0;
                for(Photo p:batch)try {db.rerun(p,Parameters.profile());added++;}catch(Exception ignored){}
                if(added>0)Upload.schedule(this);
                String message=s("Queued ","已加入队列 ")+added+s(" of "," / ")+batch.size()+s(" profiles"," 份综合分析");
                runOnUiThread(()->{
                    if(!isDestroyed()){toast(message);if((tab==0 || tab==3) && detail==0 && library.selected.isEmpty()){tab=1;draw(false);}}
                });
            });
        }).show();
    }
    void showPhoto(Photo p) {
        block(text(title()+"  /  "+p.sessionName()+"  /  "+date(p)+"  ·  "+p.w()+" × "+p.h(),14,GRAY,false),10);
        block(text(label(p)+"    "+p.model(),20,INK,true),8);
        if(p.done())block(text(analysisTime(p),13,GREEN,false),5);
        block(button(s("Manage record","管理记录"),GREEN,MINT,()->library.actions(p)),8);
        block(text(p.options().summary(),14,GRAY,false),4);
        if(p.done())block(button(s("Open in Review  ›","查看结果  ›"),WHITE,GREEN,()->{
            library.session=p.session();library.all=false;library.kind=null;
            prefs.edit().putLong("session."+project,p.session()).apply();tab=2;review.open(p,Review.IMAGE);
        }),10);
        showImage(p,null);
        if(!p.full() && !p.state().equals("active"))
            block(button(s("Run full profile   /   8 passes","综合分析   /   8 次请求"),WHITE,GREEN,()->rerun(p,Parameters.profile())),12);
        if(p.done() && p.heads()>=(p.model().equals(Gateway.SPROUT)?31:p.model().equals(Gateway.WEVIS)?p.options().limit:Integer.MAX_VALUE))
            block(text(s("Instance limit reached. Some targets may be missing.","已达到实例数量上限，部分目标可能遗漏。"),14,RED,true),8);
        if(p.done()) {
            if(!p.options().group().equals("wheat spikelet"))
                block(button(s("Count spikelets","小穗计数"),INK,BRAND,()->rerun(p,Parameters.defaults(Gateway.SPROUT).target("wheat spikelet"))),12);
            block(button(s("Run again with another model or settings","更换模型或参数重新分析"),WHITE,GREEN,()->choose(p)),10);
        }
        if(!p.error().isEmpty())block(text(p.error(),14,p.state().equals("active")?GREEN:RED,false),8);
        if(p.state().equals("failed"))block(button(automatic()?s("Retry upload","重试上传"):s("Return to queue","重新加入队列"),WHITE,GREEN,()->{
            db.state(p.id(),"waiting","",0); Upload.schedule(this);draw(false);
        }),10);
        block(button(p.note().isEmpty()?s("+  Add plot, cultivar or sample notes","＋ 添加地块、品种或样本备注"):p.note()+s("   ·   Edit","   ·   编辑"),GREEN,MINT,
                ()->edit(s("Record notes","记录备注"),p.note(),value->{db.note(p.id(),value);draw(true);})),14);
        if(!p.state().equals("active"))block(button(s("Delete record","删除记录"),RED,WHITE,()->library.delete(Collections.singletonList(p))),10);
    }
    void showImage(Photo p,java.util.function.IntConsumer onHit) {
        if(layerRecord!=p.id()){layerRecord=p.id();layer=Profile.Pass.SPIKELETS;highlight=-1;}
        boolean profile=p.full() && p.done();
        Profile.Pass shown=profile?layer:Profile.Pass.SPIKELETS;
        int focus=highlight;
        if(profile && focus<0) {
            block(button(s("Layer   /   ","图层   /   ")+passName(shown)+"  ▾",GREEN,MINT,()->{
                Profile.Pass[] passes=Profile.Pass.values();
                String[] labels=new String[passes.length];
                for(int i=0;i<passes.length;i++)labels[i]=passName(passes[i]);
                new AlertDialog.Builder(this).setTitle(s("Inspect raw masks","查看原始掩膜")).setItems(labels,(d,i)->{
                    layer=passes[i];highlight=-1;draw(false);
                }).show();
            }),10);

            if(shown==Profile.Pass.TERMINAL || shown==Profile.Pass.HEADS)
                block(text(s("Exploratory layer. Excluded from spikelet statistics.","探索性图层，不纳入小穗统计。"),14,RED,true),8);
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
                        String category=objects.getJSONObject(i).optString("category",s("Mask","掩膜"));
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
                    String[] names={s("Mask","掩膜"),s("Boxes","边框"),s("Score","分数")};
                    for(int i=0;i<3;i++) {
                        int layer=i;
                        CheckBox check=new CheckBox(this);
                        if(layer==2 && data.heads.stream().noneMatch(head->head.score()!=null)) {
                            check.setEnabled(false);
                            check.setAlpha(0.5f);
                        }
                        boolean dense=onHit!=null && focus<0 && data.heads.size()>5 && !prefs.getBoolean("denseLabels",false);
                        if(dense && layer==2)overlay.score=false;
                        if(dense && layer==1)overlay.box=false;
                        check.setChecked(check.isEnabled() && (!dense || layer==0));
                        check.setText(names[i]);check.setMinHeight(dp(48));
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
                    extra.addView(text(data.heads.isEmpty()?s("No matches. Try a different model or target.","未检测到目标，请尝试其他模型或目标。"):overlay.onHit==null?s("Pinch to zoom. Drag to inspect details.","双指缩放，拖动查看细节。"):s("Tap a target for details. Pinch to zoom.","点击目标查看详情，双指缩放。"),14,GRAY,false));
                    if(!data.warnings.isEmpty())extra.addView(text(data.warnings,14,RED,false));
                });
            } catch(Exception e) { runOnUiThread(()->{
                if(pass==generation)extra.addView(text(s("Saved image or layer unavailable on this device.","无法读取已保存的图像或图层。"),14,RED,true));
            }); }
        });
    }
    void edit(String name,String value,java.util.function.Consumer<String> save) {
        EditText input=new EditText(this);
        input.setText(value);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(160)});
        input.setSingleLine();
        new AlertDialog.Builder(this).setTitle(name).setView(input).setNegativeButton(s("Cancel","取消"),null)
                .setPositiveButton(s("Save","保存"),(d,w)->save.accept(input.getText().toString().trim())).show();
    }
    void projects() {
        Map<Long,String> map=db.projects();
        List<Long> ids=new ArrayList<>(map.keySet());
        List<String> names=new ArrayList<>();
        for(String name:map.values())names.add(displayName(name));
        if(tab!=2)names.add(s("+ New project","＋ 新建项目"));
        new AlertDialog.Builder(this).setTitle(s("Projects","项目")).setItems(names.toArray(new String[0]),(d,i)->{
            if(i<ids.size())switchTo(ids.get(i));else newProject();
        }).show();
    }
    void newProject(){editProject(true);}
    void editProject(boolean add) {
        edit(add?s("New project","新建项目"):s("Rename project","重命名项目"),add?"":title(),v->{
            if(v.isEmpty() || db.projects().entrySet().stream().anyMatch(e->
                    (add || e.getKey()!=project) && displayName(e.getValue()).equalsIgnoreCase(v))){
                toast(s("Enter a unique project name.","请输入不重复的项目名称。"));return;
            }
            switchTo(db.project(add?0:project,v));
        });
    }
    void switchTo(long id) {
        review.clear();
        project=id;
        library.restore();
        prefs.edit().putLong("project",id).apply();
        limit=30;draw(false);
    }
    Parameters current(String id) {
        // Respect disabled legacy overrides until the user next saves Parameters.
        Parameters settings=prefs.getBoolean("pro."+id,true)
                ?Parameters.read(id,prefs.getString("params."+id,"{}")):Parameters.defaults(id);
        String target=prefs.getString("target","wheat head");
        if(target.codePointCount(0,target.length())>120 && !id.equals(Gateway.SAM))target="wheat head";
        return settings.target(target);
    }
    void choose(Photo repeat) {
        String[] names={s("SPROUT 2   /   Up to 31 instances","SPROUT 2   /   最多 31 个实例"),s("SAM 3.1   /   Scores and examples","SAM 3.1   /   分数和示例"),s("WeVisOne   /   Up to 100, no scores","WeVisOne   /   最多 100 个实例，无分数")};
        new AlertDialog.Builder(this).setTitle(repeat==null?s("Model for new photos","新照片使用的模型"):s("Reanalyze #","重新分析 #")+repeat.id())
            .setItems(names,(d,i)->{
                String id=Parameters.MODELS[i];
                if(repeat!=null)configure(id,repeat);
                else {
                    String target=prefs.getString("target","wheat head");
                    if(!id.equals(Gateway.SAM) && target.codePointCount(0,target.length())>120) {
                        toast(s("Choose a shorter target first. This model allows 120 characters.","请缩短目标描述。此模型最多支持 120 个字符。"));
                        return;
                    }
                    prefs.edit().putString("model",id).apply();
                    draw(true);
                }
            }).setNegativeButton(s("Cancel","取消"),null).show();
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
        Parameters initial=current(id);
        String target=repeat==null?current(id).prompt:repeat.options().prompt;
        if(target.isEmpty())target="wheat head";
        Parameters standard=Parameters.defaults(id).target(target.codePointCount(0,target.length())>120 && !sam?"wheat head":target);
        LinearLayout panel=column();
        pad(panel,22,10);
        panel.addView(text(repeat==null?s("Applies only to new photos.","仅应用于新照片。"):s("This creates a separate record. Your original result and capture settings stay unchanged.","将创建独立记录，保留原始结果和采集设置。"),14,GRAY,false));
        TextView defaults=text(s("Default   /   ","默认值   /   ")+standard.summary(),14,GREEN,true);
        pad(defaults,0,10);
        panel.addView(defaults);
        LinearLayout fields=column();
        panel.addView(fields);
        EditText prompt=field(fields,s("Target in English  ·  ","英文目标  ·  ")+(sam?200:120)+s(" characters"," 个字符"),standard.prompt,InputType.TYPE_CLASS_TEXT);
        EditText threshold=sam?field(fields,s("Confidence threshold  ·  0 to 1","置信度阈值  ·  0 到 1"),Double.toString(initial.threshold),
                InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL):null;
        Spinner sizes=new Spinner(this);
        if(sam) {
            gap(fields,10);
            fields.addView(text(s("Model input size (px)","模型输入尺寸（像素）"),14,INK,true));
            ArrayAdapter<Integer> adapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item);
            for(int size:Parameters.SIZES)adapter.add(size);
            sizes.setAdapter(adapter);
            sizes.setSelection(adapter.getPosition(initial.size));
            fields.addView(sizes,MATCH_PARENT,dp(48));
            fields.addView(text(repeat==null?s("To add example boxes or points, open a record and choose Run again.","如需添加示例框或点，请打开记录并选择重新分析。"):s("Use pixels in this ","请输入这张 ")+repeat.w()+" × "+repeat.h()+s(" image. Label 1 includes an example and 0 excludes it. Leave blank for text only."," 图像上的像素坐标。标签 1 表示包含，0 表示排除，留空则只用文本。"),14,GRAY,false));
        }
        EditText boxes=sam && repeat!=null?field(fields,s("Boxes  ·  [[x,y,width,height,label]]","边框  ·  [[x,y,宽,高,标签]]"),"",InputType.TYPE_CLASS_TEXT):null;
        EditText points=sam && repeat!=null?field(fields,s("Points  ·  [[x,y,label]]","点  ·  [[x,y,标签]]"),"",InputType.TYPE_CLASS_TEXT):null;
        EditText limit=wevis?field(fields,s("Maximum instances  ·  1 to 100","最多实例数  ·  1 到 100"),""+initial.limit,InputType.TYPE_CLASS_NUMBER):null;
        if(!sam)fields.addView(text(wevis?s("Higher limits can take longer. This model returns no scores.","上限越大耗时可能越长。此模型不返回分数。"):s("Use one target. SPROUT 2 returns up to 31 instances per photo.","请填写单个目标。SPROUT 2 每张照片最多返回 31 个实例。"),14,GRAY,false));
        TextView error=text("",14,RED,true);
        panel.addView(error);
        ScrollView wrap=new ScrollView(this);
        wrap.addView(panel);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(Parameters.title(id)).setView(wrap)
            .setNegativeButton(s("Cancel","取消"),null).setNeutralButton(s("Reset","重置"),null)
            .setPositiveButton(repeat==null?s("Save","保存"):s("Run","运行"),null).show();
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v->{
            prompt.setText(standard.prompt);
            if(sam) {String defaultThreshold=Double.toString(standard.threshold);threshold.setText(defaultThreshold);sizes.setSelection(Arrays.binarySearch(Parameters.SIZES,standard.size));}
            if(wevis){String defaultLimit=Integer.toString(standard.limit);limit.setText(defaultLimit);}
            if(boxes!=null) {boxes.setText("");points.setText("");}
            error.setText("");
        });
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            try {
                Parameters opt=new Parameters(id,prompt.getText().toString(),
                    sam?Double.parseDouble(threshold.getText().toString().replace(',','.')):0.31,
                    sam?(Integer)sizes.getSelectedItem():1008,wevis?Integer.parseInt(limit.getText().toString()):64,
                    boxes==null?"":Parameters.geometry(boxes.getText().toString(),true,repeat.w(),repeat.h()),
                    points==null?"":Parameters.geometry(points.getText().toString(),false,repeat.w(),repeat.h()));
                if(repeat==null) {
                    SharedPreferences.Editor edit=prefs.edit().remove("pro."+id);
                    edit.putString("params."+id,opt.json()).putString("target",opt.prompt);
                    edit.apply();
                    draw(true);
                } else {
                    rerun(repeat,opt);
                }
                dialog.dismiss();
            } catch(IllegalArgumentException ex) {
                error.setText(ex instanceof NumberFormatException?s("Enter a valid number.","请输入有效数字。"):ex.getMessage());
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
            } catch(Exception e) {runOnUiThread(()->toast(s("Could not copy the photo for analysis.","无法复制照片进行分析。")));}
        });
    }
    CheckBox preference(LinearLayout panel,String name,String key,boolean fallback) {
        CheckBox option=new CheckBox(this);
        option.setText(name);option.setTextColor(INK);option.setMinHeight(dp(48));
        option.setChecked(prefs.getBoolean(key,fallback));panel.addView(option);
        return option;
    }
    void settings() {
        LinearLayout panel=column();pad(panel,22,10);
        Switch auto=new Switch(this);
        auto.setText(s("Auto-upload","自动上传"));auto.setTextSize(17);auto.setTextColor(INK);
        auto.setTypeface(Typeface.DEFAULT_BOLD);auto.setMinHeight(dp(48));auto.setChecked(automatic());panel.addView(auto);
        TextView hint=text("",14,GRAY,false);panel.addView(hint);
        Runnable explain=()->hint.setText(auto.isChecked()?
            s("Upload queued and new photos from all projects when connected.","联网后自动上传所有项目的待处理记录和新照片。"):
            s("Keep photos on this phone. Use Queue to upload once. A request already in progress can finish.","照片保留在手机上，可在队列中单次上传。已发出的请求会继续完成。"));
        auto.setOnCheckedChangeListener((v,on)->explain.run());explain.run();
        gap(panel,12);
        panel.addView(text("Language  /  语言",14,GREEN,true));
        String[] codes={"en","zh","system"};
        Spinner languages=new Spinner(this);
        languages.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,
                new String[]{"English","简体中文",s("System default","跟随系统")}));
        languages.setSelection(Math.max(0,Arrays.asList(codes).indexOf(prefs.getString("language","en"))));
        panel.addView(languages,MATCH_PARENT,dp(48));
        panel.addView(text(s("Records and review","记录和结果查看"),14,GREEN,true));
        CheckBox oldest=preference(panel,s("Show oldest records first","按最早记录优先排序"),"oldest",false);
        CheckBox focus=preference(panel,s("Highlight masks in previews","在缩略图突出目标掩膜"),"focus",true);
        CheckBox dense=preference(panel,s("Show boxes and scores on dense images","密集图像也显示边框和分数"),"denseLabels",false);
        gap(panel,8);panel.addView(text(s("Uploads","上传"),14,GREEN,true));
        panel.addView(text(s("Team key  /  ","团队密钥  /  ")+(prefs.contains("secret")?s("Configured","已配置"):s("Not set","未设置")),14,INK,true));
        if(paused())panel.addView(text(s("Queue is paused. Resume it in Queue.","队列已暂停。请前往队列恢复。"),14,RED,false));
        EditText key=new EditText(this);
        key.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        key.setSingleLine();key.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        key.setHint(prefs.contains("secret")?s("Leave blank to keep current key","留空保留现有密钥"):s("Enter X-API-Key","输入 X-API-Key"));
        panel.addView(key);
        panel.addView(text(s("Android Keystore protects your key. Uploads go to api.global-wheat.com. Clearing the key stops future uploads.","密钥由 Android Keystore 保护。图片将上传至 api.global-wheat.com。清除密钥会停止后续上传。"),14,GRAY,false));
        if(tab==2)panel.addView(text(s("After enabling uploads or changing the key here, resume in Queue.","在此开启自动上传或更改密钥后，请前往队列恢复上传。"),14,GRAY,false));
        gap(panel,12);panel.addView(text("WheatField  1.6.0",14,GRAY,false));
        ScrollView wrap=new ScrollView(this);wrap.addView(panel);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(s("Settings","设置")).setView(wrap)
            .setNegativeButton(s("Cancel","取消"),null)
            .setNeutralButton(prefs.contains("secret")?s("Clear key","清除密钥"):null,(d,w)->{
                try { Vault.save(this,"");draw(true); }catch(Exception e){toast(s("Could not clear the key.","无法清除密钥。"));}
            }).setPositiveButton(s("Save","保存"),null).create();
        dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String value=key.getText().toString().trim();
            boolean changed=!value.isEmpty();
            try {
                if(changed) {
                    if(!value.matches("[!-~]+")) {key.setError(s("Enter only the key value.","请只输入密钥值。"));return;}
                    Vault.save(this,value);
                }
                boolean start=auto.isChecked() && (changed || !automatic());
                SharedPreferences.Editor edit=prefs.edit().putString("language",codes[languages.getSelectedItemPosition()])
                    .putBoolean("oldest",oldest.isChecked()).putBoolean("denseLabels",dense.isChecked())
                    .putBoolean("focus",focus.isChecked());
                edit.putBoolean("autoUpload",auto.isChecked());
                if(tab==2 && (changed || start))edit.putBoolean("paused",true);
                if(focus.isChecked()!=prefs.getBoolean("focus",true))review.focusMasks=focus.isChecked();
                edit.apply();language();dialog.dismiss();
                if(tab!=2 && start)Upload.schedule(this);
                if(start && paused())new AlertDialog.Builder(this)
                    .setTitle(s("Queue paused","队列已暂停"))
                    .setMessage(s("Open Queue to resume uploads across projects.","请前往队列恢复所有项目的上传。"))
                    .setNegativeButton(s("Later","稍后"),null)
                    .setPositiveButton(s("Open Queue","打开队列"),(d,w)->goQueue()).show();
                draw(true);
            }catch(Exception e){toast(s("Could not store the key securely.","无法安全保存密钥。"));}
        });
    }
    void launch(Intent intent,int code) {
        pendingProject=project;pendingSession=library.session;
        Parameters capture=prefs.getBoolean("full",false)?Parameters.profile():current(model());
        pendingModel=capture.model;
        pendingOptions=capture.json();
        try {startActivityForResult(intent,code);}
        catch(ActivityNotFoundException e) {toast(s("No app can perform this action.","没有应用可以执行此操作。"));}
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
        } catch(Exception e) { toast(s("Could not open the camera. Check available storage.","无法打开相机，请检查可用存储空间。")); }
    }
    void gallery() {
        launch(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("image/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true),PICK);
    }
    void export() {
        if(db.photos(project).isEmpty()) {toast(s("This project has no photos.","此项目没有照片。"));return;}
        launch(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("application/zip").putExtra(Intent.EXTRA_TITLE,"WheatField-"+project+"-"+System.currentTimeMillis()+".zip"),ZIP);
    }
    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        File capture=request==CAMERA && cameraPath!=null?new File(cameraPath):null;
        if(request==CAMERA)cameraPath=null;
        if(result!=RESULT_OK) { if(capture!=null)capture.delete();return; }
        long target=pendingProject,session=pendingSession;
        Parameters selected=Parameters.read(pendingModel,pendingOptions);
        if(request==ZIP && data!=null && data.getData()!=null) {
            Uri dest=data.getData();
            List<Photo> snapshot=db.photos(target);
            String name=db.projects().get(target);
            toast(s("Exporting ","正在导出 ")+snapshot.size()+s(" records"," 条记录"));
            io.execute(()->{
                try(OutputStream out=getContentResolver().openOutputStream(dest,"wt")) {
                    Export.write(out,name,snapshot);
                    runOnUiThread(()->toast(s("Project ZIP exported.","项目 ZIP 已导出。")));
                } catch(Exception e) { runOnUiThread(()->toast(s("Export failed. Check permissions and storage.","导出失败，请检查权限和存储空间。"))); }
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
        toast(s("Processing ","正在处理 ")+uris.size()+s(" photos"," 张照片"));
        io.execute(()->{
            int ok=0;
            for(Uri uri:uris) {
                try { db.add(target,session,uri,selected);ok++; }
                catch(Exception ignored) { /* Report the failed count after the batch. */ }
            }
            if(capture!=null)capture.delete();
            if(ok>0)Upload.schedule(this);
            String message=s("Saved ","已保存 ")+ok+s(" of "," / ")+uris.size()+(ok==uris.size()?"":s(". Check file formats and storage.","。请检查文件格式和存储空间。"));
            runOnUiThread(()->{if(!isDestroyed()){draw(false);toast(message);}});
        });
    }
}
