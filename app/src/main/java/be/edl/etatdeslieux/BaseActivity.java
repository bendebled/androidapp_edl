package be.edl.etatdeslieux;

import android.app.ActionBar;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.view.MenuItem;
import android.widget.TextView;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import be.edl.etatdeslieux.store.Repository;

/** Base commune des écrans : barre d'action, accès aux données, prise et import de photos. */
public abstract class BaseActivity extends Activity {

    static final String EXTRA_INSPECTION = "be.edl.etatdeslieux.INSPECTION";
    static final String EXTRA_ROOM = "be.edl.etatdeslieux.ROOM";
    static final String EXTRA_ELEMENT = "be.edl.etatdeslieux.ELEMENT";
    static final String EXTRA_METER = "be.edl.etatdeslieux.METER";
    static final String EXTRA_KEY = "be.edl.etatdeslieux.KEY";
    static final String EXTRA_PHOTO = "be.edl.etatdeslieux.PHOTO";
    static final String EXTRA_NEW = "be.edl.etatdeslieux.NEW";

    private static final int REQ_CAMERA = 7001;
    private static final int REQ_GALLERY = 7002;
    private static final int REQ_MEDIA_PERMISSION = 7003;
    private static final String STATE_CAPTURE = "pendingCapture";
    private static final String STATE_WIDE = "wideState";
    private static final String STATE_WIDE_SINCE = "wideSince";

    // Photos grand angle : on ouvre l'appareil photo complet du téléphone, puis on récupère les nouvelles photos.
    private static final int WIDE_NONE = 0;
    private static final int WIDE_LAUNCH = 1;
    private static final int WIDE_WAITING = 2;

