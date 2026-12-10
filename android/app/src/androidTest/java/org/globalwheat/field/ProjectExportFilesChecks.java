package org.globalwheat.field;

import android.Manifest;
import android.content.ContentResolver;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.pm.ProviderInfo;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Build;
import android.os.CancellationSignal;
import android.os.ParcelFileDescriptor;
import android.provider.DocumentsContract;
import android.provider.DocumentsProvider;
import android.provider.DocumentsContract.Document;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** An isolated, on-device DocumentsProvider with real file descriptors and injected write failures. */
final class ProjectExportFilesChecks {
    private static final String AUTHORITY = "org.globalwheat.field.exportfixture";

    static void verify(Context context, boolean evidence) throws Exception {
        if (Build.VERSION.SDK_INT < 29) return; // ContentResolver.wrap is the fixture's only API 29 dependency.
        File temp = Files.createTempDirectory(context.getCacheDir().toPath(), "export-tree-").toFile();
        try (Store store=new Store(context.getApplicationContext(),null)) {
            File root = new File(temp, "tree");
            Files.createDirectory(root.toPath());
            FixtureProvider provider = new FixtureProvider(root);
            ProviderInfo info = new ProviderInfo();
            info.authority = AUTHORITY;
            info.exported = true;
            info.grantUriPermissions = true;
            info.readPermission = info.writePermission = Manifest.permission.MANAGE_DOCUMENTS;
            provider.attachInfo(context, info);
            ContentResolver resolver = ContentResolver.wrap(provider);
            Context fixture = new ContextWrapper(context) {
                @Override public ContentResolver getContentResolver() { return resolver; }
            };
            Uri tree = DocumentsContract.buildTreeDocumentUri(AUTHORITY, "root");

            long project=store.project(0,"Trial","EXP1",null,"Session-1");
            long session=store.sessions(project).keySet().iterator().next();
            FieldRoute.install(store.getWritableDatabase(), session, java.util.Collections.singletonList(
                    new FieldPlan.Plot("Plot1","{\"plot_number\":\"001\",\"block\":\"B2\"}")));
            File original=FieldSamplingChecks.rotatedOriginal(context);
            try {
                Uri source=Uri.fromFile(original);
                store.add(project,session,source,Parameters.profile(),ImageSettings.HIGH,OriginalLink.retain(context,source,false),
                        null,FieldRoute.current(store.getReadableDatabase(),session),false,java.util.UUID.randomUUID().toString(),
                        "Synthetic colour target",CaptureMetadata.unknown());
            } finally { original.delete(); }
            Store.Photo photo=store.photos(project).get(0);
            try {
                verifyCopies(store,project,photo,fixture,provider,tree,root,evidence);
            } finally { store.delete(store.photos(project)); }
        } finally { removeFixture(temp); }
    }

