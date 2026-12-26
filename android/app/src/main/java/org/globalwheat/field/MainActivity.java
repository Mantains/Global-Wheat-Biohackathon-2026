package org.globalwheat.field;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.os.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import androidx.core.view.*;
import java.io.*;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.*;
import static android.view.ViewGroup.LayoutParams.*;
import static org.globalwheat.field.Store.Photo;

public class MainActivity extends FieldActivity {
    LinearLayout nav,footer;
    final Map<Long,CheckBox> recordChecks=new LinkedHashMap<>();
    final List<View> recordEdits=new ArrayList<>();
    static final ExecutorService io=Executors.newSingleThreadExecutor();
    static final ExecutorService thumbs=Executors.newFixedThreadPool(2);
    static final android.util.LruCache<File,Bitmap> cache=new android.util.LruCache<>(48);
    final Handler handler=new Handler(Looper.getMainLooper());
    Store db;
    SharedPreferences prefs;
    LinearLayout root, body;
    ScrollView scroll;
    long project, detail, exportProject;
    final Library library=new Library(this);
    final ModelPicker modelPicker = new ModelPicker(this);
    final ProcessingDialog processing = new ProcessingDialog(this);
    final CaptureScreen capture=new CaptureScreen(this);
    final FieldCapture field = new FieldCapture(this);
    final PhotoIntake intake=new PhotoIntake(this);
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
        String gwhs=GwhsTraits.label(raw,chinese);
        if(!Objects.equals(gwhs,raw))return gwhs;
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
    private static final int REQUEST_CAMERA_LOCATION = 49;
    private FieldLocation fieldLocation;

    @Override protected void onStart() {
        super.onStart();
        if (prefs.getBoolean(FieldLocation.ENABLED,false)) {
            if(fieldLocation==null) fieldLocation=new FieldLocation(this);
            fieldLocation.start();
        }
    }

    @Override protected void onStop() {
        if(fieldLocation!=null) fieldLocation.stop();
        super.onStop();
    }

    android.location.Location captureFix(long time) {
        return fieldLocation!=null && prefs.getBoolean(FieldLocation.ENABLED,false) ? fieldLocation.latest(time) : null;
    }

