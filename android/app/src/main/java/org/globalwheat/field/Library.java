package org.globalwheat.field;

import android.app.AlertDialog;
import android.widget.*;
import android.view.View;
import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import java.util.*;
import static org.globalwheat.field.MainActivity.*;
import static org.globalwheat.field.Store.Photo;

/** Session navigation and explicit, confirmed operations on saved records. */
final class Library {
    final MainActivity a;
    long session;
    boolean all,collapsed;
    String kind;
    final Set<Long> selected=new LinkedHashSet<>();
    List<Photo> selectable=Collections.emptyList();
    Library(MainActivity a){this.a=a;}
    String s(String en,String zh){return a.s(en,zh);}
    void restore() {
        selected.clear();previousProject=previousSession=0;
        Map<Long,String> sessions=a.db.sessions(a.project);
        session=a.prefs.getLong("session."+a.project,0);
        if(!sessions.containsKey(session))session=sessions.keySet().iterator().next();
        kind=null;all=false;collapsed=false;
    }
    void choose(long id) {
        previousProject=previousSession=0;selected.clear();all=id==0;collapsed=false;
        if(!all) {
            session=id;
            a.prefs.edit().putLong("session."+a.project,id).apply();
        }
        kind=null;a.review.clear();a.limit=30;a.draw(false);
    }
    String title(){return a.db.sessions(a.project).get(session);}
    void picker() {
        Map<Long,String> sessions=a.db.sessions(a.project);
        List<Long> ids=new ArrayList<>(sessions.keySet());
        List<String> names=new ArrayList<>(sessions.values());
        if(a.tab==2){ids.add(0,0L);names.add(0,s("All sessions","所有批次"));}
        else names.add(s("+ New session","＋ 新建批次"));
        new AlertDialog.Builder(a).setTitle(s("Collection session","采集批次"))
            .setItems(names.toArray(new String[0]),(d,i)->{if(i<ids.size())choose(ids.get(i));else edit(0);}).show();
    }
    long previousProject,previousSession;
    View location(String label,String value,Runnable open) {
        LinearLayout l=a.column();l.setGravity(android.view.Gravity.CENTER_VERTICAL);
        l.setMinimumHeight(a.dp(54));a.feedback(l,8);
        l.addView(a.text(label,12,GRAY,true));
        TextView pick=a.text(value+"  ▾",16,INK,true);
        if(a.getResources().getConfiguration().fontScale<1.5f) {
            pick.setMaxLines(2);
            pick.setEllipsize(android.text.TextUtils.TruncateAt.END);
        }
        l.addView(pick);l.setOnClickListener(v->open.run());
        l.setContentDescription(label+", "+value);
        return l;
    }
    void bar() {
        LinearLayout row=a.row();
        a.flex(row,location(s("PROJECT","项目"),a.title(),a::projects));
        a.gap(row,8);
        if(a.tab==0 || a.tab==2) {
            String scope=a.tab==2 && all?s("All sessions","所有批次"):title();
            a.flex(row,location(s("SESSION","采集批次"),scope,this::picker));
            if(a.tab==0){a.gap(row,8);row.addView(a.button(s("+ Session","＋ 新批次"),GREEN,MINT,()->edit(0)));}
        }else if(a.tab==3) {
            row.addView(a.button(s("Project actions","项目操作"),GREEN,MINT,this::projectActions));
        }else row.addView(a.text(s("All sessions","所有批次"),14,GRAY,false));
        a.block(row,6);
        if(a.tab==3) {
            long images=a.photos.stream().map(Photo::captureId).distinct().count();
            long analyses=a.photos.stream().filter(p->!p.local()).count();
            String counts=a.chinese?images+" 张照片 · "+analyses+" 次分析":
                    images+(images==1?" photo":" photos")+" · "+analyses+(analyses==1?" analysis":" analyses");
            TextView export=a.button(s("Export entire project","导出整个项目")+"\n"+counts,GREEN,MINT,
                    ()->ProjectExportAction.chooseFolder(a));
            a.block(export,6);
        }
        a.divider(6);
    }
    void projectActions(){
        String[] actions={s("+ New project","＋ 新建项目"),s("Project details","项目详情"),
                s("Export project","导出项目"),s("Delete project","删除项目")};
        new AlertDialog.Builder(a).setTitle(a.title()).setItems(actions,(d,i)->{
            switch(i){
                case 0 -> a.newProject();
                case 1 -> a.editProject(false);
                case 2 -> ProjectExportAction.chooseFolder(a);
                case 3 -> deleteProject();
            }
        }).setNegativeButton(s("Cancel","取消"),null).show();
    }
    void edit(long id) {
        Map<Long,String> names=a.db.sessions(a.project);
        String initial=id==0?new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm",Locale.US).format(new Date()):names.get(id);
        StudyDialog.open(a,false,id,initial);
    }
    String label(String key) {
        if(key.isEmpty())return s("All records","全部记录");
        if(key.equals("local"))return s("Capture only","仅采集");
        if(key.equals("per-spike"))return s("Spikelets per spike","逐穗小穗计数");
        if(key.equals("profile"))return s("Full profile · SPROUT 2","综合分析 · SPROUT 2");
        if(key.equals("gwhs-profile"))return s("Full profile · GWHS","综合分析 · GWHS");
        String target=key.substring("target:".length());
        if(target.equals(Review.HEAD))return s("Wheat heads","麦穗");
        if(target.equals(Review.SPIKE))return s("Spikelets","小穗");
        return target;
    }
    void tree() {
        if(kind!=null) {
            a.block(a.button("‹  "+title()+"   /   "+label(kind),GREEN,MINT,()->{selected.clear();kind=null;a.draw(false);}),8);
            if(previousSession!=0 && a.db.sessions(previousProject).containsKey(previousSession)){
                a.block(a.button(s("Return to previous session","返回原采集批次")+"  ›",GREEN,WHITE,()->{
                    long from=previousProject,batch=previousSession;
                    a.prefs.edit().putLong("session."+from,batch).apply();
                    a.switchTo(from);
                }),8);
            }
            List<Photo> scope=new ArrayList<>();
            for(Photo p:a.photos)if(p.session()==session && (kind.isEmpty() || kind.equals(p.kind())))scope.add(p);
            a.block(a.text(scope.size()+s(scope.size()==1?" record":" records"," 条记录")+s("  ·  Check rows to move or delete","  ·  勾选后移动或删除"),14,GRAY,false),10);
            a.records(false,scope);
            return;
        }
        LinearLayout top=a.row();
        a.flex(top,a.text(s("Sessions","采集批次"),20,INK,true));
        top.addView(a.button(s("+ Session","＋ 新批次"),WHITE,GREEN,()->edit(0)));a.block(top,12);
        Map<Long,String> names=a.db.sessions(a.project);
        Map<Long,Map<String,Integer>> totals=new HashMap<>();
        for(Photo p:a.photos) {
            Map<String,Integer> counts=totals.computeIfAbsent(p.session(),i->new LinkedHashMap<>());
            counts.merge("",1,Integer::sum);
            counts.merge(p.kind(),1,Integer::sum);
        }
        for(Map.Entry<Long,String> entry:names.entrySet()) {
            long id=entry.getKey();
            Map<String,Integer> counts=totals.getOrDefault(id,Collections.emptyMap());
            boolean open=id==session && !collapsed;
            LinearLayout panel=a.column();a.round(panel,WHITE,16);a.pad(panel,12,8);
            LinearLayout head=a.row();
            TextView title=a.text((open?"▾   ":"›   ")+entry.getValue(),17,open?GREEN:INK,true);
            title.setMinHeight(a.dp(48));a.flex(head,title);
            head.addView(a.text(""+counts.getOrDefault("",0),15,GRAY,true));
            a.feedback(head,10);head.setOnClickListener(v->{if(!open)choose(id);else {collapsed=true;a.draw(true);}});
            panel.addView(head);
            if(open) {
                FieldRoute.Ticket route=a.field.current(id);
                head.addView(a.button(s("Edit","编辑"),GREEN,WHITE,
                        ()->sessionActions(entry.getValue(),id,route,counts.isEmpty() && names.size()>1)));
                if(route.total()>0)panel.addView(a.field.mapButton(id));
                for(Map.Entry<String,Integer> result:counts.entrySet()) {
                    LinearLayout line=a.row();a.pad(line,18,0);a.round(line,PAPER,10);
                    TextView type=a.text(label(result.getKey()),15,INK,false);type.setMinHeight(a.dp(48));a.flex(line,type);
                    line.addView(a.text(result.getValue()+"   ›",15,GREEN,true));
                    a.feedback(line,10);line.setOnClickListener(v->{kind=result.getKey();a.limit=30;a.draw(false);});
                    a.gap(panel,5);panel.addView(line);
                }
                LinearLayout links=a.row();
                a.flex(links,a.button(s("Capture","采集"),GREEN,WHITE,()->{a.tab=0;a.draw(false);}));
                if(counts.getOrDefault("",0)>counts.getOrDefault("local",0))
                    a.flex(links,a.button(s("Review","查看结果"),GREEN,WHITE,()->{all=false;a.review.clear();a.tab=2;a.draw(false);}));
                panel.addView(links);
            }
            a.block(panel,10);
        }
    }
    private void sessionActions(String name,long id,FieldRoute.Ticket route,boolean canDelete) {
        boolean planned=route.total()>0;
        List<String> actions=new ArrayList<>();
        actions.add(s("Session details","批次详情"));
        if(canDelete)actions.add(planned ? s("Delete session and plot map","删除批次和小区地图")
                : s("Delete empty session","删除空批次"));
        long project=a.project;
        new AlertDialog.Builder(a).setTitle(name).setItems(actions.toArray(new String[0]),(d,i)->{
            if(i==0) { edit(id); return; }
            String message=planned ? name+"\n\n"+s("Permanently delete the map and progress for "+route.total()+" plots?",
                    "将永久删除地图以及 "+route.total()+" 个小区的采集进度。确定删除？") : name;
            new AlertDialog.Builder(a).setTitle(actions.get(1)).setMessage(message)
                    .setNegativeButton(android.R.string.cancel,null)
                    .setPositiveButton(s("Delete","删除"),(dialog,w)->{
                        if(a.db.removeSessionWithoutPhotos(project,id,route.revision())) { restore(); choose(session); }
                        else a.toast(s("Session changed. Check it again.","批次已变更，请重新检查。"));
                    }).show();
        }).show();
    }
    void actions(Photo p) {
        String[] names={s("Edit notes","编辑备注"),s("Move to project / session","移动到项目或批次"),s("Delete record","删除记录")};
        new AlertDialog.Builder(a).setTitle(p.trace().displayLabel())
            .setItems(names,(d,i)->{
                if(i==0)a.editNote(p);
                if(i==1)move(Collections.singletonList(p));
                if(i==2)delete(Collections.singletonList(p));
            }).show();
    }
    void scope(List<Photo> records) {
        selectable=new ArrayList<>();
        Set<Long> valid=new HashSet<>();
        for(Photo p:records)if(!p.state().equals("active")) {
            selectable.add(p);valid.add(p.id());
        }
        selected.retainAll(valid);
    }
    void toggle(Photo p) {
        if(p.state().equals("active")){busy();return;}
        if(!selected.remove(p.id()))selected.add(p.id());
        a.updateSelection();
    }
    void clearSelection(){selected.clear();a.updateSelection();}
    TextView action(String label,int color,int fill,Runnable run) {
        TextView t=a.button(label,color,fill,run);a.pad(t,4,5);return t;
    }
    LinearLayout toolbar() {
        List<Photo> items=new ArrayList<>();
        for(Photo p:selectable)if(selected.contains(p.id())) {
            items.add(p);
        }
        LinearLayout bar=a.column();bar.setBackgroundColor(WHITE);a.pad(bar,12,4);
        LinearLayout top=a.row();
        TextView count=a.text(items.size()+s(" selected"," 条已选"),15,INK,true);
        count.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        a.flex(top,count);
        boolean all=items.size()==selectable.size();
        top.addView(action(all?s("Clear","清空"):s("All ","全选 ")+selectable.size(),GREEN,WHITE,()->{
            if(all)selected.clear();else for(Photo p:selectable)selected.add(p.id());
            a.updateSelection();
        }));
        a.gap(top,10);top.addView(action(s("Cancel","取消"),GRAY,WHITE,this::clearSelection));
        bar.addView(top);
        List<Photo> editable=new ArrayList<>();
        for(Photo p:items)if(p.editable())editable.add(p);
        if(!a.captureOnly() && !editable.isEmpty()) {
            LinearLayout edits = a.row();
            a.flex(edits, action(s("Edit parameters","编辑参数")+"  ·  "+editable.size(),INK,BRAND,
                    ()->a.editParameters(editable,items.size()-editable.size())));
            if (editable.stream().allMatch(p -> p.original().available())) {
                a.gap(edits, 6);
                a.flex(edits, action(s("Image processing","图像处理")+" · "+editable.size(),GREEN,MINT,
                        () -> a.processing.edit(editable)));
            }
            bar.addView(edits);
            a.gap(bar,5);
        }
        LinearLayout actions=a.row();
        a.flex(actions,action(s("Move","移动"),WHITE,GREEN,()->move(items)));
        if(!a.captureOnly() && !items.isEmpty() && items.stream().noneMatch(Photo::local)){
            a.gap(actions,6);
            a.flex(actions,action(s("Profile ","综合分析 ")+items.size(),GREEN,MINT,()->a.batch(items)));
        }
        a.gap(actions,6);a.flex(actions,action(s("Delete","删除"),RED,0xffffeeea,()->delete(items)));
        bar.addView(actions);
        return bar;
    }
    void deleteProject() {
        long id=a.project;
        List<Photo> items=a.db.photos(id);
        Map<Long,String> sessions=a.db.sessions(id);
        if(items.stream().anyMatch(p->p.state().equals("active"))){busy();return;}
        String message=a.title()+"\n"+sessions.size()+s(" sessions  ·  "," 个批次  ·  ")+items.size()+s(" records"," 条记录")
            +s("\n\nPermanently remove every session, photo, queued upload and result in this project. Gallery originals are kept.",
               "\n\n永久删除本项目的所有批次、应用内照片、待上传任务及分析结果。相册原图保留。");
        if(a.db.projects().size()==1)message+=s("\nAn empty project will be created.","\n将自动创建一个空项目。");
        new AlertDialog.Builder(a).setTitle(s("Delete project?","删除整个项目？")).setMessage(message)
            .setNegativeButton(s("Cancel","取消"),null)
            .setPositiveButton(s("Delete project","删除项目"),(d,w)->{
                long next=a.db.deleteProject(id,items,sessions);
                if(next==0){busy();return;}
                for(Photo p:items)cache.remove(p.file());
                a.prefs.edit().remove("session."+id).apply();
                a.detail=0;a.switchTo(next);
                a.toast(s("Project deleted","项目已删除"));
            }).show();
    }
    void busy(){a.toast(s("Records changed or are being analyzed. Try again later.","记录已变更或正在分析，请稍后重试。"));}
    void move(List<Photo> chosen) {
        if(chosen.stream().anyMatch(p->p.state().equals("active"))){busy();return;}
        Map<Long,String> projects=a.db.projects();
        List<Long> ids=new ArrayList<>(projects.keySet());
        ids.remove(a.project);ids.add(a.project);
        List<String> names=new ArrayList<>();
        for(long id:ids)names.add(a.displayName(projects.get(id))+(id==a.project?s(" (current)","（当前）"):""));
        names.add(s("+ New project","＋ 新建项目"));
        LinearLayout panel=a.column();a.pad(panel,22,10);
        panel.addView(a.text(s("From ","从 ")+a.title()+" / "+chosen.get(0).sessionName(),14,GRAY,false));
        a.gap(panel,12);panel.addView(a.text(s("Destination project","目标项目"),14,INK,true));
        Spinner project=new Spinner(a),sessionPicker=new Spinner(a);
        project.setAdapter(new ArrayAdapter<>(a,android.R.layout.simple_spinner_dropdown_item,names));
        panel.addView(project,MATCH_PARENT,a.dp(48));
        EditText name=new EditText(a);name.setSingleLine();name.setHint(s("New project name","新项目名称"));panel.addView(name);
        EditText experimentId=new EditText(a);experimentId.setSingleLine();
        experimentId.setHint(s("Experiment ID (optional)","试验 ID（可选）"));panel.addView(experimentId);
        TextView dest=a.text(s("Destination session","目标批次"),14,INK,true);panel.addView(dest);
        panel.addView(sessionPicker,MATCH_PARENT,a.dp(48));
        List<Long> sessions=new ArrayList<>();
        project.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            public void onNothingSelected(AdapterView<?> v){}
            public void onItemSelected(AdapterView<?> v,View child,int i,long row) {
                boolean create=i==ids.size();
                name.setVisibility(create?View.VISIBLE:View.GONE);
                experimentId.setVisibility(name.getVisibility());
                dest.setVisibility(create?View.GONE:View.VISIBLE);
                sessionPicker.setVisibility(dest.getVisibility());
                sessions.clear();
                if(create)return;
                Map<Long,String> map=a.db.sessions(ids.get(i));
                map.remove(chosen.get(0).session());
                sessions.addAll(map.keySet());
                List<String> labels=new ArrayList<>(map.values());
                if(labels.isEmpty())labels.add(s("No other session here","没有其他批次"));
                sessionPicker.setAdapter(new ArrayAdapter<>(a,android.R.layout.simple_spinner_dropdown_item,labels));
            }
        });
        if(ids.size()==1 && a.db.sessions(a.project).size()==1)project.setSelection(ids.size());
        panel.addView(a.text(s("New captures will also use this destination.","新照片也将采集到该位置。"),14,GRAY,false));
        ScrollView scroll=new ScrollView(a);scroll.addView(panel);
        AlertDialog dialog=new AlertDialog.Builder(a).setTitle(s("Move records","移动记录")+" · "+chosen.size())
            .setView(scroll).setNegativeButton(s("Cancel","取消"),null).setPositiveButton(s("Move","移动"),null).show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            int i=project.getSelectedItemPosition();
            long target,batch;
            if(i==ids.size()){
                String value=name.getText().toString().trim();
                if(value.isEmpty() || projects.values().stream().anyMatch(p->a.displayName(p).equalsIgnoreCase(value))){
                    name.setError(s("Enter a unique project name.","请输入不重复的项目名称。"));return;
                }
                try { target=a.db.moveToNewProject(chosen,value,experimentId.getText().toString().trim()); }
                catch (IllegalArgumentException | android.database.sqlite.SQLiteConstraintException invalid) {
                    experimentId.setError(s("Choose a valid, unique ID.","请输入有效且不重复的 ID。"));return;
                }
                if(target==0){dialog.dismiss();busy();return;}
                batch=a.db.sessions(target).keySet().iterator().next();
            }else{
                int pos=sessionPicker.getSelectedItemPosition();
                if(pos<0 || pos>=sessions.size()){a.toast(s("Choose another project or session.","请选择其他项目或批次。"));return;}
                target=ids.get(i);batch=sessions.get(pos);
                if(!a.db.move(chosen,target,batch)){dialog.dismiss();busy();return;}
            }
            dialog.dismiss();selected.clear();a.detail=0;a.review.clear();
            long from=a.project,old=chosen.get(0).session();
            a.project=target;a.prefs.edit().putLong("project",target).putLong("session."+target,batch).apply();
            restore();previousProject=from;previousSession=old;a.tab=3;kind="";a.limit=30;a.draw(false);
            a.toast(s("Moved to ","已移至 ")+a.title()+" / "+title());
        });
    }
    void delete(List<Photo> chosen) {
        String title=chosen.size()==1?s("Delete record ","删除记录 ")+chosen.get(0).trace().displayLabel()+"?":s("Delete records","删除记录")+" ("+chosen.size()+")?";
        new AlertDialog.Builder(a).setTitle(title).setMessage(s("Deletes the app’s photos and all their results permanently. Gallery originals are kept.","将永久删除应用内的照片及对应的全部结果，保留相册原图。"))
            .setNegativeButton(s("Cancel","取消"),null).setPositiveButton(s("Delete","删除"),(d,w)->{
                if(a.db.delete(chosen)){for(Photo p:chosen)cache.remove(p.file());changed();}
                else busy();
            }).show();
    }
    void changed(){selected.clear();a.detail=0;a.review.clear();a.draw(true);}
}