    private static void verifyCopies(Store store,long project,Store.Photo photo,Context fixture,FixtureProvider provider,
                                     Uri tree,File root,boolean evidence) throws Exception {
        Profile.write(photo.result(), "{\"model\":\"gwhs-mask2former-structure\",\"objects\":[]}");
        store.state(photo.id(),"failed","Synthetic interruption after Structure",0);
        Store.ProjectExport snapshot=store.exportSnapshot(project);
        File originalFile = new File(root, "Trial.zip");
        Files.write(originalFile.toPath(), new byte[]{42});
        File originalFolder = new File(root, "Trial (2)");
        Files.createDirectory(originalFolder.toPath());
        String name = ProjectExportFiles.write(fixture, tree, "Trial", snapshot);
        require(name.equals("Trial (3)"), "shared name on collision");
        File folder = new File(root, name);
        Set<String> members = new HashSet<>();
        try (ZipInputStream zip = new ZipInputStream(Files.newInputStream(new File(root, name + ".zip").toPath()))) {
            for (ZipEntry entry; (entry = zip.getNextEntry()) != null;) {
                ByteArrayOutputStream contents = new ByteArrayOutputStream();
                byte[] buf = new byte[1024];
                for (int n; (n = zip.read(buf)) != -1;) contents.write(buf, 0, n);
                require(Arrays.equals(contents.toByteArray(), Files.readAllBytes(new File(folder, entry.getName()).toPath())), entry.getName());
                members.add(entry.getName());
            }
        }
        require(members.contains("profiles/"+photo.id()+"/structure.json") && members.contains("photos/" + photo.exportImageName()), "nested artifacts");
        try (Stream<java.nio.file.Path> paths = Files.walk(folder.toPath())) {
            require(paths.filter(Files::isRegularFile).count() == members.size(), "identical membership");
        }
        Set<String> before = new HashSet<>(Arrays.asList(root.list()));
        provider.failAt = "structure.json";
        try {
            ProjectExportFiles.write(fixture, tree, "Trial", snapshot);
            throw new AssertionError("Expected nested write error");
        } catch (IOException expected) {
            require(before.equals(new HashSet<>(Arrays.asList(root.list()))), "rollback both partial outputs");
        }
        provider.failDelete = true;
        try {
            ProjectExportFiles.write(fixture, tree, "Trial", snapshot);
            throw new AssertionError("Expected incomplete-cleanup guidance");
        } catch (ProjectExportFiles.IncompleteCleanupException expected) {
            require(expected.getCause() instanceof IOException, "original failure retained");
            require(Arrays.asList(root.list()).containsAll(before), "earlier exports retained after failed cleanup");
        }
        require(Files.readAllBytes(originalFile.toPath())[0] == 42 && originalFolder.isDirectory(), "preexisting siblings");
        if (evidence) {
            java.nio.file.Path proof = Files.createTempDirectory(fixture.getCacheDir().toPath(), "folder-export-evidence-");
            Files.move(folder.toPath(), proof.resolve(name));
            Files.move(new File(root, name + ".zip").toPath(), proof.resolve(name + ".zip"));
        }
    }

    private static void removeFixture(File file) throws IOException {
        if (file.isDirectory()) for (File child : file.listFiles()) removeFixture(child);
        Files.delete(file.toPath());
    }

    private static void require(boolean value, String evidence) {
        if (!value) throw new AssertionError("Folder export check: " + evidence);
    }

    private static final class FixtureProvider extends DocumentsProvider {
        private final File root;
        private String failAt = "";
        private boolean failDelete;

        FixtureProvider(File root) { this.root = root; }
        @Override public boolean onCreate() { return true; }
        @Override public Cursor queryRoots(String[] projection) { return new MatrixCursor(projection); }

        private File file(String id) { return id.equals("root") ? root : new File(root, id.substring("root/".length())); }
        @Override public boolean isChildDocument(String parent, String child) { return child.startsWith(parent + "/"); }

        @Override public Cursor queryDocument(String id, String[] projection) {
            MatrixCursor cursor = new MatrixCursor(projection);
            cursor.addRow(new Object[]{file(id).getName()});
            return cursor;
        }

        @Override public Cursor queryChildDocuments(String parent, String[] projection, String sort) {
            MatrixCursor cursor = new MatrixCursor(projection);
            for (File child : file(parent).listFiles()) cursor.addRow(new Object[]{child.getName()});
            return cursor;
        }

        @Override public String createDocument(String parent, String type, String name) throws FileNotFoundException {
            File child = new File(file(parent), name);
            try {
                if (Document.MIME_TYPE_DIR.equals(type)) Files.createDirectory(child.toPath());
                else Files.createFile(child.toPath());
                return parent + "/" + name;
            } catch (IOException e) { throw new FileNotFoundException(e.toString()); }
        }

        @Override public ParcelFileDescriptor openDocument(String id, String mode, CancellationSignal cancellation) throws FileNotFoundException {
            if (mode.contains("w") && file(id).getName().equals(failAt)) throw new FileNotFoundException("Synthetic write failure");
            return ParcelFileDescriptor.open(file(id), ParcelFileDescriptor.parseMode(mode));
        }

        @Override public void deleteDocument(String id) throws FileNotFoundException {
            if (failDelete || !file(id).delete()) throw new FileNotFoundException("Could not remove " + id);
        }
    }
}