    /** Fichier où l'appareil photo doit enregistrer la prise de vue en cours. */
    private String pendingCapture;
    private int wideState = WIDE_NONE;
    private long wideSince;
    private final Handler handler = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState != null) {
            pendingCapture = savedInstanceState.getString(STATE_CAPTURE);
            wideState = savedInstanceState.getInt(STATE_WIDE, WIDE_NONE);
            wideSince = savedInstanceState.getLong(STATE_WIDE_SINCE, 0L);
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (pendingCapture != null) outState.putString(STATE_CAPTURE, pendingCapture);
        outState.putInt(STATE_WIDE, wideState);
        outState.putLong(STATE_WIDE_SINCE, wideSince);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (wideState == WIDE_LAUNCH) {
            // Retour de la demande d'autorisation d'accès aux photos : on ouvre l'appareil photo.
            wideState = WIDE_NONE;
            handler.post(this::launchCameraApp);
        } else if (wideState == WIDE_WAITING) {
            // Retour de l'appareil photo : on laisse un instant pour l'enregistrement des photos.
            wideState = WIDE_NONE;
            final long since = wideSince;
            handler.postDelayed(() -> collectNewPhotos(since, true), 800);
        }
    }

    Repository repo() {
        return Repository.get(getApplicationContext().getFilesDir());
    }

    int dp(float v) {
        return Ui.dp(this, v);
    }

    void setupActionBar(CharSequence title, CharSequence subtitle, boolean up) {
        ActionBar ab = getActionBar();
        if (ab == null) return;
        ab.setTitle(title);
        ab.setSubtitle(subtitle);
        ab.setDisplayHomeAsUpEnabled(up);
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    // ------------------------------------------------------------------ Photos

    /** Identifiant de l'état des lieux auquel les photos importées appartiennent (écrans avec photos). */
    String photoInspectionId() {
        return null;
    }

    /** Appelé (sur le fil principal) avec les noms des photos importées. */
    void onPhotosImported(List<String> names) {
    }

    void takePhoto() {
        File dir = new File(getCacheDir(), "capture");
        //noinspection ResultOfMethodCallIgnored
        dir.mkdirs();
        File target = new File(dir, "capture_" + System.currentTimeMillis() + ".jpg");
        Uri uri = ShareProvider.uriFor(this, target);
        Intent i = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
        i.putExtra(MediaStore.EXTRA_OUTPUT, uri);
        i.setClipData(ClipData.newRawUri("photo", uri));
        i.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
        pendingCapture = target.getAbsolutePath();
        try {
            startActivityForResult(i, REQ_CAMERA);
        } catch (ActivityNotFoundException | SecurityException e) {
            pendingCapture = null;
            Ui.toast(this, "Aucune application d'appareil photo n'a été trouvée.");
        }
    }

    /**
     * Photos grand angle : l'appareil photo du téléphone est ouvert en mode normal (tous les objectifs,
     * dont le 0.6×). Au retour, les photos prises entre-temps sont ajoutées automatiquement.
     */
    void takeWideAnglePhotos() {
        if (Prefs.wideAngleHintShown(this)) {
            startWideAngle();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("Photos grand angle")
                .setMessage("L'appareil photo du téléphone va s'ouvrir normalement, avec tous ses objectifs "
                        + "(dont le grand angle 0.6×).\n\nPrenez une ou plusieurs photos, puis revenez dans EDL : "
                        + "elles seront ajoutées automatiquement. Elles restent aussi dans la galerie du téléphone.")
                .setPositiveButton("Ouvrir l'appareil photo", (dialog, which) -> {
                    Prefs.setWideAngleHintShown(this);
                    startWideAngle();
                })
                .setNegativeButton("Annuler", null)
                .show();
    }

    private void startWideAngle() {
        if (!hasMediaPermission() && !Prefs.mediaPermissionAsked(this)) {
            // Autorisation demandée une seule fois ; sans elle, on ouvrira la galerie au retour.
            // L'appareil photo s'ouvre dans onResume, une fois la demande d'autorisation fermée.
            Prefs.setMediaPermissionAsked(this);
            wideState = WIDE_LAUNCH;
            requestPermissions(new String[]{mediaPermission()}, REQ_MEDIA_PERMISSION);
            return;
        }
        launchCameraApp();
    }

    private void launchCameraApp() {
        if (isFinishing() || isDestroyed()) return;
        wideSince = System.currentTimeMillis();
        wideState = WIDE_WAITING;
        try {
            startActivity(new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA));
        } catch (ActivityNotFoundException | SecurityException e) {
            wideState = WIDE_NONE;
            Ui.toast(this, "Impossible d'ouvrir l'appareil photo du téléphone.");
        }
    }

    private void collectNewPhotos(final long since, final boolean retry) {
        if (isFinishing() || isDestroyed()) return;
        if (!hasMediaPermission()) {
            Ui.toast(this, "Choisissez les photos que vous venez de prendre.");
            pickPhotos();
            return;
        }
        List<Photos.Source> found = Photos.recentImages(getContentResolver(), since - 3000);
        if (found.isEmpty()) {
            if (retry) {
                handler.postDelayed(() -> collectNewPhotos(since, false), 1500);
            } else {
                Ui.toast(this, "Aucune nouvelle photo trouvée.");
            }
            return;
        }
        importInBackground(found, null);
    }

    private boolean hasMediaPermission() {
        return checkSelfPermission(mediaPermission()) == PackageManager.PERMISSION_GRANTED;
    }

    private static String mediaPermission() {
        return Build.VERSION.SDK_INT >= 33 ? "android.permission.READ_MEDIA_IMAGES"
                : "android.permission.READ_EXTERNAL_STORAGE";
    }

    void pickPhotos() {
        Intent i = new Intent(Intent.ACTION_GET_CONTENT);
        i.setType("image/*");
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        try {
            startActivityForResult(i, REQ_GALLERY);
        } catch (ActivityNotFoundException e) {
            Ui.toast(this, "Aucune application ne permet de choisir des photos.");
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_CAMERA) {
            String path = pendingCapture;
            pendingCapture = null;
            if (path == null) return;
            File f = new File(path);
            if (resultCode != RESULT_OK || !f.exists() || f.length() == 0) {
                //noinspection ResultOfMethodCallIgnored
                f.delete();
                return;
            }
            importInBackground(Collections.singletonList(Photos.fromFile(f)), f);
        } else if (requestCode == REQ_GALLERY && resultCode == RESULT_OK && data != null) {
            List<Photos.Source> sources = new ArrayList<>();
            ClipData clip = data.getClipData();
            if (clip != null) {
                for (int k = 0; k < clip.getItemCount(); k++) {
                    Uri u = clip.getItemAt(k).getUri();
                    if (u != null) sources.add(Photos.fromUri(getContentResolver(), u));
                }
            } else if (data.getData() != null) {
                sources.add(Photos.fromUri(getContentResolver(), data.getData()));
            }
            if (!sources.isEmpty()) importInBackground(sources, null);
        }
    }

    private void importInBackground(final List<Photos.Source> sources, final File tempToDelete) {
        final String inspectionId = photoInspectionId();
        if (inspectionId == null) return;
        final TextView[] message = new TextView[1];
        final AlertDialog dialog = Ui.progress(this,
                sources.size() > 1 ? "Import des photos…" : "Enregistrement de la photo…", message);
        final Repository repo = repo();
        new Thread(() -> {
            final List<String> names = new ArrayList<>();
            int done = 0;
            for (Photos.Source s : sources) {
                String name = Repository.newPhotoName();
                if (Photos.importImage(s, repo.photoFile(inspectionId, name))) names.add(name);
                done++;
                final int n = done;
                if (sources.size() > 1) {
                    runOnUiThread(() -> message[0].setText("Import des photos… " + n + " / " + sources.size()));
                }
            }
            //noinspection ResultOfMethodCallIgnored
            if (tempToDelete != null) tempToDelete.delete();
            runOnUiThread(() -> {
                Ui.dismiss(dialog);
                if (names.size() < sources.size()) {
                    Ui.toast(this, names.isEmpty() ? "La photo n'a pas pu être importée."
                            : "Certaines photos n'ont pas pu être importées.");
                }
                if (!names.isEmpty()) onPhotosImported(names);
            });
        }).start();
    }

    /** Ouvre un écran en lui passant l'état des lieux (et éventuellement une pièce, un élément…). */
    Intent intentFor(Class<?> screen, String inspectionId) {
        return new Intent(this, screen).putExtra(EXTRA_INSPECTION, inspectionId);
    }
}
