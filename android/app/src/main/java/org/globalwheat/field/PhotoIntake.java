package org.globalwheat.field;

import android.Manifest;
import android.app.Activity;
import android.content.*;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.location.Location;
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
    // Processing marks an open intake. A null request within it means capture only for the whole batch.
    private Parameters options;
    private ImageSettings processing;
    private File cameraFile;
    private static final int PREFLIGHT = 45;
    private ArrayList<String> pending = new ArrayList<>();
    private FieldRoute.Ticket ticket;
    private String token;
    private boolean committing;
    private SourceCrop confirmed;
    private boolean advance;
    private String note="";
    private FieldSite imageSite;
    private long cameraReturnedAt;
    private Location cameraFix;
    int unsaved;

    PhotoIntake(MainActivity activity) { a=activity; }
    boolean inProgress() { return processing != null; }
    private String s(String en,String zh) { return a.s(en,zh); }

    void save(Bundle state) {
        if(processing==null)return;
        state.putLong("target",project);
        state.putLong("pendingSession",session);
        state.putBoolean("intakeLocal",options==null);
        if (options != null) {
            state.putString("model",options.model);
            state.putString("options",options.json());
        }
        state.putInt("captureEdge", processing.longEdge());
        state.putInt("captureQuality", processing.quality());
        state.putStringArrayList("pendingIntake",new ArrayList<>(pending));
        state.putString("intakeToken",token);
        state.putString("intakeNote",note);
        state.putLong("cameraReturnedAt",cameraReturnedAt);
        state.putParcelable("cameraFix",cameraFix);
        if(imageSite!=null) {
            state.putDouble("fieldLat",imageSite.latitude()); state.putDouble("fieldLon",imageSite.longitude());
        }
        state.putBoolean("intakeCommitting",committing);
        state.putBoolean("plotAdvance",advance);
        if(confirmed != null) state.putString("confirmedCrop",confirmed.pack());
        if(ticket != null) {
            state.putString("routeRev",ticket.revision()); state.putInt("routeIndex",ticket.index());
            state.putInt("routeTotal",ticket.total()); state.putString("routePlot",ticket.plot());
            state.putString("routeMeta",ticket.metadata());
        }
        if(cameraFile!=null)state.putString("camera",cameraFile.getPath());
    }
    void restore(Bundle state) {
        boolean local=state.getBoolean("intakeLocal");
        if(!local && state.getString("model")==null)return;
        project=state.getLong("target");
        session=state.getLong("pendingSession",a.library.session);
        options=local || a.captureOnly() ? null : Parameters.read(state.getString("model"),state.getString("options","{}"));
        processing = new ImageSettings(state.getInt("captureEdge", options==null || options.full ? 3072 : 1008),
                state.getInt("captureQuality", 93));
        if(state.getStringArrayList("pendingIntake") != null) pending=state.getStringArrayList("pendingIntake");
        token=state.getString("intakeToken"); note=state.getString("intakeNote","");
        cameraReturnedAt=state.getLong("cameraReturnedAt"); cameraFix=state.getParcelable("cameraFix");
        if(state.containsKey("fieldLat")) imageSite=new FieldSite(state.getDouble("fieldLat"),state.getDouble("fieldLon"));
        ticket=new FieldRoute.Ticket(state.getString("routeRev",""),state.getInt("routeIndex"),state.getInt("routeTotal"),
                state.getString("routePlot",""),state.getString("routeMeta",""));
        committing=state.getBoolean("intakeCommitting");
        confirmed=SourceCrop.unpack(state.getString("confirmedCrop")); advance=state.getBoolean("plotAdvance");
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
        ticket = a.field.current(session);
        options=a.capture.request();
        processing = ImagePreferences.forRequest(options).read(a.prefs);
        a.startActivityForResult(intent,code);
    }
    private boolean promptReady() {
        if(inProgress() || committing) {
            a.toast(s("Finish the current photo first.","请先完成当前照片。")); return false;
        }
        FieldRoute.Ticket t = a.field.current(a.library.session);
        if(t.total()>0 && t.index()>=t.total()) {
            a.toast(s("Sampling is complete. Choose a plot to take another photo.","采样已完成，请选择小区以继续拍摄。"));
            a.field.choose(a.library.session); return false;
        }
        Parameters request = a.capture.request();
        if (request == null || request.full || request.perSpike) return true;
        if (!request.needsInput() || request.spec().output() == ModelCatalog.Output.COUNT) return true;
        a.configure(request.model, null);
        return false;
    }
    private boolean prepareStudy(Runnable resume) {
        if (a.prefs.getBoolean("studySetup."+a.project,false) || a.db.projectCodeLocked(a.project)
                || !"First project".equals(a.db.projects().get(a.project))
                || a.db.sessions(a.project).size()!=1) return true;
        StudyDialog.open(a,true,a.project,a.title(),resume);
        return false;
    }

    void camera() {
        if (!prepareStudy(this::camera)) return;
        if (!promptReady()) return;
        if(!canSave(CAMERA_PERMISSION))return;
        try {
            cameraFile=OriginalAlbum.begin(a);
            Uri uri=FileProvider.getUriForFile(a,a.getPackageName()+".photos",cameraFile);
            Intent intent=new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
            intent.putExtra(MediaStore.EXTRA_OUTPUT,uri);
            intent.setClipData(ClipData.newRawUri("capture",uri));
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            cameraFix=a.captureFix(System.currentTimeMillis());
            launch(intent,CAMERA);
        } catch(IOException | RuntimeException e) {
            if(cameraFile!=null)cameraFile.delete();
            clear();
            a.toast(s("Could not open the camera. Check available storage.","无法打开相机，请检查可用存储空间。"));
        }
    }
    void gallery() {
        if (!prepareStudy(this::gallery)) return;
        if (!promptReady()) return;
        try {
            launch(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("image/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true),PICK);
        } catch(ActivityNotFoundException e) {
            clear();
            a.toast(s("No photo picker available.","没有可用的图片选择器。"));
        }
    }
    void result(int request,int result,Intent data) {
        if (request == PREFLIGHT) {
            if (processing == null || pending.isEmpty()) return;
            if(result==Activity.RESULT_CANCELED && pending.size()>1) pending.subList(1,pending.size()).clear();
            confirmed = result == Activity.RESULT_OK && data != null ? SourceCrop.unpack(data.getStringExtra("crop")) : null;
            advance = data != null && data.getBooleanExtra("advance",true);
            if (confirmed != null) {
                processing = new ImageSettings(data.getIntExtra("edge",1008),data.getIntExtra("quality",93));
                note = data.getStringExtra("note");
                imageSite = data.hasExtra("fieldLat") ? new FieldSite(data.getDoubleExtra("fieldLat",0),
                        data.getDoubleExtra("fieldLon",0)) : null;
            }
            committing = true;
            commit();
            return;
        }
        if (request != CAMERA && request != PICK) return;
        if (result != Activity.RESULT_OK || processing == null) {
            if (cameraFile != null) cameraFile.delete();
            clear(); return;
        }
        if (request == CAMERA) {
            if (cameraFile == null || !OriginalAlbum.valid(cameraFile)) {
                if(cameraFile != null && cameraFile.length()==0)cameraFile.delete();
                clear(); a.toast(s("The camera returned no readable image.","相机没有返回可读取的图片。")); return;
            }
            token=java.util.UUID.randomUUID().toString();
            cameraReturnedAt=System.currentTimeMillis();
            Location recentFix=a.captureFix(cameraReturnedAt);
            if(recentFix!=null) cameraFix=recentFix;
            if(!a.prefs.getBoolean(FieldLocation.ENABLED,false) || !a.hasLocationPermission()) cameraFix=null;
            try { cameraFile=OriginalAlbum.confirm(cameraFile,a.db.pendingImageStem(project,session,ticket.plot(),token)); }
            catch(IOException e) { a.toast(s("Cannot prepare the original. Check storage.","无法准备原图，请检查存储空间。")); clear(); return; }
            pending.add(FileProvider.getUriForFile(a,a.getPackageName()+".photos",cameraFile).toString());
        } else if (data != null) {
            ClipData clip = data.getClipData();
            if (clip != null) for (int i=0;i<clip.getItemCount();i++) pending.add(clip.getItemAt(i).getUri().toString());
            else if(data.getData()!=null) pending.add(data.getData().toString());
        }
        inspect();
    }

    private void inspect() {
        if(pending.isEmpty()) { clear(); return; }
        if(ticket.total()>0 && ticket.index()>=ticket.total()) {
            clear(); a.toast(s("All plots completed. Import remaining photos into another plot or session.",
                    "全部小区已采完。请为余下照片选择小区或其他批次。")); return;
        }
        if(token==null) token=java.util.UUID.randomUUID().toString();
        FieldSite inherited=FieldSite.fromPlot(ticket.metadata());
        if(inherited==null) inherited=a.db.sessionSite(session);
        if(inherited==null) inherited=a.db.projectSite(project);
        Intent preview=new Intent(a,PreflightActivity.class).setData(Uri.parse(pending.get(0)))
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                .putExtra("zh",a.chinese).putExtra("plot",ticket.plot())
                .putExtra("captureOnly",options==null)
                .putExtra("position",FieldPlan.position(ticket.plot(),ticket.metadata(),a.chinese))
                .putExtra("cameraPhoto",cameraFile!=null)
                .putExtra("locationEnabled",a.prefs.getBoolean(FieldLocation.ENABLED,false))
                .putExtra("captureTime",cameraReturnedAt).putExtra("captureFix",cameraFix)
                .putExtra("edge",processing.longEdge())
                .putExtra("quality",processing.quality());
        if(!ticket.plot().isEmpty()) {
            int captured=FieldRoute.count(a.db.getReadableDatabase(),session,ticket.plot());
            preview.putExtra("plotSaved",captured).putExtra("plotTarget",FieldPlan.target(ticket.metadata()));
        }
        if(inherited!=null) preview.putExtra("inheritedSite",inherited.latitude()+", "+inherited.longitude());
        a.startActivityForResult(preview,PREFLIGHT);
    }

    void resumeCommit() { if(committing && processing!=null && !pending.isEmpty()) commit(); }

    private void commit() {
        Uri uri=Uri.parse(pending.get(0));
        File original=cameraFile;
        io.execute(() -> {
            String error=null;
            try {
                if (confirmed!=null && !a.db.hasIntake(token)) {
                    OriginalLink link=OriginalLink.retain(a,original==null ? uri : Uri.fromFile(original),original==null);
                    CaptureMetadata metadata = PhotoMetadataReader.read(a,uri,original!=null,cameraReturnedAt,cameraFix);
                    a.db.add(project,session,uri,options,processing,link,confirmed,ticket,advance,token,note,metadata,imageSite);
                    if (options != null) Upload.schedule(a);
                }
            } catch (IOException | RuntimeException e) {
                error=s("Photo was not saved. Check the current plot and available storage.",
                        "照片未保存，请检查当前小区和可用存储空间。");
            }
            if (original!=null && original.isFile()) {
                Uri published=publish(original);
                if(published!=null) { a.db.albumSaved(original,published); original.delete(); }
            }
            String message=error;
            a.runOnUiThread(() -> {
                if(a.isDestroyed())return;
                pending.remove(0); cameraFile=null; committing=false; confirmed=null; token=null; note=""; imageSite=null;
                if(message!=null){ clear(); a.toast(message); }
                else {
                    if(!pending.isEmpty())ticket=a.field.current(session);
                    inspect();
                }
                checkOriginals(); a.draw(true);
            });
        });
    }
    private void clear() {
        processing=null; options=null; cameraFile=null; pending.clear(); committing=false; confirmed=null; token=null;
        note=""; imageSite=null; cameraReturnedAt=0; cameraFix=null;
    }
    private Uri publish(File file) {
        try { return OriginalAlbum.publish(a,file,a.db.albumDisplayName(file)); }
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
