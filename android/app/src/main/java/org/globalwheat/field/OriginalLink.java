package org.globalwheat.field;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import java.io.*;
import java.security.*;
import java.util.Base64;

/** The source URI stays private. The hash detects changed source bytes and supports export verification. */
record OriginalLink(String location, String digest) {
    static final OriginalLink NONE = new OriginalLink("", "");

    boolean available() { return !location.isEmpty() && !digest.isEmpty(); }

    static OriginalLink retain(Context context, Uri uri, boolean document) {
        if (uri == null) return NONE;
        try {
            String digest = fingerprint(context, uri);
            if (document) {
                context.getContentResolver().takePersistableUriPermission(
                        uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            }
            return new OriginalLink(uri.toString(), digest);
        } catch (IOException | RuntimeException e) {
            // Some document providers grant only one-time access. Intake can still succeed.
            return NONE;
        }
    }

    Uri verified(Context context) throws IOException {
        if (!available()) throw new IOException("Original not linked");
        Uri uri = Uri.parse(location);
        if (!digest.equals(fingerprint(context, uri))) throw new IOException("Original changed");
        return uri;
    }

    private static String fingerprint(Context context, Uri uri) throws IOException {
        MessageDigest sha;
        try {
            sha = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new AssertionError(e);
        }
        try (InputStream input = context.getContentResolver().openInputStream(uri)) {
            if (input == null) throw new FileNotFoundException();
            byte[] buffer = new byte[65536];
            for (int n; (n = input.read(buffer)) != -1;) sha.update(buffer, 0, n);
        }
        return Base64.getEncoder().encodeToString(sha.digest());
    }

    void release(Context context) {
        if (!location.startsWith("content:")) return;
        try {
            context.getContentResolver().releasePersistableUriPermission(
                    Uri.parse(location), Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (SecurityException | IllegalArgumentException ignored) {
            // Camera media belongs to this app and has no persisted document grant.
        }
    }
}
