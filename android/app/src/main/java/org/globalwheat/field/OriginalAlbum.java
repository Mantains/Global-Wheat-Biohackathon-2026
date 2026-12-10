package org.globalwheat.field;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.graphics.BitmapFactory;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.StandardCopyOption;

/** The gallery owns the unmodified camera bytes. Store owns only normalized analysis copies. */
final class OriginalAlbum {
    private static final String PREFIX="WheatField_";
    private static File directory(Context context) { return new File(context.getFilesDir(),"capture"); }

    static File begin(Context context) throws IOException {
        File dir=directory(context);
        if(!dir.isDirectory() && !dir.mkdirs())throw new IOException("Cannot create capture directory");
        return File.createTempFile("camera_",".jpg",dir);
    }

    // Only confirmed photos are eligible for retry. A camera may write an image even on cancellation.
    static File confirm(File source,String stem) throws IOException {
        File accepted=new File(source.getParentFile(),stem+".jpg");
        return Files.move(source.toPath(),accepted.toPath()).toFile();
    }

    static File[] pending(Context context) {
        File[] files=directory(context).listFiles((dir,name)->name.startsWith(PREFIX) && name.endsWith(".jpg"));
        return files==null?new File[0]:files;
    }

    static boolean valid(File file) {
        BitmapFactory.Options info=new BitmapFactory.Options();
        info.inJustDecodeBounds=true;
        BitmapFactory.decodeFile(file.getPath(),info);
        return info.outWidth>0 && info.outHeight>0;
    }

    static Uri publish(Context context,File file,String displayName) throws IOException {
        if(!valid(file))throw new IOException("No camera image");
        if(Build.VERSION.SDK_INT<29)return publishLegacy(context,file,displayName);
        ContentResolver resolver=context.getContentResolver();
        ContentValues meta=new ContentValues();
        meta.put(MediaStore.Images.Media.DISPLAY_NAME,displayName);
        meta.put(MediaStore.Images.Media.MIME_TYPE,"image/jpeg");
        meta.put(MediaStore.Images.Media.RELATIVE_PATH,Environment.DIRECTORY_PICTURES+"/WheatField");
        meta.put(MediaStore.Images.Media.DATE_TAKEN,file.lastModified());
        meta.put(MediaStore.Images.Media.IS_PENDING,1);
        Uri uri=resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,meta);
        if(uri==null)throw new IOException("Cannot create gallery entry");
        try {
            try(OutputStream out=resolver.openOutputStream(uri,"w")) {
                if(out==null || Files.copy(file.toPath(),out)!=file.length())throw new IOException("Incomplete original");
            }
            meta.clear();
            meta.put(MediaStore.Images.Media.IS_PENDING,0);
            if(resolver.update(uri,meta,null,null)!=1)throw new IOException("Cannot publish gallery entry");
            return uri;
        } catch(IOException | RuntimeException failure) {
            try { resolver.delete(uri,null,null); }
            catch(RuntimeException cleanup) { failure.addSuppressed(cleanup); }
            throw failure;
        }
    }

    @SuppressWarnings("deprecation")
    private static Uri publishLegacy(Context context,File file,String displayName) throws IOException {
        File dir=new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),"WheatField");
        if(!dir.isDirectory() && !dir.mkdirs())throw new IOException("Cannot create album");
        File target;
        File tmp=File.createTempFile(".writing_",".tmp",dir);
        try {
            try(OutputStream out=Files.newOutputStream(tmp.toPath())) {
                if(Files.copy(file.toPath(),out)!=file.length())throw new IOException("Incomplete original");
            }
            target=moveToAvailableName(tmp,dir,displayName);
        } finally { tmp.delete(); }
        MediaScannerConnection.scanFile(context,new String[]{target.getPath()},new String[]{"image/jpeg"},null);
        return Uri.fromFile(target);
    }

    // Reserve a new path atomically before moving complete bytes into place on Android 9.
    static File moveToAvailableName(File staged,File directory,String name) throws IOException {
        String stem=name.substring(0,name.length()-4);
        for(int ordinal=1;;ordinal++) {
            File target=new File(directory,ordinal==1 ? name : stem+"-"+ordinal+".jpg");
            try { Files.createFile(target.toPath()); }
            catch(FileAlreadyExistsException occupied) { continue; }
            try {
                Files.move(staged.toPath(),target.toPath(),StandardCopyOption.REPLACE_EXISTING);
                return target;
            } catch(IOException failure) {
                try { Files.deleteIfExists(target.toPath()); }
                catch(IOException cleanup) { failure.addSuppressed(cleanup); }
                throw failure;
            }
        }
    }

}
