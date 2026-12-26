package org.globalwheat.field;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import java.io.*;
import java.util.List;
import java.util.concurrent.Callable;

/** Session-scoped field layout and sampling order. File access is needed only during import. */
final class FieldCapture {
    private static final int PICK_PLAN = 46, SAVE_TEMPLATE = 47;
    private final MainActivity a;
    private long importSession;
    FieldCapture(MainActivity a) { this.a = a; }
    void save(Bundle b) { b.putLong("importPlanSession",importSession); }
    void restore(Bundle b) { importSession = b.getLong("importPlanSession"); }
    FieldRoute.Ticket current(long session) { return FieldRoute.current(a.db.getReadableDatabase(), session); }
    void render() {
        long session = a.library.session;
        FieldRoute.Ticket t = current(session);
        if (t.total()==0) {
            sampleEntry();
            LinearLayout actions=a.row();
            a.flex(actions,a.button(a.s("Import field design","导入田间设计"),MainActivity.GREEN,MainActivity.MINT,()->pick(session)));
            a.gap(actions,8);
            a.flex(actions,a.button(a.s("Create plots","创建小区"),MainActivity.GREEN,MainActivity.MINT,()->createPlots(session)));
            a.block(actions,6);
            return;
        }
        LinearLayout navigation=a.row();
        a.flex(navigation,mapButton(session));
        a.gap(navigation,8);
        a.flex(navigation,a.button(a.s("Choose plot","选择小区"),MainActivity.GREEN,MainActivity.MINT,()->choose(session)));
        a.block(navigation,4);
        boolean active=t.index()<t.total();
        String label;
        if (active) {
            int captured=FieldRoute.count(a.db.getReadableDatabase(),session,t.plot());
            label=FieldPlan.position(t.plot(),t.metadata(),a.chinese)+" · "+captured+"/"+FieldPlan.target(t.metadata())
                    +a.s(" photos"," 张照片");
        } else label=a.s("Sampling complete","采样已完成")+" · "+t.total()+a.s(t.total()==1?" plot":" plots"," 个小区");
        a.block(a.button(label+"  ›",MainActivity.INK,MainActivity.PAPER,()->{
            java.util.List<String> actions=new java.util.ArrayList<>();
            actions.add(a.s("Choose plot","选择小区"));
            actions.add(a.s("Import replacement CSV","重新导入 CSV"));
            actions.add(a.s("Create replacement plots","重新创建小区"));
            if (active) actions.add(a.s("Edit current plot","编辑当前小区"));
            new AlertDialog.Builder(a).setTitle(a.s("Field design","田间设计")).setItems(actions.toArray(new String[0]),(d,i)->{
                switch (i) {
                    case 0 -> choose(session);
                    case 1 -> pick(session);
                    case 2 -> createPlots(session);
                    case 3 -> editPlot(session,t);
                }
            }).setNegativeButton(android.R.string.cancel,null).show();
        }),6);
    }
    android.widget.TextView mapButton(long session) {
        return a.button(a.s("Plot map","小区地图"),MainActivity.GREEN,MainActivity.MINT,
                ()->FieldDesignPreview.open(a,session));
    }

    private void sampleEntry() {
        a.block(a.button(a.s("Preview sample plot map","预览示例小区地图"),MainActivity.GREEN,MainActivity.PAPER,
                ()->FieldDesignPreview.sample(a)),4);
    }

    void reviewEntry() {
        if(!a.library.all) {
            long session=a.library.session;
            if(current(session).total()>0)a.block(mapButton(session),4);
            else sampleEntry();
            return;
        }
        java.util.Map<Long,String> sessions=FieldRoute.plannedSessions(a.db.getReadableDatabase(),a.project);
        if(sessions.isEmpty()) {
            sampleEntry();
            return;
        }
        List<Long> ids=new java.util.ArrayList<>(sessions.keySet());
        a.block(a.button(a.s("Plot map","小区地图"),MainActivity.GREEN,MainActivity.MINT,()->{
            if(ids.size()==1)FieldDesignPreview.open(a,ids.get(0));
            else new AlertDialog.Builder(a).setTitle(a.s("Choose a session","选择采集批次"))
                    .setItems(sessions.values().toArray(new String[0]),(dialog,i)->FieldDesignPreview.open(a,ids.get(i)))
                    .setNegativeButton(android.R.string.cancel,null).show();
        }),4);
    }

