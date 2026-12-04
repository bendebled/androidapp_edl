package be.edl.etatdeslieux;

import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ContentResolver;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

import be.edl.etatdeslieux.model.Inspection;
import be.edl.etatdeslieux.store.PdfExchange;

/**
 * Import d'un rapport PDF généré par l'application : depuis l'écran d'accueil (choix du fichier)
 * ou depuis une autre application (« Partager » › EDL). L'état des lieux est recréé avec ses photos.
 */
public class ImportActivity extends BaseActivity {

    private static final int REQ_PICK = 8201;
    private static final String STATE_BUSY = "importBusy";
    /** Taille maximale d'un PDF importé. */
    private static final int MAX_BYTES = 150 * 1024 * 1024;

    private TextView status;
    private boolean busy;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setupActionBar("Importer un PDF", null, true);

        LinearLayout box = Ui.vertical(this);
        box.setGravity(Gravity.CENTER);
        box.setBackgroundColor(Ui.BG);
        ProgressBar bar = new ProgressBar(this);
        box.addView(bar, new LinearLayout.LayoutParams(dp(48), dp(48)));
        status = Ui.body(this, "Choisissez le PDF à importer…");
        status.setGravity(Gravity.CENTER);
        status.setPadding(dp(24), dp(16), dp(24), 0);
        box.addView(status);
        setContentView(box);

        if (savedInstanceState != null) {
            // Écran recréé : un import en cours n'a pas pu se terminer ; sinon, le fichier choisi arrive
            // dans onActivityResult.
            if (savedInstanceState.getBoolean(STATE_BUSY)) finish();
            return;
        }
        Uri shared = sharedUri(getIntent());
        if (shared != null) {
            startImport(shared);
        } else if (isExternal()) {
            fail("Aucun fichier n'a été reçu.");
        } else {
            pick();
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putBoolean(STATE_BUSY, busy);
    }

    /** Lancé depuis une autre application (et non depuis l'écran d'accueil). */
    private boolean isExternal() {
        return getIntent() != null && getIntent().getAction() != null;
    }

    @SuppressWarnings("deprecation")
    private static Uri sharedUri(Intent i) {
        if (i == null || i.getAction() == null) return null;
        if (Intent.ACTION_SEND.equals(i.getAction())) {
            Object extra = i.getParcelableExtra(Intent.EXTRA_STREAM);
            if (extra instanceof Uri) return (Uri) extra;
            ClipData clip = i.getClipData();
            if (clip != null && clip.getItemCount() > 0) return clip.getItemAt(0).getUri();
            return null;
        }
        if (Intent.ACTION_VIEW.equals(i.getAction())) return i.getData();
        return null;
    }

    private void pick() {
        Intent open = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        open.addCategory(Intent.CATEGORY_OPENABLE);
        open.setType("application/pdf");
        try {
            startActivityForResult(open, REQ_PICK);
        } catch (ActivityNotFoundException e) {
            Intent get = new Intent(Intent.ACTION_GET_CONTENT);
            get.addCategory(Intent.CATEGORY_OPENABLE);
            get.setType("application/pdf");
            try {
                startActivityForResult(Intent.createChooser(get, "Choisir le PDF"), REQ_PICK);
            } catch (ActivityNotFoundException e2) {
                fail("Aucune application ne permet de choisir un fichier sur ce téléphone.");
            }
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_PICK) return;
        if (resultCode != RESULT_OK || data == null || data.getData() == null) {
            finish();
            return;
        }
        startImport(data.getData());
    }

    // ------------------------------------------------------------------ Import

    private void startImport(final Uri uri) {
        busy = true;
        status.setText("Lecture du PDF…");
        final ContentResolver resolver = getContentResolver();
        new Thread(() -> {
            PdfExchange.Imported result = null;
            String error = null;
            try {
                result = PdfExchange.read(readAll(resolver, uri));
            } catch (PdfExchange.ImportException e) {
                error = e.getMessage();
            } catch (IOException | SecurityException e) {
                error = "Le fichier n'a pas pu être lu.";
            } catch (RuntimeException | OutOfMemoryError | StackOverflowError e) {
                error = "Ce PDF n'a pas pu être importé.";
            }
            final PdfExchange.Imported imported = result;
            final String message = error;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (message != null) {
                    fail(message);
                } else {
                    confirm(imported);
                }
            });
        }).start();
    }

    private static byte[] readAll(ContentResolver resolver, Uri uri) throws IOException, PdfExchange.ImportException {
        InputStream in = resolver.openInputStream(uri);
        if (in == null) throw new IOException("flux indisponible");
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream(1 << 20);
            byte[] buf = new byte[65536];
            int k;
            while ((k = in.read(buf)) > 0) {
                out.write(buf, 0, k);
                if (out.size() > MAX_BYTES) throw new PdfExchange.ImportException("Ce fichier est trop volumineux.");
            }
            return out.toByteArray();
        } finally {
            Photos.closeQuietly(in);
        }
    }

    /** Si cet état des lieux est déjà sur le téléphone, on propose d'en importer une copie. */
    private void confirm(final PdfExchange.Imported imported) {
        Inspection existing = repo().get(imported.inspection.id);
        if (existing == null) {
            save(imported, false);
            return;
        }
        status.setText("");
        new AlertDialog.Builder(this)
                .setTitle("Déjà sur ce téléphone")
                .setMessage("L'état des lieux " + (existing.isExit() ? "de sortie" : "d'entrée") + " « "
                        + existing.displayTitle() + " »" + (existing.date.isEmpty() ? "" : " du " + existing.date)
                        + " est déjà présent dans l'application.\n\nImporter le PDF comme une copie ? "
                        + "L'état des lieux existant ne sera pas modifié.")
                .setPositiveButton("Importer une copie", (d, w) -> save(imported, true))
                .setNegativeButton("Annuler", (d, w) -> finish())
                .setOnCancelListener(d -> finish())
                .show();
    }

    private void save(final PdfExchange.Imported imported, final boolean asCopy) {
        status.setText("Enregistrement de l'état des lieux…");
        new Thread(() -> {
            final boolean ok = repo().addImported(imported.inspection, imported.photos, asCopy);
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                busy = false;
                if (!ok) {
                    fail("L'état des lieux n'a pas pu être enregistré (mémoire du téléphone pleine ?).");
                    return;
                }
                String done = "État des lieux importé" + (asCopy ? " (copie)" : "") + ".";
                if (imported.missingPhotos > 0) {
                    done += " " + Ui.plural(imported.missingPhotos, "photo absente", "photos absentes") + " du PDF.";
                }
                Ui.toast(this, done);
                openImported(imported.inspection);
            });
        }).start();
    }

    private void openImported(Inspection insp) {
        Intent detail = intentFor(InspectionActivity.class, insp.id);
        if (isExternal()) {
            // Reçu d'une autre application : on ouvre EDL sur l'accueil puis l'état des lieux importé.
            Intent home = new Intent(this, MainActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivities(new Intent[]{home, detail});
        } else {
            startActivity(detail);
        }
        finish();
    }

    private void fail(String message) {
        busy = false;
        status.setText("");
        new AlertDialog.Builder(this)
                .setTitle("Import impossible")
                .setMessage(message)
                .setPositiveButton("OK", (d, w) -> finish())
                .setOnCancelListener(d -> finish())
                .show();
    }
}
