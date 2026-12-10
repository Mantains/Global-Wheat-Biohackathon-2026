package org.globalwheat.field;

import android.content.Context;
import android.content.ContextWrapper;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.location.Location;
import android.net.Uri;
import android.os.SystemClock;
import androidx.exifinterface.media.ExifInterface;
import java.io.File;
import java.io.FileOutputStream;
import java.time.Instant;

/** Synthetic JPEGs exercise the same EXIF reader used during intake without requesting device location. */
final class TraceMetadataChecks {
    static void verify(Context context) throws Exception {
        File jpeg = File.createTempFile("capture-provenance-", ".jpg", context.getCacheDir());
        try {
            Bitmap bitmap = Bitmap.createBitmap(12, 12, Bitmap.Config.ARGB_8888);
            try (FileOutputStream stream = new FileOutputStream(jpeg)) {
                if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 90, stream)) throw new AssertionError("JPEG fixture");
            } finally {
                bitmap.recycle();
            }
            Uri uri = Uri.fromFile(jpeg);
            long cameraReturnedAt = System.currentTimeMillis();
            Location fix = new Location("test");
            fix.setLatitude(51.5);
            fix.setLongitude(-0.15);
            fix.setAccuracy(7.5f);
            fix.setTime(cameraReturnedAt);
            fix.setElapsedRealtimeNanos(SystemClock.elapsedRealtimeNanos());

            CaptureMetadata imported = PhotoMetadataReader.read(context, uri, false, cameraReturnedAt, fix);
            require(imported.capturedAt() == 0 && imported.latitude() == null && imported.longitude() == null,
                    "A gallery import inherited the phone's current time or location");
            CaptureMetadata noFix = PhotoMetadataReader.read(context, uri, true, cameraReturnedAt, null);
            require(noFix.capturedAt() == cameraReturnedAt && noFix.timeSource().equals("camera-return")
                            && noFix.latitude() == null && noFix.accuracyMeters() == null,
                    "Camera metadata with location unavailable");
            // Exercise a supplied foreground fix without granting permissions on the test phone.
            Context permitted = new ContextWrapper(context) {
                @Override public int checkSelfPermission(String permission) {
                    if (android.Manifest.permission.ACCESS_FINE_LOCATION.equals(permission))
                        return PackageManager.PERMISSION_GRANTED;
                    return super.checkSelfPermission(permission);
                }
            };
            CaptureMetadata withFix = PhotoMetadataReader.read(permitted, uri, true, cameraReturnedAt, fix);
            require(withFix.capturedAt() == cameraReturnedAt && withFix.locationTime() != null
                            && withFix.locationTime() == fix.getTime() && near(withFix.accuracyMeters(),7.5)
                            && near(withFix.latitude(),51.5) && near(withFix.longitude(),-0.15),
                    "Camera fix lost its time, position or accuracy");
            require(withFix.locationSource().equals("foreground-test"),"Camera fix source missing");
            Location stale = new Location(fix);
            stale.setTime(cameraReturnedAt - java.time.Duration.ofDays(1).toMillis());
            CaptureMetadata expired = PhotoMetadataReader.read(permitted, uri, true, cameraReturnedAt, stale);
            require(expired.latitude() == null && expired.longitude() == null, "Stale fix used on a new capture");

            ExifInterface exif = new ExifInterface(jpeg);
            exif.setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, "2024:06:01 15:04:05");
            exif.setAttribute(ExifInterface.TAG_OFFSET_TIME_ORIGINAL, "+09:00");
            exif.setLatLong(-33.25, 151.125);
            exif.saveAttributes();
            CaptureMetadata fromExif = PhotoMetadataReader.read(context, uri, false, cameraReturnedAt, fix);
            require(fromExif.capturedAt() == Instant.parse("2024-06-01T06:04:05Z").toEpochMilli()
                            && near(fromExif.latitude(),-33.25) && near(fromExif.longitude(),151.125)
                            && fromExif.timeSource().equals("exif-datetime-original+offset")
                            && fromExif.locationSource().equals("exif-gps"),
                    "EXIF capture offset or coordinates lost during import");
        } finally {
            jpeg.delete();
        }
    }

    private static boolean near(Double actual, double expected) {
        return actual != null && Math.abs(actual - expected) < 0.00001;
    }

    private static void require(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
}
