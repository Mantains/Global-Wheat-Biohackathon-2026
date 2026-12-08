package org.globalwheat.field;

import android.app.AlertDialog;
import android.widget.*;
import java.util.*;
import static org.globalwheat.field.MainActivity.*;
import static org.globalwheat.field.Store.Photo;

/** Session navigation and explicit, confirmed operations on saved records. */
final class Library {
    final MainActivity a;
    long session;
    boolean all,collapsed;
    String kind;
    Library(MainActivity a){this.a=a;}
    String s(String en,String zh){return a.s(en,zh);}
    void restore() {
        Map<Long,String> sessions=a.db.sessions(a.project);
        session=a.prefs.getLong("session."+a.project,0);
        if(!sessions.containsKey(session))session=sessions.keySet().iterator().next();
        kind=null;all=false;collapsed=false;
    }
    void choose(long id) {
        all=id==0;collapsed=false;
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
    void bar() {
        LinearLayout row=a.row();
        String scope=a.tab==2 && all?s("All sessions","所有批次"):title();
        TextView pick=a.button(scope+"  ▾",GREEN,MINT,this::picker);
        pick.setMaxLines(2);pick.setEllipsize(android.text.TextUtils.TruncateAt.END);
        a.flex(row,pick);
        if(a.tab==0){a.gap(row,8);row.addView(a.button(s("+ Session","＋ 新批次"),GREEN,WHITE,()->edit(0)));}
        a.block(row,5);
    }
    void edit(long id) {
        Map<Long,String> names=a.db.sessions(a.project);
        String initial=id==0?new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm",Locale.US).format(new Date()):names.get(id);
        a.edit(id==0?s("New session","新建批次"):s("Rename session","重命名批次"),initial,name->{
            if(name.isEmpty() || names.entrySet().stream().anyMatch(e->e.getKey()!=id && e.getValue().equalsIgnoreCase(name))) {
                a.toast(s("Choose a unique session name.","请输入不重复的批次名称。"));return;
            }
            choose(a.db.session(a.project,id,name));
        });
    }
    String label(String key) {
        if(key.isEmpty())return s("All records","全部记录");
        if(key.equals("profile"))return s("Full profile","综合分析");
        String target=key.substring("target:".length());
        if(target.equals(Review.HEAD))return s("Wheat heads","麦穗");
        if(target.equals(Review.SPIKE))return s("Spikelets","小穗");
        return target;
    }
    void tree() {
        if(kind!=null) {
            a.block(a.button("‹  "+title()+"   /   "+label(kind),GREEN,MINT,()->{kind=null;a.draw(false);}),8);
            List<Photo> scope=new ArrayList<>();
            for(Photo p:a.photos)if(p.session()==session && (kind.isEmpty() || kind.equals(p.kind())))scope.add(p);
            if(!scope.isEmpty())a.block(a.button(s("Select records","批量选择")+"  ·  "+scope.size(),WHITE,GREEN,()->select(scope)),10);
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
            head.setOnClickListener(v->{if(!open)choose(id);else {collapsed=true;a.draw(true);}});
            if(open)head.addView(a.button(s("Edit","编辑"),GREEN,WHITE,()->{
                List<String> actions=new ArrayList<>();actions.add(s("Rename session","重命名批次"));
                if(counts.isEmpty() && names.size()>1)actions.add(s("Delete empty session","删除空批次"));
                new AlertDialog.Builder(a).setTitle(entry.getValue()).setItems(actions.toArray(new String[0]),(d,i)->{
                    if(i==0)edit(id);
                    else new AlertDialog.Builder(a).setTitle(s("Delete empty session?","删除空批次？")).setMessage(entry.getValue())
                        .setNegativeButton(s("Cancel","取消"),null).setPositiveButton(s("Delete","删除"),(dialog,w)->{
                            if(a.db.removeEmpty(a.project,id)){restore();choose(session);}
                            else a.toast(s("Session is in use.","此批次正在使用中。"));
                        }).show();
                }).show();
            }));
            panel.addView(head);
            if(open) {
                for(Map.Entry<String,Integer> result:counts.entrySet()) {
                    LinearLayout line=a.row();a.pad(line,18,0);a.round(line,PAPER,10);
                    TextView type=a.text(label(result.getKey()),15,INK,false);type.setMinHeight(a.dp(48));a.flex(line,type);
                    line.addView(a.text(result.getValue()+"   ›",15,GREEN,true));
                    line.setOnClickListener(v->{kind=result.getKey();a.limit=30;a.draw(false);});
                    a.gap(panel,5);panel.addView(line);
                }
                LinearLayout links=a.row();
                a.flex(links,a.button(s("Capture","采集"),GREEN,WHITE,()->{a.tab=0;a.draw(false);}));
                if(!counts.isEmpty())a.flex(links,a.button(s("Review","查看结果"),GREEN,WHITE,()->{all=false;a.review.clear();a.tab=2;a.draw(false);}));
                panel.addView(links);
            }
            a.block(panel,10);
        }
    }
    void actions(Photo p) {
        String[] names={s("Edit notes","编辑备注"),s("Move to session","移动到批次"),s("Delete record","删除记录")};
        new AlertDialog.Builder(a).setTitle(s("Record #","记录 #")+p.id())
            .setItems(names,(d,i)->{
                if(i==0)a.edit(s("Record notes","记录备注"),p.note(),note->{a.db.note(p.id(),note);a.draw(true);});
                if(i==1)move(Collections.singletonList(p));
                if(i==2)delete(Collections.singletonList(p));
            }).show();
    }
    void select(List<Photo> scope) {
        List<Photo> items=new ArrayList<>();
        for(Photo p:scope)if(!p.state().equals("active"))items.add(p);
        if(items.isEmpty()){busy();return;}
        boolean[] checked=new boolean[items.size()];
        String[] names=new String[items.size()];
        for(int i=0;i<items.size();i++){
            Photo p=items.get(i);
            names[i]="#"+p.id()+"  "+(p.note().isEmpty()?a.date(p):p.note())+"  ·  "+label(p.kind());
        }
        AlertDialog d=new AlertDialog.Builder(a).setTitle(s("Select records","选择记录"))
            .setMultiChoiceItems(names,checked,(dialog,i,on)->checked[i]=on)
            .setNeutralButton(s("All","全选"),null).setNegativeButton(s("Cancel","取消"),null)
            .setPositiveButton(s("Next","下一步"),null).show();
        d.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v->{
            boolean all=true;for(boolean b:checked)all&=b;
            for(int i=0;i<checked.length;i++){checked[i]=!all;d.getListView().setItemChecked(i,!all);}
        });
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            List<Photo> chosen=new ArrayList<>();
            for(int i=0;i<checked.length;i++)if(checked[i])chosen.add(items.get(i));
            if(chosen.isEmpty()){a.toast(s("Select at least one record.","请至少选择一条记录。"));return;}
            d.dismiss();
            new AlertDialog.Builder(a).setTitle(s("Selected","已选择")+" · "+chosen.size())
                .setItems(new String[]{s("Move to session","移动到批次"),s("Delete records","删除记录")},(dlg,i)->{
                    if(i==0)move(chosen);else delete(chosen);
                }).setNegativeButton(s("Cancel","取消"),null).show();
        });
    }
    void busy(){a.toast(s("Records changed or are being analyzed. Try again later.","记录已变更或正在分析，请稍后重试。"));}
    void move(List<Photo> chosen) {
        List<String> names=new ArrayList<>();List<Long> projects=new ArrayList<>(),ids=new ArrayList<>();
        for(Map.Entry<Long,String> project:a.db.projects().entrySet())
            for(Map.Entry<Long,String> dest:a.db.sessions(project.getKey()).entrySet()) {
                if(dest.getKey()==chosen.get(0).session())continue;
                names.add(a.displayName(project.getValue())+" / "+dest.getValue());projects.add(project.getKey());ids.add(dest.getKey());
            }
        if(ids.isEmpty()){a.toast(s("Create another session first.","请先创建另一个批次。"));return;}
        new AlertDialog.Builder(a).setTitle(s("Move to session","移动到批次")).setItems(names.toArray(new String[0]),(d,i)->{
            if(a.db.move(chosen,projects.get(i),ids.get(i))) {
                a.toast(s("Moved to ","已移至 ")+names.get(i));changed();
            }else busy();
        }).show();
    }
    void delete(List<Photo> chosen) {
        String title=chosen.size()==1?s("Delete record #","删除记录 #")+chosen.get(0).id()+"?":s("Delete records","删除记录")+" ("+chosen.size()+")?";
        new AlertDialog.Builder(a).setTitle(title).setMessage(s("Deletes the app’s photos and all their results permanently. Gallery originals are kept.","将永久删除应用内的照片及对应的全部结果，保留相册原图。"))
            .setNegativeButton(s("Cancel","取消"),null).setPositiveButton(s("Delete","删除"),(d,w)->{
                if(a.db.delete(chosen)){for(Photo p:chosen)cache.remove(p.id());changed();}
                else busy();
            }).show();
    }
    void changed(){a.detail=0;a.review.clear();a.draw(true);}
}