    private LinearLayout form() {
        LinearLayout form=a.column();
        a.pad(form,20,10);
        return form;
    }
    private AlertDialog formDialog(String title,LinearLayout form,String action) {
        ScrollView scroll=new ScrollView(a); scroll.addView(form);
        return new AlertDialog.Builder(a).setTitle(title).setView(scroll).setNegativeButton(android.R.string.cancel,null)
                .setPositiveButton(action,null).show();
    }
    private static String value(EditText input) { return input.getText().toString().trim(); }
    private void createPlots(long session) {
        LinearLayout form=form();
        EditText prefix=a.field(form,a.s("Plot ID prefix (optional)","小区编号前缀（可选）"),"",InputType.TYPE_CLASS_TEXT);
        EditText first=a.field(form,a.s("First plot number","起始小区编号"),"001",InputType.TYPE_CLASS_NUMBER);
        EditText number=a.field(form,a.s("Number of plots","小区数量"),"",InputType.TYPE_CLASS_NUMBER);
        EditText target=a.field(form,a.s("Target photos per plot","每小区目标照片数"),FieldPlan.DEFAULT_TARGET,InputType.TYPE_CLASS_NUMBER);
        AlertDialog dialog=formDialog(a.s("Create plots","创建小区"),form,a.s("Preview","预览"));
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String idPrefix=value(prefix), start=value(first), count=value(number), images=value(target);
            if(!start.matches("[0-9]{1,18}")) { first.setError(a.s("Enter 1–18 digits","请输入 1 至 18 位数字")); return; }
            if (!validCount(number,count,FieldPlan.MAX_ROWS) || !validCount(target,images,Integer.MAX_VALUE)) return;
            dialog.dismiss();
            prepare(session,()->FieldPlan.sequential(idPrefix,start,count,images));
        });
    }
    private boolean validCount(EditText field,String value,int max) {
        try { if(FieldPlan.positive(value)<=max) return true; }
        catch(IllegalArgumentException ignored) { }
        field.setError(max==Integer.MAX_VALUE ? a.s("Enter a positive whole number","请输入正整数")
                : a.s("Enter a whole number from 1 to ","请输入 1 到以下上限之间的整数：")+max);
        return false;
    }
    private void editPlot(long session,FieldRoute.Ticket ticket) {
        FieldPlan.Plot plot=new FieldPlan.Plot(ticket.plot(),ticket.metadata());
        LinearLayout form=form();
        EditText target=a.field(form,a.s("Target photos","目标照片数"),Integer.toString(plot.target()),InputType.TYPE_CLASS_NUMBER);
        int decimal=InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL|InputType.TYPE_NUMBER_FLAG_SIGNED;
        FieldSite location=FieldSite.fromPlot(plot.metadata());
        EditText lat=a.field(form,a.s("Plot latitude","小区纬度"),location==null?"":Double.toString(location.latitude()),decimal);
        EditText lon=a.field(form,a.s("Plot longitude","小区经度"),location==null?"":Double.toString(location.longitude()),decimal);
        form.addView(a.text(a.s("Leave both blank to use the session or project location.","两项均留空时使用批次或项目位置。"),14,MainActivity.GRAY,false));
        AlertDialog dialog=formDialog(a.s("Edit plot ","编辑小区 ")+plot.id(),form,a.s("Save","保存"));
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            if (!validCount(target,value(target),Integer.MAX_VALUE)) return;
            try {
                FieldPlan.Plot updated=FieldPlan.settings(plot,value(target),value(lat),value(lon));
                FieldRoute.edit(a.db.getWritableDatabase(),session,ticket,updated);
                dialog.dismiss(); a.draw(true);
            } catch (IllegalArgumentException e) {
                lon.setError(a.s(e.getMessage(),"请同时输入有效纬度（−90 至 90）和经度（−180 至 180），或两项均留空。"));
            } catch (IllegalStateException e) { dialog.dismiss(); a.toast(a.s("Plot changed. Open it again.","小区已变更，请重新打开。")); }
        });
    }
    void choose(long session) {
        PlotPicker.open(a,session);
    }
    private void pick(long session) {
        new AlertDialog.Builder(a).setTitle(a.s("Import field design","导入田间设计"))
                .setMessage(a.s("Use one CSV row per plot, in walking order. Include plot_id or plot_number. Use block, row and column for the layout, target_images for the photo quota, and latitude and longitude for location. The sample has 300 accessions in 3 complete blocks, with 3 photos per plot.",
                        "CSV 每行一个小区，按田间行走顺序排列。请包含 plot_id 或 plot_number 列，用 block、row、column 指定布局，target_images 设置照片目标数，latitude 和 longitude 记录位置。示例含 300 份材料、3 个完全区组，每小区采集 3 张照片。"))
                .setNegativeButton(android.R.string.cancel,null)
                .setNeutralButton(a.s("Save sample CSV","保存示例 CSV"),(d,w)->{
                    Intent dest=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                            .setType("text/csv").putExtra(Intent.EXTRA_TITLE,"wheat-rcbd-300-accessions.csv");
                    try { a.startActivityForResult(dest,SAVE_TEMPLATE); }
                    catch(android.content.ActivityNotFoundException e) { a.toast(a.s("No document picker available.","没有可用的文件选择器。")); }
                })
                .setPositiveButton(a.s("Choose CSV","选择 CSV"),(d,w)->chooseCsv(session)).show();
    }
    static Intent fieldDesignPicker() {
        return new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("*/*").putExtra(Intent.EXTRA_MIME_TYPES, new String[]{
                        "text/csv", "text/comma-separated-values", "text/plain", "application/csv",
                        "application/vnd.ms-excel", "application/octet-stream"
                });
    }

    private void chooseCsv(long session) {
        importSession = session;
        try { a.startActivityForResult(fieldDesignPicker(),PICK_PLAN); }
        catch(android.content.ActivityNotFoundException e) { a.toast(a.s("No document picker available.","没有可用的文件选择器。")); }
    }
    boolean result(int request,int result,Intent data) {
        if(request==SAVE_TEMPLATE) {
            if(result==Activity.RESULT_OK && data!=null && data.getData()!=null) {
                Uri target=data.getData();
                MainActivity.io.execute(()->{
                    try(InputStream in=a.getAssets().open("field-design.csv");
                        OutputStream out=a.getContentResolver().openOutputStream(target)) {
                        if(out==null)throw new IOException();
                        byte[] bytes=new byte[4096];
                        for(int n;(n=in.read(bytes))!=-1;)out.write(bytes,0,n);
                        a.runOnUiThread(()->a.toast(a.s("Sample CSV saved.","示例 CSV 已保存。")));
                    } catch(IOException | RuntimeException e) { a.runOnUiThread(()->a.toast(a.s("Could not save sample.","无法保存示例。"))); }
                });
            }
            return true;
        }
        if(request != PICK_PLAN) return false;
        if(result != Activity.RESULT_OK || data == null || data.getData() == null) return true;
        Uri uri = data.getData(); long session = importSession;
        prepare(session,()->{
            try (InputStream input = a.getContentResolver().openInputStream(uri)) {
                if(input == null) throw new IOException("Empty document");
                return FieldPlan.parse(new InputStreamReader(input, java.nio.charset.StandardCharsets.UTF_8.newDecoder()));
            }
        });
        return true;
    }
    private void prepare(long session, Callable<List<FieldPlan.Plot>> read) {
        long project=a.project;
        FieldRoute.Ticket previous=current(session);
        String sessionName=a.db.sessions(project).get(session);
        MainActivity.io.execute(() -> {
            try {
                List<FieldPlan.Plot> plots=read.call();
                boolean replacing=previous.total()>0;
                StringBuilder preview=new StringBuilder(a.s("Session: ","批次：")).append(sessionName).append("\n\n");
                if(replacing) {
                    preview.append(previous.total()).append(" → ").append(plots.size()).append(a.s(" plots"," 个小区"))
                            .append("\n").append(a.s("Only matching plot IDs keep their counts. Replacing the map removes other plot progress. Saved photos keep their original labels.",
                                    "仅相同小区 ID 保留计数，其余小区进度会被移除。已保存照片保留原标签。")).append("\n\n");
                }
                preview.append(a.s("Sampling order","采样顺序")).append(" · ").append(plots.size()).append("\n");
                for(int i=0;i<Math.min(plots.size(),12);i++) preview.append("\n").append(i+1).append(".  ").append(plots.get(i).id())
                        .append(" · ").append(a.s("Target ","目标 ")).append(plots.get(i).target());
                if(plots.size()>12) preview.append("\n…");
                a.runOnUiThread(() -> {
                    if(a.isDestroyed()) return;
                    String title=replacing?a.s("Replace plot map?","替换小区地图？"):a.s("Use this field design?","使用此田间设计？");
                    String action=replacing?a.s("Replace map","替换地图"):a.s("Use design","使用设计");
                    new AlertDialog.Builder(a).setTitle(title).setMessage(preview)
                            .setNegativeButton(android.R.string.cancel,null).setPositiveButton(action,(d,w)->{
                                MainActivity.io.execute(()->{
                                    try {
                                        synchronized(a.db) {
                                            if(!a.db.sessions(project).containsKey(session))throw new IllegalStateException();
                                            FieldRoute.install(a.db.getWritableDatabase(),session,plots,previous.revision());
                                        }
                                        a.runOnUiThread(()->{
                                            if(a.isDestroyed())return;
                                            a.draw(true);
                                            if(a.tab==0 && a.project==project && a.library.session==session)
                                                FieldDesignPreview.open(a,session);
                                        });
                                    } catch(RuntimeException failure) {
                                        a.runOnUiThread(()->a.toast(a.s("Could not save this field design.","未能保存田间设计。")));
                                    }
                                });
                            }).show();
                });
            } catch(Exception e) { a.runOnUiThread(() -> { if(!a.isDestroyed()) new AlertDialog.Builder(a)
                    .setTitle(a.s("Cannot import field design","无法导入田间设计")).setMessage(e.getMessage())
                    .setPositiveButton(android.R.string.ok,null).show(); }); }
        });
    }
}
