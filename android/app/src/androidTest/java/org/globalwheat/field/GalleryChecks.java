package org.globalwheat.field;

import android.content.Context;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Build;
import android.provider.MediaStore;
import androidx.core.content.FileProvider;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Arrays;
import static org.globalwheat.field.LibraryChecks.check;

/** Opt-in test on Android 10+. Publishes and removes only its own synthetic JPEG. */
final class GalleryChecks {
    static void verify(Context context) throws Exception {
        if(Build.VERSION.SDK_INT<29)throw new UnsupportedOperationException("Requires Android 10+");
        File file=OriginalAlbum.begin(context);
        Uri published=null,duplicate=null;
        try(Store db=new Store(context.getApplicationContext(),null)) {
            try {
                Uri camera=FileProvider.getUriForFile(context,context.getPackageName()+".photos",file);
                Bitmap image=Bitmap.createBitmap(2016,1344,Bitmap.Config.ARGB_8888);
                image.eraseColor(0xff267338);
                ByteArrayOutputStream jpeg=new ByteArrayOutputStream();
                check(image.compress(Bitmap.CompressFormat.JPEG,97,jpeg));
                image.recycle();
                try(OutputStream out=context.getContentResolver().openOutputStream(camera,"w")) {
                    jpeg.writeTo(out);
                }
                check(!Arrays.asList(OriginalAlbum.pending(context)).contains(file));
                String stem=TraceIds.pendingStem("DEMO","Morning","001",java.util.UUID.randomUUID().toString());
                file=OriginalAlbum.confirm(file,stem);
                check(file.getName().equals(stem+".jpg"));
                check(Arrays.asList(OriginalAlbum.pending(context)).contains(file));
                String visibleName=TraceIds.imageStem("DEMO","Morning","001",1)+".jpg";
                published=OriginalAlbum.publish(context,file,visibleName);
                File secondFile=OriginalAlbum.begin(context);
                try {
                    Bitmap secondImage=Bitmap.createBitmap(32,32,Bitmap.Config.ARGB_8888);
                    try(OutputStream out=java.nio.file.Files.newOutputStream(secondFile.toPath())) {
                        check(secondImage.compress(Bitmap.CompressFormat.JPEG,90,out));
                    } finally { secondImage.recycle(); }
                    duplicate=OriginalAlbum.publish(context,secondFile,visibleName);
                    check(!published.equals(duplicate));
                } finally { secondFile.delete(); }
                try(Cursor row=context.getContentResolver().query(published,new String[]{
                        MediaStore.Images.Media.RELATIVE_PATH,MediaStore.Images.Media.IS_PENDING,
                        MediaStore.Images.Media.DISPLAY_NAME},null,null,null)) {
                    check(row!=null && row.moveToFirst());
                    check("Pictures/WheatField/".equals(row.getString(0)) && row.getInt(1)==0);
                    check(row.getString(2).startsWith("WheatField_DEMO_Morning_001_#1"));
                }
                long session=db.sessions(1).keySet().iterator().next();
                OriginalLink link = OriginalLink.retain(context, published, false);
                check(link.available());
                Parameters sam = new Parameters(Gateway.SAM, "wheat head", 0.31, 784, 64, "", "[[100,200,1]]");
                db.add(1, session, Uri.fromFile(file), sam, ImageSettings.FAST, link);
                check(file.delete());
                Store.Photo stored=db.photos(1).get(0);
                check(stored.w()==1008 && stored.h()==672 && stored.file().exists());
                check(stored.original().equals(link) && stored.processing().fast());
                check(db.reprocess(db.photos(1), ImageSettings.HIGH));
                Store.Photo high = db.find(stored.id());
                check(high.w() == 2016 && high.h() == 1344 && !stored.file().exists());
                check(high.state().equals("waiting") && high.options().points.equals("[[200,400,1]]"));
                check(high.options().size == 784 && high.stamp() == stored.stamp());
                long repeat = db.rerun(high, Parameters.profile(), ImageSettings.FAST);
                check(db.find(repeat).w() == 1008 && db.find(repeat).original().equals(link));
                check(db.find(repeat).captureId() == high.id() && high.captureId() == high.id());
                check(db.find(high.id()).equals(high));
                check(!db.reprocess(java.util.Collections.singletonList(stored), ImageSettings.HIGH));
                check(db.find(high.id()).equals(high));
                db.state(repeat,"active","",0);
                check(!db.reprocess(Arrays.asList(high,db.find(repeat)),ImageSettings.FAST));
                check(db.find(high.id()).equals(high) && high.file().exists());
                db.state(repeat,"waiting","",0);
                check(db.reprocess(db.photos(1), new ImageSettings(1536, 85)));
                for (Store.Photo resized : db.photos(1)) {
                    check(resized.w() == 1536 && resized.h() == 1024 && resized.processing().quality() == 85);
                }
                // Simulate content replacement at a stable URI, after staging a valid first item.
                db.getWritableDatabase().execSQL("UPDATE photos SET original_hash='changed' WHERE id=?",
                        new Object[]{stored.id()});
                java.util.List<Store.Photo> before = db.photos(1);
                try {
                    db.reprocess(before, ImageSettings.FAST);
                    throw new AssertionError("Expected a fingerprint mismatch");
                } catch (java.io.IOException expected) {
                    check(before.equals(db.photos(1)));
                    for (Store.Photo unchanged : before) check(unchanged.file().isFile());
                }
                check(db.delete(db.photos(1)) && !high.file().exists());
                try(InputStream in=context.getContentResolver().openInputStream(published)) {
                    ByteArrayOutputStream original=new ByteArrayOutputStream();
                    byte[] buffer=new byte[4096];
                    for(int n;(n=in.read(buffer))!=-1;)original.write(buffer,0,n);
                    check(Arrays.equals(jpeg.toByteArray(),original.toByteArray()));
                }
            } finally {
                file.delete();
                if(duplicate!=null)check(context.getContentResolver().delete(duplicate,null,null)==1);
                if(published!=null)check(context.getContentResolver().delete(published,null,null)==1);
                if(!db.photos(1).isEmpty())db.delete(db.photos(1));
            }
        }
    }
}
