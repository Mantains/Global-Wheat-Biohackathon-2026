package org.globalwheat.field;

import android.Manifest;
import android.app.Activity;
import android.content.*;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import androidx.core.content.FileProvider;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import static org.globalwheat.field.MainActivity.io;

/** Snapshots the destination and request before crossing into a camera or document picker. */
final class PhotoIntake {
    private static final int CAMERA=10, PICK=11, CAMERA_PERMISSION=13, RETRY_PERMISSION=14;
    private final MainActivity a;
    private long project,session;
    private Parameters options;
    private ImageSettings processing;
    private File cameraFile;
    int unsaved;

    PhotoIntake(MainActivity activity) { a=activity; }
    private String s(String en,String zh) { return a.s(en,zh); }

    void save(Bundle state) {
        if(options==null)return;
        state.putLong("target",project);
        state.putLong("pendingSession",session);
        state.putString("model",options.model);
        state.putString("options",options.json());
        state.putInt("captureEdge", processing.longEdge());
        state.putInt("captureQuality", processing.quality());
        if(cameraFile!=null)state.putString("camera",cameraFile.getPath());
    }
    void restore(Bundle state) {
        if(state.getString("model")==null)return;
        project=state.getLong("target");
        session=state.getLong("pendingSession",a.library.session);
        options=Parameters.read(state.getString("model"),state.getString("options","{}"));
        processing = new ImageSettings(state.getInt("captureEdge", options.full ? 3072 : 1008),
                state.getInt("captureQuality", 93));
        String path=state.getString("camera");
        if(path!=null)cameraFile=new File(path);
    }

