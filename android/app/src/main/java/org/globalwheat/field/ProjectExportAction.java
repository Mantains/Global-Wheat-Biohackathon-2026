package org.globalwheat.field;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Let the user choose one parent folder for a shareable ZIP and a browsable export. */
final class ProjectExportAction {
    private static final int CHOOSE_FOLDER=12;
    private static final DateTimeFormatter STAMP=DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss",Locale.ROOT);

    private ProjectExportAction() {}

    static void chooseFolder(MainActivity activity) {
        activity.exportProject=activity.project;
        Intent picker=new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        try {
            activity.startActivityForResult(picker,CHOOSE_FOLDER);
        } catch(ActivityNotFoundException error) {
            activity.toast(activity.s("Cannot open a folder picker.","无法打开文件夹选择器。"));
        }
    }

    static boolean result(MainActivity activity,int request,int result,Intent data) {
        if(request!=CHOOSE_FOLDER)return false;
        if(result!=Activity.RESULT_OK || data==null || data.getData()==null)return true;
        Uri destination=data.getData();
        long project=activity.exportProject;
        Store store=activity.db;
        activity.toast(activity.s("Exporting the project folder and ZIP…","正在导出项目文件夹和 ZIP…"));
        MainActivity.io.execute(()->{
            try {
                Store.ProjectExport snapshot=store.exportSnapshot(project);
                String base="WheatField_"+TraceIds.segment(snapshot.name(),"project")+"_"+STAMP.format(LocalDateTime.now());
                String name=ProjectExportFiles.write(activity.getApplicationContext(),destination,base,snapshot);
                String receipt=snapshot.name()+"\n\n"+activity.s("Folder","文件夹")+"  ·  "+name
                        +"\n"+activity.s("Archive","压缩包")+"  ·  "+name+".zip";
                activity.runOnUiThread(()->{
                    if(!activity.isFinishing() && !activity.isDestroyed())
                        new AlertDialog.Builder(activity).setTitle(activity.s("Project exported","项目已导出"))
                                .setMessage(receipt).setPositiveButton(android.R.string.ok,null).show();
                });
            } catch(ProjectExportFiles.IncompleteCleanupException incomplete) {
                activity.runOnUiThread(()->activity.toast(activity.s(
                        "Export incomplete. Check the destination for partial files before retrying.",
                        "导出未完成。请先检查目标文件夹里是否有残留文件，再重试。")));
            } catch(Exception error) {
                activity.runOnUiThread(()->activity.toast(activity.s(
                        "Export failed. Check free space and choose a writable folder.",
                        "导出失败。请检查剩余空间，并选择可写的文件夹。")));
            }
        });
        return true;
    }
}
