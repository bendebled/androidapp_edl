package be.edl.etatdeslieux;

import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.Context;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.BaseColumns;
import android.provider.MediaStore;
import android.util.LruCache;
import android.widget.ImageView;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import be.edl.etatdeslieux.store.Repository;

/** Traitement des photos : import (redimensionnement + orientation), vignettes et version allégée pour le PDF. */
final class Photos {

    /** Taille maximale (plus grand côté) des photos enregistrées. */
    private static final int MAX_SIZE = 1600;
    private static final int QUALITY = 82;
    /** Taille et qualité des photos dans le PDF (fichier plus léger à envoyer par e-mail). */
    private static final int PDF_SIZE = 1000;
    private static final int PDF_QUALITY = 72;

    private static final ExecutorService THUMBS = Executors.newFixedThreadPool(2);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static LruCache<String, Bitmap> cache;

    /** Ouvre un flux de lecture de l'image source. */
    interface Source {
        InputStream open() throws IOException;
    }

    private Photos() {
    }

    static Source fromFile(final File f) {
        return () -> new FileInputStream(f);
    }

    static Source fromUri(final ContentResolver resolver, final Uri uri) {
        return () -> resolver.openInputStream(uri);
    }

    /**
     * Photos ajoutées à la galerie du téléphone depuis {@code sinceMillis} (photos prises avec
     * l'appareil photo complet). Nécessite l'autorisation de lecture des photos.
     */
    static List<Source> recentImages(ContentResolver resolver, long sinceMillis) {
        List<Source> out = new ArrayList<>();
        Uri collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI;
        String[] projection = {BaseColumns._ID};
        String selection = MediaStore.MediaColumns.DATE_ADDED + " >= ?";
        String[] args = {String.valueOf(sinceMillis / 1000)};
        Cursor cursor = null;
        try {
            cursor = resolver.query(collection, projection, selection, args,
                    MediaStore.MediaColumns.DATE_ADDED + " ASC");
            while (cursor != null && cursor.moveToNext() && out.size() < 40) {
                long id = cursor.getLong(0);
                out.add(fromUri(resolver, ContentUris.withAppendedId(collection, id)));
            }
        } catch (RuntimeException e) {
            // accès refusé ou galerie indisponible : la liste reste vide
        } finally {
            if (cursor != null) cursor.close();
        }
        return out;
    }

    /** Importe une image : JPEG redressé selon l'EXIF et réduit à {@link #MAX_SIZE} pixels. */
    static boolean importImage(Source source, File dest) {
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            InputStream in = source.open();
            if (in == null) return false;
            try {
                BitmapFactory.decodeStream(in, null, bounds);
            } finally {
                closeQuietly(in);
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return false;

            int orientation = ExifInterface.ORIENTATION_NORMAL;
            in = source.open();
            if (in != null) {
                try {
                    orientation = new ExifInterface(in).getAttributeInt(
                            ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
                } catch (IOException | RuntimeException ignored) {
                    // pas d'informations EXIF
                } finally {
                    closeQuietly(in);
                }
            }

            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, MAX_SIZE);
            in = source.open();
            if (in == null) return false;
            Bitmap bmp;
            try {
                bmp = BitmapFactory.decodeStream(in, null, opts);
            } finally {
                closeQuietly(in);
            }
            if (bmp == null) return false;
            return saveJpeg(bmp, orientation, MAX_SIZE, QUALITY, dest);
        } catch (IOException | RuntimeException | OutOfMemoryError e) {
            //noinspection ResultOfMethodCallIgnored
            dest.delete();
            return false;
        }
    }

    /** Tourne la photo de 90° dans le sens horaire (le fichier est réécrit). */
    static boolean rotate(File file) {
        try {
            BitmapFactory.Options opts = new BitmapFactory.Options();
            Bitmap bmp = BitmapFactory.decodeFile(file.getAbsolutePath(), opts);
            if (bmp == null) return false;
            File tmp = new File(file.getParentFile(), file.getName() + ".tmp");
            if (!saveJpeg(bmp, ExifInterface.ORIENTATION_ROTATE_90, MAX_SIZE, 90, tmp)) return false;
            if (!tmp.renameTo(file)) {
                //noinspection ResultOfMethodCallIgnored
                file.delete();
                return tmp.renameTo(file);
            }
            return true;
        } catch (RuntimeException | OutOfMemoryError e) {
            return false;
        }
    }