    private boolean canSave(int request) {
        if(Build.VERSION.SDK_INT>=29 || a.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE)==PackageManager.PERMISSION_GRANTED)return true;
        a.requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE},request);
        return false;
    }
    void permissionResult(int request,int[] result) {
        if(request!=CAMERA_PERMISSION && request!=RETRY_PERMISSION)return;
        if(result.length==0 || result[0]!=PackageManager.PERMISSION_GRANTED) {
            a.toast(s("Allow storage access to save camera originals on Android 9.","Android 9 需要存储权限才能保存拍照原图。"));
        } else if(request==CAMERA_PERMISSION)camera();
        else retry();
    }
    private void launch(Intent intent,int code) {
        project=a.project;
        session=a.library.session;
        options=a.prefs.getBoolean("full",false)?Parameters.profile():a.current(a.model());
        processing = ImagePreferences.read(a.prefs, options.full);
        a.startActivityForResult(intent,code);
    }
    private boolean promptReady() {
        if (a.prefs.getBoolean("full",false)) return true;
        Parameters request = a.current(a.model());
        if (!request.needsInput() || request.spec().output() == ModelCatalog.Output.COUNT) return true;
        a.configure(request.model, null);
        return false;
    }
    void camera() {
        if (!promptReady()) return;
        if(!canSave(CAMERA_PERMISSION))return;
        try {
            cameraFile=OriginalAlbum.begin(a);
            Uri uri=FileProvider.getUriForFile(a,a.getPackageName()+".photos",cameraFile);
            Intent intent=new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
            intent.putExtra(MediaStore.EXTRA_OUTPUT,uri);
            intent.setClipData(ClipData.newRawUri("capture",uri));
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            launch(intent,CAMERA);
        } catch(IOException | RuntimeException e) {
            if(cameraFile!=null)cameraFile.delete();
            cameraFile=null;
            options=null;
            a.toast(s("Could not open the camera. Check available storage.","无法打开相机，请检查可用存储空间。"));
        }
    }
    void gallery() {
        if (!promptReady()) return;
        try {
            launch(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("image/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true),PICK);
        } catch(ActivityNotFoundException e) {
            options=null;
            a.toast(s("No photo picker available.","没有可用的图片选择器。"));
        }
    }
    void result(int request,int result,Intent data) {
        if(request!=CAMERA && request!=PICK)return;
        File source=cameraFile;
        Parameters selected=options;
        ImageSettings settings=processing;
        long target=project,batch=session;
        cameraFile=null;
        options=null;
        if(result!=Activity.RESULT_OK) {
            if(source!=null)source.delete();
            return;
        }
        if(selected==null)return;
        if(request==CAMERA) {
            if(source==null)return;
            io.execute(()->acceptCamera(source,target,batch,selected,settings));
        } else if(data!=null) {
            List<Uri> uris=new ArrayList<>();
            ClipData clip=data.getClipData();
            if(clip!=null)for(int i=0;i<clip.getItemCount();i++)uris.add(clip.getItemAt(i).getUri());
            else if(data.getData()!=null)uris.add(data.getData());
            if(uris.isEmpty())return;
            a.toast(s("Processing ","正在处理 ")+uris.size()+s(" photos"," 张照片"));
            io.execute(()->{
                int ok = 0;
                int unlinked = 0;
                for (Uri uri : uris) {
                    OriginalLink link = OriginalLink.retain(a, uri, true);
                    if (add(target, batch, uri, selected, settings, link)) {
                        ok++;
                        if (!link.available()) unlinked++;
                    }
                }
                if(ok>0)Upload.schedule(a);
                String message = s("Saved ", "已保存 ") + ok + " / " + uris.size();
                if (ok != uris.size()) message += s(". Check formats and storage.", "。请检查格式和存储空间。");
                if (unlinked > 0) message += s(" Originals not linked: ", " 未关联原图数量：") + unlinked;
                finish(message);
            });
        }
    }
    private boolean add(long target,long batch,Uri uri,Parameters selected, ImageSettings settings, OriginalLink link) {
        try { a.db.add(target,batch,uri,selected,settings,link);return true; }
        catch(IOException | RuntimeException e) { return false; }
    }
    private void acceptCamera(File source,long target,long batch,Parameters selected, ImageSettings settings) {
        if(!OriginalAlbum.valid(source)) {
            if(source.length()==0)source.delete();
            finish(s("The camera returned no readable image.","相机没有返回可读取的图片。"));
            return;
        }
        File original;
        try { original=OriginalAlbum.confirm(source); }
        catch(IOException e) { original=source; }
        Uri published = publish(original);
        boolean saved = published != null;
        Uri local = Uri.fromFile(original);
        OriginalLink link = OriginalLink.retain(a, saved ? published : local, false);
        boolean added = add(target, batch, local, selected, settings, link);
        if(saved)original.delete();
        if(added)Upload.schedule(a);
        if(!saved)finish(added?s("Record saved. Original still waiting for Gallery.","记录已保存，原图尚未保存到相册。"):
                s("Check storage. Original kept in the app.","请检查存储空间，原图已暂存在应用内。"));
        else finish(added?s("Original saved to Pictures/WheatField.","原图已保存至 Pictures/WheatField。"):
                s("Original saved to Gallery. Import it again to create a record.","原图已存入相册，请从相册重新导入以创建记录。"));
    }
    private Uri publish(File file) {
        try { return OriginalAlbum.publish(a,file); }
        catch(IOException | RuntimeException e) { return null; }
    }
    void retry() {
        if(!canSave(RETRY_PERMISSION))return;
        io.execute(()->{
            for (File file : OriginalAlbum.pending(a)) {
                Uri published = publish(file);
                if (published != null) {
                    a.db.albumSaved(file, published);
                    file.delete();
                }
            }
            finish(OriginalAlbum.pending(a).length==0?s("Originals saved to Gallery.","原图已保存到相册。"):
                    s("Some originals are still waiting. Check storage.","部分原图仍未保存到相册，请检查存储空间。"));
        });
    }
    void checkOriginals() { io.execute(()->finish(null)); }
    private void finish(String message) {
        int count=OriginalAlbum.pending(a).length;
        a.runOnUiThread(()->{
            if(a.isDestroyed())return;
            boolean changed=unsaved!=count;
            unsaved=count;
            if(message!=null || (changed && a.tab==0 && a.detail==0))a.draw(true);
            if(message!=null)a.toast(message);
        });
    }
}
