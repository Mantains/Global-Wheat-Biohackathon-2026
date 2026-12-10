package org.globalwheat.field;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.DigestInputStream;
import java.security.DigestOutputStream;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Write an archive once, then stream its members into a sibling directory in the selected tree. */
final class ProjectExportFiles {
    static final class IncompleteCleanupException extends IOException {
        IncompleteCleanupException(Exception cause) {
            super("Export failed. The selected folder may still contain incomplete files.", cause);
        }
    }

    private final ContentResolver resolver;
    private final List<Uri> created = new ArrayList<>();
    private final byte[] buffer = new byte[32 * 1024];

    private ProjectExportFiles(Context context) {
        resolver = context.getContentResolver();
    }

    static synchronized String write(Context context, Uri tree, String baseName, Store.ProjectExport snapshot) throws Exception {
        checkSegment(baseName);
        if (!DocumentsContract.isTreeUri(tree)) throw new IOException("Select a folder for the export.");
        Uri root = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree));
        ProjectExportFiles files = new ProjectExportFiles(context);
        String name = files.availableName(root, baseName);
        try {
            Uri archive = files.create(root, "application/zip", name + ".zip");
            MessageDigest written = MessageDigest.getInstance("SHA-256");
            try (OutputStream output = new DigestOutputStream(files.output(archive), written)) {
                Export.write(output, snapshot.name(), snapshot.photos(), snapshot.fieldDesign(), context.getCacheDir());
            }
            Uri folder = files.create(root, Document.MIME_TYPE_DIR, name);
            files.expand(archive, folder, written.digest());
            return name;
        } catch (Exception failure) {
            files.rollback(failure);
            throw failure;
        }
    }

    private String availableName(Uri root, String base) throws IOException {
        Set<String> existing = new HashSet<>();
        Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(root, DocumentsContract.getDocumentId(root));
        try (Cursor rows = resolver.query(children, new String[]{Document.COLUMN_DISPLAY_NAME}, null, null, null)) {
            if (rows == null || rows.getExtras().getBoolean(DocumentsContract.EXTRA_LOADING))
                throw new IOException("Could not read the selected folder.");
            while (rows.moveToNext()) existing.add(rows.getString(0).toLowerCase(Locale.ROOT));
        }
        String candidate = base;
        for (int copy = 2; existing.contains(candidate.toLowerCase(Locale.ROOT))
                || existing.contains(candidate.toLowerCase(Locale.ROOT) + ".zip"); copy++)
            candidate = base + " (" + copy + ")";
        return candidate;
    }

    private Uri create(Uri parent, String type, String name) throws IOException {
        Uri document = DocumentsContract.createDocument(resolver, parent, type, name);
        if (document == null) throw new IOException("Could not create " + name);
        created.add(document);
        // Some providers silently rename existing or unsupported names. Relative CSV paths must stay exact.
        try (Cursor row = resolver.query(document, new String[]{Document.COLUMN_DISPLAY_NAME}, null, null, null)) {
            if (row == null || !row.moveToFirst() || !name.equals(row.getString(0)))
                throw new IOException("The selected folder could not preserve the name " + name);
        }
        return document;
    }

    private OutputStream output(Uri file) throws IOException {
        OutputStream stream = resolver.openOutputStream(file, "w");
        if (stream == null) throw new IOException("The selected folder could not be written.");
        return stream;
    }

    private void expand(Uri archive, Uri folder, byte[] expectedDigest) throws Exception {
        Map<String, Uri> directories = new HashMap<>();
        directories.put("", folder);
        InputStream input = resolver.openInputStream(archive);
        if (input == null) throw new IOException("Could not reopen the exported ZIP.");
        MessageDigest actual = MessageDigest.getInstance("SHA-256");
        try (DigestInputStream bytes = new DigestInputStream(input, actual);
             ZipInputStream zip = new ZipInputStream(bytes)) {
            for (ZipEntry entry; (entry = zip.getNextEntry()) != null; zip.closeEntry()) {
                String[] parts = entry.getName().split("/", -1);
                Uri parent = folder;
                String prefix = "";
                for (int i = 0; i < parts.length - 1; i++) {
                    checkSegment(parts[i]);
                    prefix += parts[i] + "/";
                    Uri child = directories.get(prefix);
                    if (child == null) {
                        child = create(parent, Document.MIME_TYPE_DIR, parts[i]);
                        directories.put(prefix, child);
                    }
                    parent = child;
                }
                if (entry.isDirectory()) continue;
                String file = parts[parts.length - 1];
                checkSegment(file);
                try (OutputStream child = output(create(parent, mimeType(file), file))) {
                    for (int count; (count = zip.read(buffer)) != -1;) child.write(buffer, 0, count);
                }
            }
            // ZipInputStream stops at the central directory. Hash its remaining bytes as well.
            while (bytes.read(buffer) != -1) { }
        }
        if (!MessageDigest.isEqual(expectedDigest, actual.digest()))
            throw new IOException("The exported ZIP could not be read back intact.");
    }

    private static void checkSegment(String value) throws IOException {
        if (value == null || value.trim().isEmpty() || value.equals(".") || value.equals("..")
                || value.contains("/") || value.contains("\\") || value.indexOf('\0') >= 0)
            throw new IOException("Invalid export path.");
    }

    private static String mimeType(String name) {
        if (name.endsWith(".csv")) return "text/csv";
        if (name.endsWith(".json")) return "application/json";
        if (name.endsWith(".jpg")) return "image/jpeg";
        return "application/octet-stream";
    }

    private void rollback(Exception cause) throws IncompleteCleanupException {
        IncompleteCleanupException incomplete = null;
        for (int i = created.size() - 1; i >= 0; i--) {
            try {
                if (!DocumentsContract.deleteDocument(resolver, created.get(i)))
                    throw new IOException("Provider declined deletion.");
            } catch (Exception cleanupError) {
                if (incomplete == null)
                    incomplete = new IncompleteCleanupException(cause);
                incomplete.addSuppressed(cleanupError);
            }
        }
        if (incomplete != null) throw incomplete;
    }
}
