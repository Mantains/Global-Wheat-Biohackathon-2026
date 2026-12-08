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
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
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
    String cameraPath, pendingModel;
    int tab, limit=30, generation;
    List<Photo> photos=Collections.emptyList();
    String lastStatus="";
    final Runnable tick=new Runnable() {
        public void run() {
            List<Photo> current=db.photos(project);
            if(!current.equals(photos) || !lastStatus.equals(status())) draw(true);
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
            tab=state.getInt("tab");
            detail=state.getLong("detail");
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
        if(db.next()!=null) Upload.schedule(this);
    }
    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putString("camera",cameraPath);
        out.putLong("target",pendingProject);
        out.putString("model",pendingModel);
        out.putInt("tab",tab);
        out.putLong("detail",detail);
    }
    @Override protected void onResume() { super.onResume(); handler.post(tick); }
    @Override protected void onPause() { handler.removeCallbacks(tick); super.onPause(); }
    @Override public void onBackPressed() {
        if(detail!=0) { detail=0; draw(false); }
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
    String status() { return !prefs.contains("secret")?"未配置密钥":paused()?"队列已暂停":"联网自动上传"; }
    String title() { return db.projects().get(project); }
    void draw(boolean preserve) {
        int y=preserve && scroll!=null?scroll.getScrollY():0;
        generation++;
        photos=db.photos(project);
        lastStatus=status();
        root.removeAllViews();
        LinearLayout bar=row();
        pad(bar,16,6);
        if(detail!=0) {
            bar.addView(button("‹  返回",GREEN,MINT,()->{detail=0;draw(false);}));
            gap(bar,12);
            flex(bar,text("记录 #"+detail,19,INK,true));
        } else {
            ImageView logo=new ImageView(this);
            logo.setImageResource(R.drawable.wheat);
            bar.addView(logo,dp(34),dp(34));
            gap(bar,10);
            flex(bar,text("穗田  WheatField",19,INK,true));
        }
        bar.addView(button("设置",GREEN,WHITE,this::settings));
        root.addView(bar);
        scroll=new ScrollView(this);
        body=column();
        body.setPadding(dp(18),0,dp(18),dp(28));
        scroll.addView(body);
        root.addView(scroll,new LinearLayout.LayoutParams(MATCH_PARENT,0,1));
        if(detail!=0) {
            Photo p=db.find(detail);
            if(p==null) { detail=0;draw(false);return; }
            showPhoto(p);
        } else {
            LinearLayout projectBar=row();
            TextView select=text(title()+"  ▾",25,INK,true);
            select.setMaxLines(2);
            select.setEllipsize(TextUtils.TruncateAt.END);
            select.setMinHeight(dp(52));
            select.setOnClickListener(v->projects());
            flex(projectBar,select);
            projectBar.addView(button("导出 ZIP",GREEN,MINT,this::export));
            block(projectBar,6);
            if(tab==0) home();
            if(tab==1) queue();
            if(tab==2) stats();
            LinearLayout nav=row();
            nav.setBackgroundColor(WHITE);
            pad(nav,12,8);
            String[] tabs={"采集记录","上传队列","项目统计"};
            for(int i=0;i<tabs.length;i++) {
                int index=i;
                flex(nav,button(tabs[i],tab==i?GREEN:GRAY,tab==i?MINT:WHITE,()->{
                    tab=index;limit=30;draw(false);
                }));
            }
            root.addView(nav);
        }
        ScrollView target=scroll;
        if(y>0)target.post(()->target.scrollTo(0,y));
    }
    void home() {
        LinearLayout hero=column();
        round(hero,DEEP,22);
        pad(hero,20,20);
        hero.addView(text("田 间 采 集    /    "+new SimpleDateFormat("yyyy.MM.dd",Locale.US).format(new Date()),12,GOLD,true));
        gap(hero,12);
        hero.addView(text(photos.size()+" 张照片",30,WHITE,true));
        long done=photos.stream().filter(Photo::done).count();
        hero.addView(text(done+" 张已分析   ·   "+status(),14,0xffcde6d7,false));
        gap(hero,20);
        LinearLayout buttons=row();
        flex(buttons,button("拍照采集",INK,GOLD,this::camera));
        gap(buttons,10);
        flex(buttons,button("从相册选择",WHITE,0xff31715e,this::gallery));
        hero.addView(buttons);
        block(hero,12);
        block(text(model().equals(Gateway.SPROUT)?"SPROUT 2 实例分割  ·  每张最多 31 个实例":"SAM 3.1  ·  麦穗检测阈值 0.31",13,GRAY,false),12);
        if(!prefs.contains("secret")) block(button("设置团队密钥，上传已采集照片  ›",GREEN,MINT,this::settings),12);
        block(text("最近记录",18,INK,true),22);
        records(false);
    }
    void queue() {
        block(text(status()+"  ·  当前项目",17,INK,true),16);
        block(text("所有项目按采集顺序上传。暂停后，正在处理的照片会继续完成。",14,GRAY,false),8);
        LinearLayout actions=row();
        flex(actions,button(paused()?"继续全部":"暂停全部",WHITE,GREEN,()->{
            if(!prefs.contains("secret")) { settings();return; }
            prefs.edit().putBoolean("paused",!paused()).apply();
            Upload.schedule(this);
            draw(false);
        }));
        gap(actions,8);
        flex(actions,button("重试本项目",GREEN,MINT,()->{
            for(Photo p:photos)if(p.state().equals("failed")) db.state(p.id(),"waiting","",0);
            Upload.schedule(this);
            draw(false);
        }));
        block(actions,16);
        records(true);
    }
    String label(Photo p) {
        if(p.done())return p.heads()+" 穗";
        if(p.state().equals("active"))return "分析中";
        if(p.state().equals("failed"))return "失败";
        return "待上传";
    }
    String date(Photo p) { return new SimpleDateFormat("MM/dd  HH:mm",Locale.US).format(new Date(p.stamp())); }
    void records(boolean queue) {
        int shown=0;
        for(Photo p:photos) {
            if(queue && p.done())continue;
            if(++shown>limit) {
                block(button("加载更多",GREEN,MINT,()->{limit+=30;draw(true);}),12);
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
                opts.inSampleSize=4;
                Bitmap bmp=BitmapFactory.decodeFile(p.file().getPath(),opts);
                if(bmp!=null) {
                    cache.put(p.id(),bmp);
                    runOnUiThread(()->thumb.setImageBitmap(bmp));
                }
            });
            gap(card,12);
            LinearLayout info=column();
            TextView name=text(p.note().isEmpty()?"样本 #"+p.id():p.note(),16,INK,true);
            name.setMaxLines(1);
            name.setEllipsize(TextUtils.TruncateAt.END);
            info.addView(name);
            gap(info,4);
            info.addView(text(date(p),13,GRAY,false));
            if(!p.error().isEmpty())info.addView(text(p.error(),12,RED,false));
            flex(card,info);
            TextView badge=text(label(p),13,p.state().equals("failed")?RED:GREEN,true);
            round(badge,p.done()?MINT:PAPER,10);
            pad(badge,9,6);
            card.addView(badge);
            card.setOnClickListener(v->{ detail=p.id();draw(false); });
            block(card,10);
        }
        if(shown==0) {
            TextView empty=text(queue?"本项目没有待处理的照片":"拍摄第一张麦穗照片，或从相册批量导入。\n点击记录可填写地块、品种等备注。",15,GRAY,false);
            pad(empty,18,26);
            round(empty,WHITE,16);
            block(empty,12);
        }
    }
    void stats() {
        int n=0,total=0,max=0;
        for(Photo p:photos)if(p.done()) {n++;total+=p.heads();max=Math.max(max,p.heads());}
        LinearLayout summary=column();
        round(summary,DEEP,20);
        pad(summary,20,20);
        summary.addView(text("累计检出  /  已完成 "+n+" 张",14,GOLD,true));
        summary.addView(text(total+" 穗",34,WHITE,true));
        summary.addView(text(n==0?"等待分析完成":String.format(Locale.CHINA,"平均 %.1f 穗 / 张     单张最高 %d 穗",total/(double)n,max),15,WHITE,false));
        block(summary,12);
        block(text("每张照片的麦穗数",18,INK,true),20);
        block(text("最近 30 张已完成照片，含零检出。总数按照片累加，重叠区域可能重复计数。",13,GRAY,false),8);
        int count=0;
        for(Photo p:photos)if(p.done() && count++<30) {
            LinearLayout r=row();
            TextView label=text("#"+p.id(),14,INK,true);
            r.addView(label,dp(72),dp(40));
            ProgressBar b=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
            b.setMax(Math.max(1,max));
            b.setProgress(p.heads());
            flex(r,b);
            gap(r,12);
            r.addView(text(""+p.heads(),15,GREEN,true));
            r.setOnClickListener(v->{detail=p.id();draw(false);});
            block(r,3);
        }
    }
    void showPhoto(Photo p) {
        block(text(title()+"  /  "+date(p)+"  ·  "+p.w()+" × "+p.h(),14,GRAY,false),10);
        block(text(label(p)+"    "+p.model(),20,INK,true),8);
        FrameLayout frame=new FrameLayout(this);
        frame.setBackgroundColor(DEEP);
        block(frame,12);
        frame.getLayoutParams().height=dp(330);
        LinearLayout layers=row();
        block(layers,8);
        LinearLayout extra=column();
        block(extra,4);
        int pass=generation;
        io.execute(()->{
            try {
                Bitmap bmp=BitmapFactory.decodeFile(p.file().getPath());
                if(bmp==null) throw new IOException();
                Prediction data=p.done()?new Prediction(new String(Files.readAllBytes(p.result().toPath()),
                        StandardCharsets.UTF_8),p.w(),p.h()):null;
                Bitmap masks=data==null?null:Overlay.renderMasks(p.w(),p.h(),data);
                runOnUiThread(()->{
                    if(pass!=generation || isDestroyed())return;
                    Overlay overlay=new Overlay(this,bmp,masks,data);
                    frame.addView(overlay,MATCH_PARENT,MATCH_PARENT);
                    if(data==null)return;
                    String[] names={"掩膜","边框","分数"};
                    for(int i=0;i<3;i++) {
                        int layer=i;
                        CheckBox check=new CheckBox(this);
                        check.setChecked(true);
                        check.setText(names[i]);
                        check.setOnCheckedChangeListener((v,on)->{
                            if(layer==0)overlay.mask=on;
                            if(layer==1)overlay.box=on;
                            if(layer==2)overlay.score=on;
                            overlay.invalidate();
                        });
                        flex(layers,check);
                    }
                    extra.addView(text(p.heads()==0?"未检测到麦穗，可调整拍摄距离或切换模型后重新采集。":"双指缩放，放大后拖动查看细节。",13,GRAY,false));
                    if(!data.warnings.isEmpty())extra.addView(text(data.warnings,13,RED,false));
                });
            } catch(Exception e) { runOnUiThread(()->toast("无法显示本地照片或结果")); }
        });
        if(!p.error().isEmpty())block(text(p.error(),14,RED,false),8);
        if(p.state().equals("failed"))block(button("重新加入队列",WHITE,GREEN,()->{
            db.state(p.id(),"waiting","",0); Upload.schedule(this);draw(false);
        }),10);
        block(button(p.note().isEmpty()?"＋  添加地块、品种或样本备注":p.note()+"   ·   编辑",GREEN,MINT,
                ()->edit("记录备注",p.note(),value->{db.note(p.id(),value);draw(true);})),14);
        if(!p.state().equals("active"))block(button("删除此记录",RED,WHITE,()->
            new AlertDialog.Builder(this).setTitle("删除照片和分析结果？").setMessage("删除后无法恢复。")
                .setNegativeButton("取消",null).setPositiveButton("删除",(d,w)->{
                    if(db.delete(p)) {cache.remove(p.id());detail=0;draw(false);}
                    else toast("正在上传，请稍后再试");
                }).show()),10);
    }
    void edit(String name,String value,java.util.function.Consumer<String> save) {
        EditText input=new EditText(this);
        input.setText(value);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(160)});
        input.setSingleLine();
        new AlertDialog.Builder(this).setTitle(name).setView(input).setNegativeButton("取消",null)
                .setPositiveButton("保存",(d,w)->save.accept(input.getText().toString().trim())).show();
    }
    void projects() {
        Map<Long,String> map=db.projects();
        List<Long> ids=new ArrayList<>(map.keySet());
        List<String> names=new ArrayList<>(map.values());
        names.add("＋ 新建项目");
        names.add("重命名当前项目");
        new AlertDialog.Builder(this).setTitle("采集项目").setItems(names.toArray(new String[0]),(d,i)->{
            if(i<ids.size()) switchTo(ids.get(i));
            else {
                boolean add=i==ids.size();
                edit(add?"新建项目":"重命名项目",add?"":title(),v->{
                    if(v.isEmpty()) {toast("项目名不能为空");return;}
                    switchTo(db.project(add?0:project,v));
                });
            }
        }).show();
    }
    void switchTo(long id) {
        project=id;
        prefs.edit().putLong("project",id).apply();
        limit=30;tab=0;draw(false);
    }
    void settings() {
        LinearLayout panel=column();
        pad(panel,22,10);
        panel.addView(text("模型仅用于新采集的照片",14,GRAY,false));
        RadioGroup choices=new RadioGroup(this);
        for(String name:new String[]{Gateway.SPROUT,Gateway.SAM}) {
            RadioButton radio=new RadioButton(this);
            radio.setId(View.generateViewId());
            radio.setText(name.equals(Gateway.SPROUT)?"SPROUT 2  ·  最多 31 穗":"SAM 3.1  ·  阈值 0.31");
            radio.setTag(name);
            choices.addView(radio);
            if(name.equals(model()))choices.check(radio.getId());
        }
        panel.addView(choices);
        gap(panel,10);
        panel.addView(text("团队密钥  /  "+status(),14,INK,true));
        EditText key=new EditText(this);
        key.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        key.setSingleLine();
        key.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        key.setHint(prefs.contains("secret")?"留空保留现有密钥":"输入 X-API-Key");
        panel.addView(key);
        panel.addView(text("密钥经 Android Keystore 加密。填写后，所有项目的待处理照片将自动上传至 api.global-wheat.com。",13,GRAY,false));
        ScrollView wrap=new ScrollView(this);
        wrap.addView(panel);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("分析设置").setView(wrap)
            .setNegativeButton("取消",null).setNeutralButton("清除密钥",(d,w)->{
                try { Vault.save(this,"");draw(true); }catch(Exception e){toast("清除失败");}
            }).setPositiveButton("保存",(d,w)->{
                String value=key.getText().toString().trim();
                try {
                    if(!value.isEmpty()) {
                        if(!value.matches("[!-~]+")) { toast("请仅填写密钥值");return; }
                        Vault.save(this,value);
                        prefs.edit().putBoolean("paused",false).apply();
                    }
                    prefs.edit().putString("model",(String)choices.findViewById(choices.getCheckedRadioButtonId()).getTag()).apply();
                    Upload.schedule(this);
                    draw(true);
                }catch(Exception e){toast("无法安全保存密钥");}
            }).create();
        dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        dialog.show();
    }
    void launch(Intent intent,int code) {
        pendingProject=project;
        pendingModel=model();
        try {startActivityForResult(intent,code);}
        catch(ActivityNotFoundException e) {toast("设备没有可处理此操作的应用");}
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
        } catch(Exception e) { toast("相机启动失败，请检查存储空间"); }
    }
    void gallery() {
        launch(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("image/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true),PICK);
    }
    void export() {
        if(photos.isEmpty()) {toast("项目中还没有照片");return;}
        launch(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("application/zip").putExtra(Intent.EXTRA_TITLE,"WheatField-"+project+"-"+System.currentTimeMillis()+".zip"),ZIP);
    }
    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        File capture=request==CAMERA && cameraPath!=null?new File(cameraPath):null;
        if(request==CAMERA)cameraPath=null;
        if(result!=RESULT_OK) { if(capture!=null)capture.delete();return; }
        long target=pendingProject;
        String selected=pendingModel;
        if(request==ZIP && data!=null && data.getData()!=null) {
            Uri dest=data.getData();
            List<Photo> snapshot=db.photos(target);
            String name=db.projects().get(target);
            toast("正在打包 "+snapshot.size()+" 条记录");
            io.execute(()->{
                try(OutputStream out=getContentResolver().openOutputStream(dest,"wt")) {
                    Export.write(out,name,snapshot);
                    runOnUiThread(()->toast("已导出项目 ZIP"));
                } catch(Exception e) { runOnUiThread(()->toast("导出失败，请检查文件权限和剩余空间")); }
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
        toast("正在处理 "+uris.size()+" 张照片");
        io.execute(()->{
            int ok=0;
            for(Uri uri:uris) {
                try { db.add(target,uri,selected);ok++; }
                catch(Exception ignored) { /* Report the failed count after the batch. */ }
            }
            if(capture!=null)capture.delete();
            if(ok>0)Upload.schedule(this);
            String message="已保存 "+ok+" 张"+(ok==uris.size()?"":"，失败 "+(uris.size()-ok)+" 张，请检查格式与存储空间");
            runOnUiThread(()->{if(!isDestroyed()){draw(false);toast(message);}});
        });
    }
}
