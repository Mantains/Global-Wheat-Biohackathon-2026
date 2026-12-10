package org.globalwheat.field;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import java.io.*;
import java.util.List;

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
        String label = t.total()==0 ? a.s("Import field design","导入田间设计")
                : t.index() >= t.total() ? a.s("Sampling complete","采样已完成")+" · "+t.total()+"/"+t.total()
                : a.s("Plot ","小区 ")+FieldPlan.number(t.plot(),t.metadata())+" · "+(t.index()+1)+"/"+t.total();
        a.block(a.button(label+"  ›",MainActivity.GREEN,MainActivity.MINT,() -> {
            if (t.total()==0) pick(session);
            else new AlertDialog.Builder(a).setTitle(a.s("Field design","田间设计")).setItems(new String[]{
                a.s("Choose plot","选择小区"),a.s("Import replacement CSV","重新导入 CSV")}, (d,i) -> {
                    if(i==1) pick(session); else choose(session);
                }).setNegativeButton(android.R.string.cancel,null).show();
        }),6);
    }
    void choose(long session) {
        List<FieldPlan.Plot> plots = FieldRoute.plots(a.db.getReadableDatabase(),session);
        String[] ids = new String[plots.size()];
        for (int i=0;i<ids.length;i++) {
            FieldPlan.Plot plot=plots.get(i);
            String number=FieldPlan.number(plot.id(),plot.metadata());
            ids[i]=number.equals(plot.id()) ? number : number+" · "+plot.id();
        }
        new AlertDialog.Builder(a).setTitle(a.s("Choose plot","选择小区")).setItems(ids,(d,i) -> {
            FieldRoute.seek(a.db.getWritableDatabase(),session,i); a.draw(true);
        }).show();
    }
    private void pick(long session) {
        new AlertDialog.Builder(a).setTitle(a.s("Import field design","导入田间设计"))
                .setMessage(a.s("Use one CSV row per plot, in walking order. Include plot_id or plot_number. Other columns can hold the block, variety or treatment.",
                        "CSV 每行一个小区，按田间行走顺序排列。请包含 plot_id 或 plot_number 列，可附加区组、品种或处理。"))
                .setNegativeButton(android.R.string.cancel,null)
                .setNeutralButton(a.s("Save sample CSV","保存示例 CSV"),(d,w)->{
                    Intent dest=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                            .setType("text/csv").putExtra(Intent.EXTRA_TITLE,"wheat-field-design.csv");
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
        Uri uri = data.getData(); long session = importSession; long project = a.project;
        MainActivity.io.execute(() -> {
            try (InputStream input = a.getContentResolver().openInputStream(uri)) {
                if(input == null) throw new IOException("Empty document");
                List<FieldPlan.Plot> plots = FieldPlan.parse(new InputStreamReader(input, java.nio.charset.StandardCharsets.UTF_8.newDecoder()));
                StringBuilder preview = new StringBuilder(a.s("Sampling order","采样顺序")).append(" · ").append(plots.size()).append("\n");
                for(int i=0;i<Math.min(plots.size(),12);i++) preview.append("\n").append(i+1).append(".  ").append(plots.get(i).id());
                if(plots.size()>12) preview.append("\n…");
                a.runOnUiThread(() -> {
                    if(a.isDestroyed()) return;
                    new AlertDialog.Builder(a).setTitle(a.s("Use this field design?","使用此田间设计？")).setMessage(preview)
                            .setNegativeButton(android.R.string.cancel,null).setPositiveButton(a.s("Use design","使用设计"),(d,w)->{
                                MainActivity.io.execute(()->{
                                    try {
                                        synchronized(a.db) {
                                            if(!a.db.sessions(project).containsKey(session))throw new IllegalStateException();
                                            FieldRoute.install(a.db.getWritableDatabase(),session,plots);
                                        }
                                        a.runOnUiThread(()->{if(!a.isDestroyed())a.draw(true);});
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
        return true;
    }
}