    /** Version allégée de la photo pour le PDF (mise en cache) ; null si la photo est introuvable. */
    static byte[] pdfVersion(Context c, File photo) {
        if (!photo.exists()) return null;
        File dir = new File(c.getCacheDir(), "pdf-photos");
        //noinspection ResultOfMethodCallIgnored
        dir.mkdirs();
        File cached = new File(dir, photo.getName() + "_" + photo.lastModified() + ".jpg");
        try {
            if (!cached.exists()) {
                BitmapFactory.Options bounds = new BitmapFactory.Options();
                bounds.inJustDecodeBounds = true;
                BitmapFactory.decodeFile(photo.getAbsolutePath(), bounds);
                BitmapFactory.Options opts = new BitmapFactory.Options();
                opts.inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, PDF_SIZE);
                Bitmap bmp = BitmapFactory.decodeFile(photo.getAbsolutePath(), opts);
                if (bmp == null || !saveJpeg(bmp, ExifInterface.ORIENTATION_NORMAL, PDF_SIZE, PDF_QUALITY, cached)) {
                    return Repository.readBytes(photo);
                }
            }
            return Repository.readBytes(cached);
        } catch (IOException | RuntimeException | OutOfMemoryError e) {
            try {
                return Repository.readBytes(photo);
            } catch (IOException e2) {
                return null;
            }
        }
    }

    /** Affiche la vignette d'une photo dans {@code view} (chargement en arrière-plan). */
    static void loadThumb(final ImageView view, final File file, final int sizePx) {
        final String key = file.getAbsolutePath() + "#" + sizePx + "#" + file.lastModified();
        view.setTag(key);
        Bitmap cached = cache().get(key);
        if (cached != null) {
            view.setImageBitmap(cached);
            return;
        }
        view.setImageDrawable(null);
        THUMBS.execute(() -> {
            final Bitmap b = decodeSampled(file, sizePx);
            if (b == null) return;
            cache().put(key, b);
            MAIN.post(() -> {
                if (key.equals(view.getTag())) view.setImageBitmap(b);
            });
        });
    }

    /** Décode une image en réduisant sa taille pour qu'elle couvre environ {@code reqSize} pixels. */
    static Bitmap decodeSampled(File f, int reqSize) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(f.getAbsolutePath(), o);
            if (o.outWidth <= 0 || o.outHeight <= 0) return null;
            int s = 1;
            while (Math.min(o.outWidth, o.outHeight) / (s * 2) >= reqSize) s *= 2;
            BitmapFactory.Options o2 = new BitmapFactory.Options();
            o2.inSampleSize = s;
            return BitmapFactory.decodeFile(f.getAbsolutePath(), o2);
        } catch (RuntimeException | OutOfMemoryError e) {
            return null;
        }
    }

    // ---------------------------------------------------------------- Outils

    static int sampleSize(int w, int h, int maxSize) {
        int s = 1;
        while (Math.max(w, h) / (s * 2) >= maxSize) s *= 2;
        return s;
    }

    private static boolean saveJpeg(Bitmap bmp, int orientation, int maxSize, int quality, File dest)
            throws OutOfMemoryError {
        Matrix m = new Matrix();
        float scale = Math.min(1f, maxSize / (float) Math.max(bmp.getWidth(), bmp.getHeight()));
        if (scale < 1f) m.postScale(scale, scale);
        switch (orientation) {
            case ExifInterface.ORIENTATION_ROTATE_90:
                m.postRotate(90);
                break;
            case ExifInterface.ORIENTATION_ROTATE_180:
                m.postRotate(180);
                break;
            case ExifInterface.ORIENTATION_ROTATE_270:
                m.postRotate(270);
                break;
            case ExifInterface.ORIENTATION_FLIP_HORIZONTAL:
                m.postScale(-1, 1);
                break;
            case ExifInterface.ORIENTATION_FLIP_VERTICAL:
                m.postScale(1, -1);
                break;
            case ExifInterface.ORIENTATION_TRANSPOSE:
                m.postRotate(90);
                m.postScale(-1, 1);
                break;
            case ExifInterface.ORIENTATION_TRANSVERSE:
                m.postRotate(270);
                m.postScale(-1, 1);
                break;
            default:
                break;
        }
        Bitmap out = bmp;
        if (!m.isIdentity()) {
            out = Bitmap.createBitmap(bmp, 0, 0, bmp.getWidth(), bmp.getHeight(), m, true);
            if (out != bmp) bmp.recycle();
        }
        if (out.hasAlpha()) {
            // Images transparentes (PNG) : fond blanc plutôt que noir en JPEG.
            Bitmap flat = Bitmap.createBitmap(out.getWidth(), out.getHeight(), Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(flat);
            canvas.drawColor(Color.WHITE);
            canvas.drawBitmap(out, 0f, 0f, null);
            out.recycle();
            out = flat;
        }
        File parent = dest.getParentFile();
        //noinspection ResultOfMethodCallIgnored
        if (parent != null) parent.mkdirs();
        OutputStream os = null;
        try {
            os = new FileOutputStream(dest);
            boolean ok = out.compress(Bitmap.CompressFormat.JPEG, quality, os);
            os.flush();
            return ok;
        } catch (IOException e) {
            return false;
        } finally {
            closeQuietly(os);
            out.recycle();
        }
    }

    static void copy(InputStream in, OutputStream out) throws IOException {
        byte[] buf = new byte[32768];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        out.flush();
    }

    static void closeQuietly(java.io.Closeable c) {
        if (c == null) return;
        try {
            c.close();
        } catch (IOException ignored) {
            // rien à faire
        }
    }

    private static synchronized LruCache<String, Bitmap> cache() {
        if (cache == null) {
            int max = (int) Math.min(Runtime.getRuntime().maxMemory() / 8, 48L * 1024 * 1024);
            cache = new LruCache<String, Bitmap>(max) {
                @Override
                protected int sizeOf(String key, Bitmap value) {
                    return value.getByteCount();
                }
            };
        }
        return cache;
    }
}
