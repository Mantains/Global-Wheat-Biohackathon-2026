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
        Uri published=null;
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
                file=OriginalAlbum.confirm(file);
                check(Arrays.asList(OriginalAlbum.pending(context)).contains(file));
                published=OriginalAlbum.publish(context,file);
                try(Cursor row=context.getContentResolver().query(published,new String[]{
                        MediaStore.Images.Media.RELATIVE_PATH,MediaStore.Images.Media.IS_PENDING,
                        MediaStore.Images.Media.DISPLAY_NAME},null,null,null)) {
                    check(row!=null && row.moveToFirst());
                    check("Pictures/WheatField/".equals(row.getString(0)) && row.getInt(1)==0);
                    check(file.getName().equals(row.getString(2)));
                }
                long session=db.sessions(1).keySet().iterator().next();
                db.add(1,session,Uri.fromFile(file),Parameters.defaults(Gateway.SPROUT));
                check(file.delete());
                Store.Photo stored=db.photos(1).get(0);
                check(stored.w()==1008 && stored.h()==672 && stored.file().exists());
                check(db.delete(db.photos(1)) && !stored.file().exists());
                try(InputStream in=context.getContentResolver().openInputStream(published)) {
                    ByteArrayOutputStream original=new ByteArrayOutputStream();
                    byte[] buffer=new byte[4096];
                    for(int n;(n=in.read(buffer))!=-1;)original.write(buffer,0,n);
                    check(Arrays.equals(jpeg.toByteArray(),original.toByteArray()));
                }
            } finally {
                file.delete();
                if(published!=null)check(context.getContentResolver().delete(published,null,null)==1);
                if(!db.photos(1).isEmpty())db.delete(db.photos(1));
            }
        }
    }
}
