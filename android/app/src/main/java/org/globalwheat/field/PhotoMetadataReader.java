package org.globalwheat.field;

import android.content.Context;
import android.database.Cursor;
import android.location.Location;
import android.net.Uri;
import android.provider.MediaStore;
import androidx.exifinterface.media.ExifInterface;
import java.io.IOException;
import java.io.InputStream;
import java.time.DateTimeException;
import java.time.ZoneOffset;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.util.Locale;

/** Read the original before cropping or re-encoding removes EXIF. Gallery dates require an epoch or an offset. */
final class PhotoMetadataReader {
    private static final DateTimeFormatter EXIF_TIME=DateTimeFormatter.ofPattern("uuuu:MM:dd HH:mm:ss",Locale.ROOT)
            .withResolverStyle(ResolverStyle.STRICT);
    private PhotoMetadataReader() {}

    static CaptureMetadata read(Context context, Uri uri, boolean camera, long cameraReturnedAt, Location fix) {
        long captured=0;
        String timeSource="", sourceLocalTime="";
        Double latitude=null, longitude=null, accuracy=null;
        String source="";
        Long fixTime=null;
        try (InputStream stream=context.getContentResolver().openInputStream(uri)) {
            if(stream!=null) {
                ExifInterface exif=new ExifInterface(stream);
                String rawTime=exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL);
                if(rawTime!=null) sourceLocalTime=rawTime;
                captured=originalTime(exif);
                if(captured>0) timeSource="exif-datetime-original+offset";
                double[] point=exif.getLatLong();
                if(point!=null && validPoint(point[0],point[1])) {
                    latitude=point[0]; longitude=point[1]; source="exif-gps";
                    double meters=exif.getAttributeDouble(ExifInterface.TAG_GPS_H_POSITIONING_ERROR,-1);
                    if(Double.isFinite(meters) && meters>=0) accuracy=meters;
                    Long gpsTime=exif.getGpsDateTime();
                    if(gpsTime!=null && gpsTime>0) fixTime=gpsTime;
                }
            }
        } catch (IOException | RuntimeException ignored) {
            // Some document providers redact GPS or return an image with no readable EXIF.
        }
        if(captured==0 && camera && cameraReturnedAt>0) {
            captured=cameraReturnedAt; timeSource="camera-return";
        }
        if(captured==0) {
            captured=mediaDate(context,uri);
            if(captured>0) timeSource="mediastore-date-taken";
        }
        if(latitude==null && camera && fix!=null && recent(cameraReturnedAt,fix.getTime())
                && validPoint(fix.getLatitude(),fix.getLongitude())) {
            latitude=fix.getLatitude(); longitude=fix.getLongitude();
            source="foreground-"+fix.getProvider(); fixTime=fix.getTime();
            if(fix.hasAccuracy() && Float.isFinite(fix.getAccuracy()) && fix.getAccuracy()>=0)
                accuracy=(double)fix.getAccuracy();
        }
        return new CaptureMetadata(captured,timeSource,latitude,longitude,accuracy,source,fixTime,sourceLocalTime);
    }

    private static long originalTime(ExifInterface exif) {
        String time=exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL);
        String offset=exif.getAttribute(ExifInterface.TAG_OFFSET_TIME_ORIGINAL);
        if(time==null || offset==null) return 0;
        try {
            long epoch=LocalDateTime.parse(time.trim(),EXIF_TIME).toInstant(ZoneOffset.of(offset.trim())).toEpochMilli();
            String fraction=exif.getAttribute(ExifInterface.TAG_SUBSEC_TIME_ORIGINAL);
            if(fraction!=null && fraction.matches("[0-9]+"))
                epoch+=Integer.parseInt((fraction+"000").substring(0,3));
            return Math.max(0,epoch);
        } catch(DateTimeException invalid) { return 0; }
    }

    private static boolean validPoint(double lat,double lon) {
        return Double.isFinite(lat) && Double.isFinite(lon) && Math.abs(lat)<=90 && Math.abs(lon)<=180;
    }

    static boolean recent(long reference,long time) {
        return reference>0 && time>0 && time>=reference-120_000L && time<=reference+5_000L;
    }

    private static long mediaDate(Context context,Uri uri) {
        if(!"content".equals(uri.getScheme())) return 0;
        String date=MediaStore.Images.ImageColumns.DATE_TAKEN;
        try(Cursor row=context.getContentResolver().query(uri,new String[]{date},null,null,null)) {
            if(row!=null && row.moveToFirst()) {
                int col=row.getColumnIndex(date);
                if(col>=0 && !row.isNull(col)) return Math.max(0,row.getLong(col));
            }
        } catch (RuntimeException ignored) { /* Many document providers omit DATE_TAKEN. */ }
        return 0;
    }
}