    boolean hasLocationPermission() {
        return checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION)==android.content.pm.PackageManager.PERMISSION_GRANTED
                || checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION)==android.content.pm.PackageManager.PERMISSION_GRANTED;
    }

    private void configureLocation(boolean enabled) {
        if(!enabled) { if(fieldLocation!=null) fieldLocation.stop(); return; }
        if(!hasLocationPermission()) {
            requestPermissions(new String[]{android.Manifest.permission.ACCESS_COARSE_LOCATION,
                    android.Manifest.permission.ACCESS_FINE_LOCATION},REQUEST_CAMERA_LOCATION);
        } else {
            if(fieldLocation==null) fieldLocation=new FieldLocation(this);
            fieldLocation.start();
        }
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
            exportProject=state.getLong("exportProject");
            field.restore(state);intake.restore(state);
            library.all=state.getBoolean("allSessions");
            library.kind=state.getString("kind");
            limit=state.getInt("limit",30);
            long[] checked=state.getLongArray("checkedRecords");
            if(checked!=null)for(long id:checked)library.selected.add(id);
            tab=state.getInt("tab");
            detail=state.getLong("detail");
            review.restore(state);
        }
        root=column();
        root.setBackgroundColor(PAPER);
        fitSystemBars(root);
        setContentView(root);
        draw(false);
        intake.checkOriginals();intake.resumeCommit();

    }
    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putLong("exportProject",exportProject);
        field.save(out);intake.save(out);
        out.putBoolean("allSessions",library.all);
        out.putString("kind",library.kind);
        out.putInt("limit",limit);
        out.putLongArray("checkedRecords",library.selected.stream().mapToLong(Long::longValue).toArray());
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
    void divider(int top) {
        View line=new View(this);line.setBackgroundColor(LINE);
        block(line,top);line.getLayoutParams().height=dp(1);
    }
    void block(View v,int top) {
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(MATCH_PARENT,WRAP_CONTENT);
        lp.topMargin=dp(top);
        body.addView(v,lp);
    }
    void toast(String msg) { Toast.makeText(this,msg,Toast.LENGTH_LONG).show(); }
    String model() { return ModelPicker.selected(prefs, ModelPicker.visible(prefs)); }
    boolean paused() { return prefs.getBoolean("paused",false); }
    boolean captureOnly() { return Upload.captureOnly(prefs); }
    boolean automatic(){return Upload.automatic(prefs);}
    String autoLabel(){return automatic()?s("Auto-upload on","自动上传已开启"):s("Auto-upload off","自动上传已关闭");}
    String status() {
        return autoLabel()+" / "+queueState();
    }
    String queueState() {
        if(captureOnly())return s("Uploads off · Capture only","仅采集 · 已停止上传");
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
        for(View edit:recordEdits)edit.setVisibility(library.selected.isEmpty()?View.VISIBLE:View.GONE);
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
        recordChecks.clear();recordEdits.clear();review.detach();footer=null;nav=null;
        LinearLayout bar=row();
        pad(bar,16,4);bar.setBackgroundColor(WHITE);
        Photo currentPhoto=detail==0 ? null : db.find(detail);
        if(detail!=0 && currentPhoto==null) { detail=0;draw(false);return; }
        if(tab==2) {
            review.header(bar,currentPhoto);
        } else if(detail!=0) {
            bar.addView(button(s("‹  Back","‹  返回"),GREEN,MINT,()->{detail=0;draw(false);}));
            gap(bar,12);
            flex(bar,captureHeading(currentPhoto,true));
        } else {
            View accent=new View(this);round(accent,BRAND,2);bar.addView(accent,dp(5),dp(26));gap(bar,9);
            flex(bar,text(tab==3?s("Library","资料库"):tab==1?s("Queue","队列"):getString(R.string.app_name),21,INK,true));
        }
        bar.addView(button(s("Settings","设置"),GREEN,WHITE,this::settings));
        root.addView(bar);
        scroll=new ScrollView(this);
        body=column();body.setBackgroundColor(tab==0?WHITE:PAPER);
        body.setPadding(dp(16),0,dp(16),dp(24));
        scroll.addView(body);
        root.addView(scroll,new LinearLayout.LayoutParams(MATCH_PARENT,0,1));
        if(detail!=0) {
            if(tab==2)review.photo(currentPhoto);else showPhoto(currentPhoto);
        } else {
            library.bar();
            if(tab==0) capture.render();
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
    void queue() {
        if (captureOnly()) {
            block(text(queueState(),18,INK,true),14);
            block(text(s("New photos are saved in Library. Uploads across all projects are on hold. A request already sent can finish.",
                    "新照片保存在资料库中。所有项目已停止上传，已发出的请求可能继续完成。"),15,GRAY,false),8);
            records(true);
            return;
        }
        LinearLayout summary=column();round(summary,WHITE,12);pad(summary,16,14);
        summary.addView(text(autoLabel(),16,INK,true));
        gap(summary,6);
        long waiting=photos.stream().filter(p->p.state().equals("waiting")).count();
        long failures=photos.stream().filter(p->p.state().equals("failed")).count();
        long incomplete=photos.stream().filter(p->p.state().equals("input")).count();
        long active=photos.stream().filter(p->p.state().equals("active")).count();
        String state=paused() || !prefs.contains("secret")?queueState():active>0?s("Analyzing","分析中"):
                waiting+incomplete+failures==0?s("Queue empty","队列为空"):automatic()?s("Automatic queue","自动队列"):s("Manual upload","手动上传");
        summary.addView(text(state,14,GRAY,false));
        summary.addView(text(waiting+s(" waiting"," 等待中")+"  ·  "+active+s(" in progress"," 处理中")
                +"  ·  "+failures+s(" failed"," 失败"),14,failures>0?RED:GRAY,false));
        if (incomplete > 0) summary.addView(text(incomplete + s(" need input · Edit parameters before upload",
                " 条需要补充输入，请先编辑参数"),14,RED,true));
        block(summary,12);
        if(automatic())block(text(s("Uploads run in capture order across projects. Pausing lets the current request finish.","所有项目按采集顺序上传。暂停后，当前请求会继续完成。"),14,GRAY,false),8);
        else block(text(s("New photos stay on this phone. Upload waiting records in this project once, or enable Auto-upload in Settings.","新照片只保存在手机上。可单次上传此项目待处理的记录，或在设置中开启自动上传。"),14,GRAY,false),8);
        // Include interrupted active records in the authorized batch so WorkManager can resume them.
        long[] uploadIds=photos.stream().filter(p->p.state().equals("waiting") || p.state().equals("active")).mapToLong(Photo::id).sorted().toArray();
        if((!automatic() || active==0) && uploadIds.length>0) {
            String upload=waiting>0 ? s("Upload once","单次上传")+" · "+waiting+s(" waiting"," 等待中")
                    : s("Resume unfinished upload","继续未完成的上传");
            if(!prefs.contains("secret"))upload=s("Add team key","添加团队密钥");
            TextView once=button(upload,INK,BRAND,()->{
                if(!prefs.contains("secret")){settings();return;}
                Upload.once(this,project,uploadIds);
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
        if (p.local()) return s("Saved on device","已保存到本机");
        if (p.state().equals("input")) return s("Needs input", "待补充输入");
        if (p.done() && !p.options().spec().instances()) {
            return switch (p.options().spec().output()) {
                case CLASSES -> p.heads() + s(" class masks", " 个类别掩膜");
                case FEATURES -> s("Features saved", "已保存特征");
                case COUNT -> s("Count estimate", "估计数量");
                default -> s("Output saved", "已保存结果");
            };
        }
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
    TextView captureHeading(Photo p,boolean compact) {
        TextView heading=text(p.trace().displayLabel(),compact?17:19,INK,true);
        if(compact) {
            heading.setSingleLine();
            heading.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        }
        return heading;
    }

    void recordIdentity(LinearLayout info, Photo p) {
        info.addView(captureHeading(p,false));
        String position=FieldPlan.position(p.plot(),p.plotMetadata(),chinese);
        if(!position.isEmpty()) info.addView(text(position,14,GREEN,true));
        if(!p.note().isEmpty()) {
            TextView note=text(p.note(),14,INK,false);
            note.setMaxLines(2);
            note.setEllipsize(TextUtils.TruncateAt.END);
            info.addView(note);
        }
    }

    String analysisMethod(Photo p) {
        if(p.local())return s("Capture only","仅采集");
        String method=p.options().perSpike?s("Spikelets per spike","逐穗小穗计数"):
                p.full()?ProfileSettings.label(this,p.options()):Parameters.title(p.model());
        return p.captureId()==p.id()?method:s("Repeat analysis · ","重复分析 · ")+method;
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
            if(queue && (p.done() || p.local()))continue;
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
            Bitmap cached=cache.get(p.file());
            if(cached!=null)thumb.setImageBitmap(cached);
            else thumbs.execute(()->{
                BitmapFactory.Options opts=new BitmapFactory.Options();
                opts.inSampleSize=Math.max(2,Integer.highestOneBit(Math.max(p.w(),p.h())/120));
                Bitmap bmp=BitmapFactory.decodeFile(p.file().getPath(),opts);
                if(bmp!=null) {
                    cache.put(p.file(),bmp);
                    runOnUiThread(()->thumb.setImageBitmap(bmp));
                }
            });
            gap(card,12);
            LinearLayout info=column();
            recordIdentity(info,p);
            gap(info,4);
            if(queue)info.addView(text(p.sessionName()+"  ·  "+date(p),14,GRAY,false));
            if(p.local()) {
                info.addView(text(label(p)+"  ·  "+date(p),14,GREEN,true));
            }else if(p.done()) {
                info.addView(text(analysisMethod(p)+"  ·  "+label(p),14,GRAY,false));
                info.addView(text(compactTime(p),14,GREEN,false));
            }else{
                info.addView(text(analysisMethod(p)+(queue?"":"  ·  "+date(p)),14,GRAY,false));
                info.addView(text(label(p),14,p.state().equals("failed")?RED:GREEN,true));
            }
            if(!p.error().isEmpty())info.addView(text(p.error(),14,p.state().equals("active")?GREEN:RED,false));
            if(!captureOnly() && p.editable()) {
                gap(info,4);
                TextView edit=button(s("Edit parameters","编辑参数"),GREEN,MINT,
                        ()->editParameters(Collections.singletonList(p),0));
                edit.setContentDescription(s("Edit parameters for ","编辑参数 ")+p.trace().displayLabel());
                recordEdits.add(edit);
                info.addView(edit);
            }
            flex(card,info);
            if(!queue) {
                CheckBox check=new CheckBox(this);
                check.setChecked(library.selected.contains(p.id()));
                check.setEnabled(!p.state().equals("active"));
                check.setContentDescription(s("Select record ","选择记录 ")+p.trace().displayLabel());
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
        Parameters recipe=ProfileSettings.preferred(prefs);
        processing.profile(batch, recipe, settings -> {
            library.clearSelection();
            toast(s("Preparing ","正在准备 ")+batch.size()+s(" profiles"," 份综合分析"));
            io.execute(()->{
                int added=0;
                for(Photo p:batch)try {db.rerun(p,recipe,settings);added++;}catch(Exception ignored){}
                if(added>0)Upload.schedule(this);
                String message=s("Queued ","已加入队列 ")+added+s(" of "," / ")+batch.size()+s(" profiles"," 份综合分析");
                runOnUiThread(()->{
                    if(!isDestroyed()){toast(message);if((tab==0 || tab==3) && detail==0 && library.selected.isEmpty()){tab=1;draw(false);}}
                });
            });
        });
    }
    void captureDetailsButton(Photo p) {
        block(button(s("Capture details","采集详情"),GREEN,MINT,()->showCaptureDetails(p)),4);
    }

    private void showCaptureDetails(Photo p) {
        CaptureTrace trace=p.trace();
        CaptureMetadata meta=trace.metadata();
        String missing=s("Not recorded","未记录");
        StringBuilder details=new StringBuilder(trace.displayLabel()).append("\n").append(s("Experiment ID · ","试验 ID · ")).append(trace.projectId())
                .append("\n").append(s("Session ID · ","批次 ID · ")).append(trace.sessionId())
                .append("\n").append(s("Plot · ","小区 · ")).append(trace.plotId().isEmpty()?missing:trace.plotId());
        FieldSite site=trace.site();
        details.append("\n\n").append(s("Assigned field location · ","关联地块位置 · "))
                .append(site==null?missing:site.latitude()+", "+site.longitude()+" ("+trace.siteLevel()+")");
        details.append("\n").append(s("Camera location · ","拍摄位置 · ")).append(meta.latitude()==null?missing:
                meta.latitude()+", "+meta.longitude()+" ("+meta.locationSource()+")");
        if(meta.accuracyMeters()!=null) details.append(" ± ").append(meta.accuracyMeters()).append(" m");
        details.append("\n").append(s("Captured · ","拍摄时间 · ")).append(meta.capturedAt()>0
                ? java.time.Instant.ofEpochMilli(meta.capturedAt())+" ("+meta.timeSource()+")" : missing);
        if(!meta.sourceLocalTime().isEmpty()) details.append("\n").append(s("Original local time · ","原始本地时间 · ")).append(meta.sourceLocalTime());
        details.append("\n").append(s("Added · ","添加时间 · ")).append(java.time.Instant.ofEpochMilli(p.stamp()));
        if(!trace.note().isEmpty()) details.append("\n\n").append(s("Capture note · ","采集时备注 · ")).append(trace.note());
        if(!p.note().equals(trace.note()) && !p.note().isEmpty())
            details.append("\n").append(s("Record note · ","记录备注 · ")).append(p.note());
        new AlertDialog.Builder(this).setTitle(s("Capture details","采集详情")).setMessage(details)
                .setPositiveButton(android.R.string.ok,null).show();
    }

    void showPhoto(Photo p) {
        String position=FieldPlan.position(p.plot(),p.plotMetadata(),chinese);
        if(!position.isEmpty())block(text(position,17,INK,true),6);
        if (p.captureId() != p.id()) block(text(s("Repeat analysis of ", "重复分析自 ") + p.trace().displayLabel(),
                14, GRAY, false), 6);
        block(text(title()+"  /  "+p.sessionName()+"  /  "+date(p)+"  ·  "+p.w()+" × "+p.h(),14,GRAY,false),10);
        captureDetailsButton(p);
        block(text(p.local()?label(p):label(p)+"    "+p.model(),20,INK,true),8);
        block(text(processing.label(p.processing()),14,GRAY,false),4);
        if (!p.original().available()) {
            block(text(s("No original linked. Import the original again to change resolution.",
                    "未关联原图。如需更改分辨率，请重新导入原图。"),14,GRAY,false),4);
        } else if (p.editable()) {
            block(button(s("Image processing","图像处理"),GREEN,MINT,
                    () -> processing.edit(Collections.singletonList(p))),8);
        }
        if(p.done())block(text(analysisTime(p),13,GREEN,false),5);
        block(button(s("Manage record","管理记录"),GREEN,MINT,()->library.actions(p)),8);
        if (p.local()) {
            block(text(s("Capture only · This photo stays out of the upload queue.",
                    "仅采集 · 这张照片不会进入上传队列。"),14,GRAY,false),4);
            showImage(p,null);
            recordActions(p);
            return;
        }
        block(text(p.options().summary(),14,GRAY,false),4);
        if(!captureOnly() && p.editable())block(button(s("Edit parameters","编辑参数"),INK,BRAND,
                ()->editParameters(Collections.singletonList(p),0)),8);
        else if(!p.editable() && !p.done() && !p.state().equals("active"))
            block(text(s("Partial results saved. Resume with the original settings.","已保存部分结果，继续分析将沿用原参数。"),14,GRAY,false),6);
        if(p.done())block(button(s("Open in Review  ›","查看结果  ›"),WHITE,GREEN,()->{
            library.session=p.session();library.all=false;library.kind=null;
            prefs.edit().putLong("session."+project,p.session()).apply();tab=2;review.open(p,Review.IMAGE);
        }),10);
        if (p.options().gwhs() && !p.done() && p.result().isFile()) {
            String progress=GwhsProfile.symptomFile(p.result()).isFile()
                    ?s("Both model results saved · local matching pending","两份模型结果已保存 · 等待本地匹配")
                    :s("Structure saved · Symptom pending","结构结果已保存 · 等待症状结果");
            block(text(progress,14,GREEN,true),8);
        }
        showImage(p,null);
        if(!captureOnly() && !p.state().equals("active")) {
            Parameters recipe=ProfileSettings.preferred(prefs);
            block(button(s("Run full profile · ","综合分析 · ")+ProfileSettings.label(this,recipe),WHITE,GREEN,
                    ()->processing.profile(Collections.singletonList(p),recipe,value->rerun(p,recipe,value))),12);
        }
        if(p.done() && p.heads()>=(p.model().equals(Gateway.SPROUT)?31:p.model().equals(Gateway.WEVIS)?p.options().limit:Integer.MAX_VALUE))
            block(text(s("Instance limit reached. Some targets may be missing.","已达到实例数量上限，部分目标可能遗漏。"),14,RED,true),8);
        if(!captureOnly() && p.done()) {
            block(button(s("Count spikelets per spike","逐穗小穗计数"),INK,BRAND,
                    ()->rerun(p,Parameters.spikeWorkflow())),12);
            if(!p.options().group().equals("wheat spikelet"))
                block(button(s("Count spikelets in whole photo","整张照片小穗计数"),GREEN,MINT,
                        ()->rerun(p,Parameters.defaults(Gateway.SPROUT).target("wheat spikelet"))),6);
            block(button(s("Run again with another model or settings","更换模型或参数重新分析"),WHITE,GREEN,()->choose(p)),10);
        }
        if(p.options().perSpike && !p.done() && p.result().isFile()) SpikeReview.render(this,p);
        if(!p.error().isEmpty())block(text(p.error(),14,p.state().equals("active")?GREEN:RED,false),8);
        if(!captureOnly() && p.state().equals("failed"))block(button(automatic()?s("Retry upload","重试上传"):s("Return to queue","重新加入队列"),WHITE,GREEN,()->{
            db.state(p.id(),"waiting","",0); Upload.schedule(this);draw(false);
        }),10);
        recordActions(p);
    }

    private void recordActions(Photo p) {
        block(button(p.note().isEmpty()?s("+  Add plot, cultivar or sample notes","＋ 添加地块、品种或样本备注"):p.note()+s("   ·   Edit","   ·   编辑"),GREEN,MINT,
                ()->editNote(p)),14);
        if(!p.state().equals("active"))block(button(s("Delete record","删除记录"),RED,WHITE,()->library.delete(Collections.singletonList(p))),10);
    }
    void showImage(Photo p,java.util.function.IntConsumer onHit) {
        if(layerRecord!=p.id()){layerRecord=p.id();layer=Profile.Pass.SPIKELETS;highlight=-1;}
        boolean profile=p.full() && p.done();
        boolean gwhs=!p.local() && p.options().gwhs();
        Profile.Pass shown=profile && (!gwhs || layer==Profile.Pass.SYMPTOMS) ? layer : Profile.Pass.SPIKELETS;
        int focus=highlight;
        if(profile && focus<0) {
            String layerName=gwhs ? (shown==Profile.Pass.SYMPTOMS?s("Symptom","症状"):s("Structure","结构")) : passName(shown);
            block(button(s("Layer   /   ","图层   /   ")+layerName+"  ▾",GREEN,MINT,()->{
                Profile.Pass[] passes=gwhs ? new Profile.Pass[]{Profile.Pass.SPIKELETS,Profile.Pass.SYMPTOMS} : Profile.Pass.values();
                String[] labels=new String[passes.length];
                for(int i=0;i<passes.length;i++)labels[i]=gwhs ? (i==0?s("Structure","结构"):s("Symptom","症状")) : passName(passes[i]);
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
                File layerFile = gwhs && shown==Profile.Pass.SYMPTOMS ? GwhsProfile.symptomFile(p.result()) : shown.file(p.result());
                String raw=p.done() || (gwhs && layerFile.isFile()) ? Profile.read(layerFile) : null;
                Prediction data=raw==null?null:new Prediction(raw,p.w(),p.h());
                if(data!=null && focus>=0)data.heads.removeIf(head->head.idx()!=focus);
                Map<Integer,Integer> anchors = new HashMap<>();
                if (gwhs && shown==Profile.Pass.SYMPTOMS && focus<0 && onHit!=null) {
                    org.json.JSONArray items=new org.json.JSONObject(Profile.read(Profile.summary(p.result()))).getJSONArray("spikelets");
                    for(int i=0;i<items.length();i++) {
                        org.json.JSONObject item=items.getJSONObject(i);
                        if(!item.isNull("symptom_idx")) anchors.put(item.getInt("symptom_idx"),item.getInt("idx"));
                    }
                }
                List<String> legend=new ArrayList<>();
                Map<Integer,Integer> palette=new HashMap<>();
                boolean classes = raw!=null && !profile && p.options().spec().output() == ModelCatalog.Output.CLASSES;
                boolean other = raw!=null && !p.options().spec().instances() && !classes;
                ResultPanel result = raw != null && other ? ResultPanel.read(p.model(),raw,chinese) : null;
                if(raw!=null && (classes || (profile && !gwhs && shown.model().equals("sprout2-semantic")))) {
                    org.json.JSONArray objects=new org.json.JSONObject(raw).getJSONArray("objects");
                    for(int i=0;i<objects.length();i++) {
                        String category=objects.getJSONObject(i).optString("category",s("Mask","掩膜"));
                        legend.add(category);
                        if (profile) palette.put(data.heads.get(i).idx(),Overlay.traitColor(category));
                    }
                }
                Bitmap masks=data==null || data.heads.stream().noneMatch(h -> h.mask()!=null)?null:Overlay.renderMasks(p.w(),p.h(),data,palette);
                runOnUiThread(()->{
                    if(pass!=generation || isDestroyed())return;
                    Overlay overlay=new Overlay(this,bmp,masks,data,palette);
                    overlay.showIds=gwhs || ((profile || onHit!=null) && shown==Profile.Pass.SPIKELETS);
                    if(gwhs && shown==Profile.Pass.SYMPTOMS && focus<0 && onHit!=null) overlay.onHit=id->{
                        Integer anchor=anchors.get(id);
                        if(anchor!=null)onHit.accept(anchor);
                        else toast(s("No paired structure spikelet.","没有对应的结构小穗。"));
                    };
                    else if(shown==Profile.Pass.SPIKELETS && focus<0)overlay.onHit=onHit;
                    if(focus>=0)overlay.focusSelection();
                    frame.addView(overlay,MATCH_PARENT,MATCH_PARENT);
                    if(data==null)return;
                    if (result != null) {
                        result.render(this,extra);
                        if (!data.warnings.isEmpty()) extra.addView(text(data.warnings,14,RED,false));
                        return;
                    }
                    OverlayControls.bind(this, layers, overlay, onHit != null && focus < 0);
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
    void editNote(Photo p) {
        EditText input=new EditText(this);
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        input.setMinLines(2); input.setMaxLines(6);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(2000)});
        input.setText(p.note());
        new AlertDialog.Builder(this).setTitle(s("Photo note","照片备注")).setView(input)
                .setNegativeButton(android.R.string.cancel,null)
                .setPositiveButton(s("Save","保存"),(d,w)->{db.note(p.id(),input.getText().toString().trim());draw(true);}).show();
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
        StudyDialog.open(this,true,add?0:project,add?"":title());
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
        if (!settings.spec().standard()) return settings;
        String target=prefs.getString("target","wheat head");
        if(target.codePointCount(0,target.length())>120 && !id.equals(Gateway.SAM))target="wheat head";
        return settings.target(target);
    }
    void choose(Photo repeat) {
        String title = repeat == null ? s("Model for new photos","新照片使用的模型") :
                s("Reanalyze ","重新分析 ") + repeat.trace().displayLabel();
        modelPicker.choose(title, false, id -> {
            if (repeat != null) {
                configure(id, repeat);
                return;
            }
            if (current(id).needsInput() && ModelCatalog.get(id).output() != ModelCatalog.Output.COUNT) {
                configure(id, null);
                return;
            }
            prefs.edit().putString("model",id).apply();
            draw(true);
        });
    }
    EditText field(LinearLayout panel,String label,String initial,int type) {
        gap(panel,10);
        TextView caption=text(label,14,INK,true);
        panel.addView(caption);
        EditText edit=new EditText(this);
        edit.setId(View.generateViewId());
        caption.setLabelFor(edit.getId());
        edit.setInputType(type);
        edit.setSingleLine();
        edit.setText(initial);
        edit.setTextSize(16);
        panel.addView(edit);
        return edit;
    }
    void configure(String id,Photo repeat) {
        new ParameterDialog(this,Collections.emptyList(),repeat).show(id,0);
    }
    void editParameters(List<Photo> items,int skipped) {
        new ParameterDialog(this,items,null).show(items.get(0).model(),skipped);
    }
    void rerun(Photo source, Parameters options) {
        rerun(source, options, null);
    }
    void rerun(Photo source,Parameters options, ImageSettings settings) {
        io.execute(()->{
            try {
                long created=db.rerun(source,options,settings);
                Upload.schedule(this);
                runOnUiThread(()->{
                    if(!isDestroyed() && detail==source.id()){detail=created;draw(false);}
                });
            } catch(Exception e) {runOnUiThread(()->toast(s("Check original access and storage, or reuse the saved JPEG.","请检查原图权限及存储空间，或沿用现有 JPEG。")));}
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
        panel.addView(text(getString(R.string.app_name)+"  "+BuildConfig.VERSION_NAME+
                s(" · Build "," · 构建 ")+BuildConfig.VERSION_CODE,14,GRAY,false));
        Switch auto=new Switch(this);
        auto.setText(s("Auto-upload","自动上传"));auto.setTextSize(17);auto.setTextColor(INK);
        boolean local = captureOnly();
        auto.setTypeface(Typeface.DEFAULT_BOLD);auto.setMinHeight(dp(48));auto.setChecked(!local && automatic());
        auto.setEnabled(!local);panel.addView(auto);
        TextView hint=text("",14,GRAY,false);panel.addView(hint);
        Runnable explain=()->hint.setText(local?
            s("Capture only is on. To use uploads, choose With analysis on Capture.","已开启仅采集。如需上传，请在采集页选择“采集并分析”。"):auto.isChecked()?
            s("Upload queued and new photos from all projects when connected.","联网后自动上传所有项目的待处理记录和新照片。"):
            s("Keep photos on this phone. Use Queue to upload once. A request already in progress can finish.","照片保留在手机上，可在队列中单次上传。已发出的请求会继续完成。"));
        auto.setOnCheckedChangeListener((v,on)->explain.run());explain.run();
        gap(panel,12);
        TextView languageLabel=text("Language  /  语言",14,GREEN,true);
        panel.addView(languageLabel);
        String[] codes={"en","zh","system"};
        Spinner languages=new Spinner(this);
        languages.setId(View.generateViewId());
        languageLabel.setLabelFor(languages.getId());
        languages.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,
                new String[]{"English","简体中文",s("System default","跟随系统")}));
        languages.setSelection(Math.max(0,Arrays.asList(codes).indexOf(prefs.getString("language","en"))));
        panel.addView(languages,MATCH_PARENT,dp(48));
        Set<String> models = ModelPicker.visible(prefs);
        TextView modelHeader = modelPicker.settings(panel, models);
        gap(panel,8);
        panel.addView(text(s("Records and review","记录和结果查看"),14,GREEN,true));
        CheckBox cameraGps=preference(panel,s("Record phone location for camera photos","记录相机拍照时的手机位置"),FieldLocation.ENABLED,false);
        CheckBox oldest=preference(panel,s("Show oldest records first","按最早记录优先排序"),"oldest",false);
        CheckBox focus=preference(panel,s("Highlight masks in previews","在缩略图突出目标掩膜"),"focus",true);
        CheckBox dense=preference(panel,s("Show boxes and scores on dense images","密集图像也显示边框和分数"),"denseLabels",false);
        gap(panel,8);panel.addView(text(s("Uploads","上传"),14,GREEN,true));
        TeamKeySetting key = new TeamKeySetting(this, panel, prefs.contains("secret"));
        if(!local && paused())panel.addView(text(s("Queue is paused. Resume it in Queue.","队列已暂停。请前往队列恢复。"),14,RED,false));
        panel.addView(text(s("Android Keystore protects your key. Uploads go to api.global-wheat.com. Clearing the key stops future uploads.","密钥由 Android Keystore 保护。图片将上传至 api.global-wheat.com。清除密钥会停止后续上传。"),14,GRAY,false));
        if(!local && tab==2)panel.addView(text(s("After enabling uploads or changing the key here, resume in Queue.","在此开启自动上传或更改密钥后，请前往队列恢复上传。"),14,GRAY,false));
        ScrollView wrap=new ScrollView(this);wrap.addView(panel);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(s("Settings","设置")).setView(wrap)
            .setNegativeButton(s("Cancel","取消"),null)
            .setNeutralButton(prefs.contains("secret")?s("Clear key","清除密钥"):null,(d,w)->{
                try { Vault.save(this,"");draw(true); }catch(Exception e){toast(s("Could not clear the key.","无法清除密钥。"));}
            }).setPositiveButton(s("Save","保存"),null).create();
        dialog.setOnDismissListener(d -> key.discard());
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            if (models.isEmpty()) {
                String message = s("Select at least one model.", "请至少选择一个模型。");
                modelHeader.setError(message);
                modelHeader.setFocusableInTouchMode(true);
                modelHeader.requestFocus();
                wrap.smoothScrollTo(0, modelHeader.getTop());
                toast(message);
                return;
            }
            String value=key.replacement();
            boolean changed=!value.isEmpty();
            try {
                if(changed) Vault.save(this,value);
                boolean start=!local && auto.isChecked() && (changed || !automatic());
                SharedPreferences.Editor edit=prefs.edit().putString("language",codes[languages.getSelectedItemPosition()])
                    .putBoolean("oldest",oldest.isChecked()).putBoolean("denseLabels",dense.isChecked())
                    .putBoolean("focus",focus.isChecked()).putBoolean(FieldLocation.ENABLED,cameraGps.isChecked());
                if(!models.equals(ModelPicker.visible(prefs))) ModelPicker.save(prefs, edit, models);
                if(!local)edit.putBoolean("autoUpload",auto.isChecked());
                if(tab==2 && (changed || start))edit.putBoolean("paused",true);
                if(focus.isChecked()!=prefs.getBoolean("focus",true))review.focusMasks=focus.isChecked();
                edit.apply();language();dialog.dismiss();
                configureLocation(cameraGps.isChecked());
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
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] results) {
        super.onRequestPermissionsResult(code,permissions,results);
        if(code==REQUEST_CAMERA_LOCATION) {
            if(hasLocationPermission()) configureLocation(true);
            else { prefs.edit().putBoolean(FieldLocation.ENABLED,false).apply();
                toast(s("Phone location is off. You can still save photos.","手机定位已关闭，仍可保存照片。")); }
        } else intake.permissionResult(code,results);
    }
    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if(field.result(request,result,data))return;
        if(ProjectExportAction.result(this,request,result,data))return;
        intake.result(request,result,data);
    }
}
