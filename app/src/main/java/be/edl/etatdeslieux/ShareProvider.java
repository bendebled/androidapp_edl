package be.edl.etatdeslieux;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Donne accès, de façon temporaire et contrôlée, à des fichiers de l'application :
 * PDF à partager / imprimer / ouvrir et fichier où l'appareil photo enregistre la prise de vue.
 * Les URI ont la forme content://&lt;package&gt;.files/f/… (dossier files) ou …/c/… (dossier cache).
 */
public class ShareProvider extends ContentProvider {

    static String authority(Context c) {
        return c.getPackageName() + ".files";
    }

    static Uri uriFor(Context c, File file) {
        String path = canonical(file);
        String files = canonical(c.getFilesDir());
        String cache = canonical(c.getCacheDir());
        String root;
        String rel;
        if (path.startsWith(files + File.separator)) {
            root = "f";
            rel = path.substring(files.length() + 1);
        } else if (path.startsWith(cache + File.separator)) {
            root = "c";
            rel = path.substring(cache.length() + 1);
        } else {
            throw new IllegalArgumentException("Fichier hors des dossiers de l'application : " + path);
        }
        Uri.Builder b = new Uri.Builder().scheme("content").authority(authority(c)).appendPath(root);
        for (String part : rel.split("/")) {
            if (!part.isEmpty()) b.appendPath(part);
        }
        return b.build();
    }

    private static String canonical(File f) {
        try {
            return f.getCanonicalPath();
        } catch (IOException e) {
            return f.getAbsolutePath();
        }
    }

    private File fileFor(Uri uri) throws FileNotFoundException {
        Context c = getContext();
        List<String> segments = uri.getPathSegments();
        if (c == null || segments == null || segments.size() < 2) throw new FileNotFoundException(String.valueOf(uri));
        File base;
        if ("f".equals(segments.get(0))) {
            base = c.getFilesDir();
        } else if ("c".equals(segments.get(0))) {
            base = c.getCacheDir();
        } else {
            throw new FileNotFoundException(String.valueOf(uri));
        }
        File f = base;
        for (int i = 1; i < segments.size(); i++) f = new File(f, segments.get(i));
        String basePath = canonical(base);
        String filePath = canonical(f);
        if (!filePath.startsWith(basePath + File.separator)) {
            throw new FileNotFoundException("Chemin refusé : " + uri);
        }
        return new File(filePath);
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        File f = fileFor(uri);
        int m = ParcelFileDescriptor.parseMode(mode);
        if (mode.contains("w")) {
            File parent = f.getParentFile();
            //noinspection ResultOfMethodCallIgnored
            if (parent != null) parent.mkdirs();
        }
        return ParcelFileDescriptor.open(f, m);
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
        File f;
        try {
            f = fileFor(uri);
        } catch (FileNotFoundException e) {
            return null;
        }
        String[] cols = projection != null ? projection
                : new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE};
        List<String> names = new ArrayList<>();
        List<Object> values = new ArrayList<>();
        for (String col : cols) {
            if (OpenableColumns.DISPLAY_NAME.equals(col)) {
                names.add(col);
                values.add(f.getName());
            } else if (OpenableColumns.SIZE.equals(col)) {
                names.add(col);
                values.add(f.length());
            }
        }
        MatrixCursor cursor = new MatrixCursor(names.toArray(new String[0]), 1);
        cursor.addRow(values.toArray());
        return cursor;
    }

    @Override
    public String getType(Uri uri) {
        String last = uri.getLastPathSegment();
        if (last == null) return "application/octet-stream";
        String n = last.toLowerCase(java.util.Locale.ROOT);
        if (n.endsWith(".pdf")) return "application/pdf";
        if (n.endsWith(".jpg") || n.endsWith(".jpeg")) return "image/jpeg";
        return "application/octet-stream";
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        return null;
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        return 0;
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        return 0;
    }
}
