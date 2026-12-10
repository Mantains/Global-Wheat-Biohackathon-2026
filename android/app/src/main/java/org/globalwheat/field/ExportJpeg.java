package org.globalwheat.field;

import androidx.exifinterface.media.ExifInterface;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.nio.file.Files;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.Locale;

/** Add measured capture metadata to an export copy without modifying the normalized upload image. */
final class ExportJpeg {
    private static final DateTimeFormatter DATE_TIME=utc("uuuu:MM:dd HH:mm:ss");
    private static final DateTimeFormatter FRACTION=utc("SSS");
    private static final DateTimeFormatter GPS_DATE=utc("uuuu:MM:dd");
    private static final DateTimeFormatter GPS_TIME=utc("HH:mm:ss");

    record Hashes(String normalized,String exported) {}

    private ExportJpeg() {}

    private static DateTimeFormatter utc(String pattern) {
        return DateTimeFormatter.ofPattern(pattern,Locale.ROOT).withZone(ZoneOffset.UTC);
    }

    static Hashes write(File normalized,CaptureMetadata metadata,File cacheDirectory,OutputStream output) throws IOException {
        boolean hasTime = metadata.capturedAt()>0 && !metadata.timeSource().isEmpty();
        boolean hasGps = metadata.latitude()!=null && !metadata.locationSource().isEmpty();
        boolean localOnly = !hasTime && validLocalTime(metadata.sourceLocalTime());
        if (!hasTime && !localOnly && !hasGps) {
            String digest=copyAndHash(normalized,output);
            return new Hashes(digest,digest);
        }
        // ExifInterface rewrites a JPEG in place. Only this private temporary copy is editable.
        File staged=File.createTempFile("field-export-",".jpg",cacheDirectory);
        try {
            String normalizedDigest;
            try (OutputStream scratch=Files.newOutputStream(staged.toPath())) {
                normalizedDigest=copyAndHash(normalized,scratch);
            }
            ExifInterface exif=new ExifInterface(staged.getAbsolutePath());
            if (hasTime) {
                Instant timestamp=Instant.ofEpochMilli(metadata.capturedAt());
                exif.setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL,DATE_TIME.format(timestamp));
                exif.setAttribute(ExifInterface.TAG_OFFSET_TIME_ORIGINAL,"+00:00");
                exif.setAttribute(ExifInterface.TAG_SUBSEC_TIME_ORIGINAL,FRACTION.format(timestamp));
            } else if (localOnly) {
                exif.setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL,metadata.sourceLocalTime());
                exif.setAttribute(ExifInterface.TAG_OFFSET_TIME_ORIGINAL,null);
            }
            if (hasGps) {
                exif.setLatLong(metadata.latitude(),metadata.longitude());
                if (metadata.locationTime()!=null && metadata.locationTime()>0) {
                    Instant fix=Instant.ofEpochMilli(metadata.locationTime());
                    exif.setAttribute(ExifInterface.TAG_GPS_DATESTAMP,GPS_DATE.format(fix));
                    exif.setAttribute(ExifInterface.TAG_GPS_TIMESTAMP,GPS_TIME.format(fix));
                }
            }
            exif.saveAttributes();
            return new Hashes(normalizedDigest,copyAndHash(staged,output));
        } finally {
            Files.deleteIfExists(staged.toPath());
        }
    }

    private static boolean validLocalTime(String raw) {
        if (raw.isEmpty()) return false;
        try {
            LocalDateTime.parse(raw,DATE_TIME.withResolverStyle(ResolverStyle.STRICT));
            return true;
        } catch (DateTimeParseException invalid) { return false; }
    }

    /** The stored original fingerprint is Base64 SHA-256. Expose standard hexadecimal checksums in exports. */
    static String originalDigest(String stored) {
        try {
            byte[] digest=Base64.getDecoder().decode(stored);
            return digest.length==32 ? hex(digest) : "";
        } catch (IllegalArgumentException invalid) { return ""; }
    }

    private static String copyAndHash(File source,OutputStream destination) throws IOException {
        MessageDigest digest;
        try { digest=MessageDigest.getInstance("SHA-256"); }
        catch (NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
        try (InputStream input=new DigestInputStream(Files.newInputStream(source.toPath()),digest)) {
            byte[] buffer=new byte[65536];
            for (int n; (n=input.read(buffer))!=-1;) destination.write(buffer,0,n);
        }
        return hex(digest.digest());
    }

    private static String hex(byte[] digest) {
        StringBuilder text=new StringBuilder(digest.length*2);
        for (byte b : digest) text.append(Character.forDigit((b & 0xff) >>> 4,16)).append(Character.forDigit(b & 0xf,16));
        return text.toString();
    }
}
