package be.edl.etatdeslieux;

import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.ParcelFileDescriptor;
import android.print.PageRange;
import android.print.PrintAttributes;
import android.print.PrintDocumentAdapter;
import android.print.PrintDocumentInfo;
import android.print.PrintManager;
import android.view.Gravity;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;

import be.edl.etatdeslieux.model.Inspection;
import be.edl.etatdeslieux.pdf.PdfDoc;
import be.edl.etatdeslieux.pdf.ReportBuilder;

/**
 * Génère le PDF et l'affiche (défilement, zoom en pinçant ou par double appui, liens internes),
 * puis permet de l'imprimer, le partager ou l'enregistrer.
 */
public class PdfActivity extends BaseActivity implements PdfPageView.PageRenderer {

    private static final int REQ_SAVE = 8101;
    private static final int MENU_OPEN = 1;

    private Inspection insp;
    private File pdfFile;
    private int pageCount;
    private List<PdfDoc.Link> links;

    private LinearLayout statusBox;
    private TextView status;
    private PdfPageView pdfView;
    private LinearLayout actions;

    /** Toutes les opérations PdfRenderer passent par ce fil unique (PdfRenderer n'est pas multi-fil). */
    private final ExecutorService renderer = Executors.newSingleThreadExecutor();
    private ParcelFileDescriptor pfd;
    private PdfRenderer pdfRenderer;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        insp = repo().get(getIntent().getStringExtra(EXTRA_INSPECTION));
        if (insp == null) {
            finish();
            return;
        }
        setupActionBar("Rapport PDF", insp.displayTitle(), true);

        LinearLayout root = Ui.vertical(this);
        root.setBackgroundColor(Ui.BG);

        statusBox = Ui.vertical(this);
        statusBox.setGravity(Gravity.CENTER);
        ProgressBar bar = new ProgressBar(this);
        statusBox.addView(bar, new LinearLayout.LayoutParams(dp(48), dp(48)));
        status = Ui.body(this, "Génération du PDF…");
        status.setGravity(Gravity.CENTER);
        status.setPadding(dp(24), dp(16), dp(24), 0);
        statusBox.addView(status);
        root.addView(statusBox, new LinearLayout.LayoutParams(Ui.MATCH, 0, 1f));

        pdfView = new PdfPageView(this);
        pdfView.setVisibility(View.GONE);
        root.addView(pdfView, new LinearLayout.LayoutParams(Ui.MATCH, 0, 1f));

        actions = Ui.horizontal(this);
        actions.setBackgroundColor(Ui.WHITE);
        actions.setPadding(dp(12), dp(10), dp(12), dp(10));
        actions.setElevation(dp(8));
        Button print = Ui.button(this, "Imprimer", true, R.drawable.ic_print);
        print.setOnClickListener(v -> print());
        Button share = Ui.button(this, "Partager", false, R.drawable.ic_share);
        share.setOnClickListener(v -> share());
        Button save = Ui.button(this, "Enregistrer", false, R.drawable.ic_save);
        save.setOnClickListener(v -> save());
        actions.addView(print, Ui.weight(1f));
        actions.addView(Ui.hspace(this, 8));
        actions.addView(share, Ui.weight(1f));
        actions.addView(Ui.hspace(this, 8));
        actions.addView(save, Ui.weight(1f));
        actions.setVisibility(View.GONE);
        root.addView(actions, Ui.matchWrap());

        setContentView(root);
        generate();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        try {
            renderer.execute(this::closeRenderer);
        } catch (RejectedExecutionException ignored) {
            // déjà arrêté
        }
        renderer.shutdown();
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        menu.add(0, MENU_OPEN, 0, "Ouvrir avec une autre application").setIcon(R.drawable.ic_open)
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == MENU_OPEN) {
            openWith();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    // -------------------------------------------------------------- Génération

    private void generate() {
        final Context app = getApplicationContext();
        final ReportBuilder.Options options = Prefs.reportOptions(this, insp);
        final File dir = new File(getCacheDir(), "pdf/" + insp.id);
        new Thread(() -> {
            try {
                MainActivity.deleteRecursive(dir);
                //noinspection ResultOfMethodCallIgnored
                dir.mkdirs();
                File f = new File(dir, ReportBuilder.suggestedFileName(insp));
                List<PdfDoc.Link> result;
                OutputStream out = new FileOutputStream(f);
                try {
                    result = ReportBuilder.write(insp, options,
                            name -> Photos.pdfVersion(app, repo().photoFile(insp.id, name)),
                            (done, total) -> runOnUiThread(() ->
                                    status.setText("Préparation des photos : " + done + " / " + total)),
                            out);
                } finally {
                    out.close();
                }
                final List<PdfDoc.Link> documentLinks = result;
                runOnUiThread(() -> onGenerated(f, documentLinks));
            } catch (IOException | RuntimeException | OutOfMemoryError e) {
                runOnUiThread(() -> {
                    status.setText("Le PDF n'a pas pu être généré.\n" + e.getMessage());
                    Ui.toast(this, "Erreur lors de la génération du PDF.");
                });
            }
        }).start();
    }

    private void onGenerated(final File f, List<PdfDoc.Link> documentLinks) {
        if (isFinishing() || isDestroyed()) return;
        pdfFile = f;
        links = documentLinks;
        status.setText("Ouverture de l'aperçu…");
        submit(() -> {
            int count = 0;
            float w = 0f;
            float h = 0f;
            try {
                pfd = ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
                pdfRenderer = new PdfRenderer(pfd);
                count = pdfRenderer.getPageCount();
                if (count > 0) {
                    PdfRenderer.Page page = pdfRenderer.openPage(0);
                    w = page.getWidth();
                    h = page.getHeight();
                    page.close();
                }
            } catch (IOException | RuntimeException e) {
                closeRenderer();
                count = 0;
            }
            final int n = count;
            final float pw = w;
            final float ph = h;
            runOnUiThread(() -> showPages(n, pw, ph));
        });
    }

    private void showPages(int count, float pageWidthPt, float pageHeightPt) {
        if (isFinishing() || isDestroyed()) return;
        pageCount = count;
        actions.setVisibility(View.VISIBLE);
        if (count == 0) {
            status.setText("Le PDF est prêt (" + pdfFile.length() / 1024 + " Ko), mais l'aperçu n'est pas disponible "
                    + "sur ce téléphone. Utilisez « Partager » ou « Enregistrer ».");
            statusBox.getChildAt(0).setVisibility(View.GONE);
            return;
        }
        statusBox.setVisibility(View.GONE);
        pdfView.setVisibility(View.VISIBLE);
        pdfView.setDocument(count, pageWidthPt, pageHeightPt, links, this);
        setupActionBar("Rapport PDF", Ui.plural(count, "page", "pages") + " · " + pdfFile.length() / 1024 + " Ko", true);
    }

    // ------------------------------------------------------- Rendu des pages

    private void submit(Runnable task) {
        try {
            if (!renderer.isShutdown()) renderer.execute(task);
        } catch (RejectedExecutionException ignored) {
            // écran fermé
        }
    }

    @Override
    public void renderPage(final int page, final int widthPx, final Ui.Callback<Bitmap> done) {
        submit(() -> {
            Bitmap b = null;
            try {
                if (pdfRenderer != null) {
                    PdfRenderer.Page p = pdfRenderer.openPage(page);
                    try {
                        int h = Math.round(widthPx * (float) p.getHeight() / p.getWidth());
                        b = Bitmap.createBitmap(widthPx, h, Bitmap.Config.ARGB_8888);
                        b.eraseColor(Ui.WHITE);
                        p.render(b, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                    } finally {
                        p.close();
                    }
                }
            } catch (RuntimeException | OutOfMemoryError e) {
                b = null;
            }
            final Bitmap result = b;
            runOnUiThread(() -> {
                if (!isDestroyed()) done.run(result);
            });
        });
    }

    @Override
    public void renderRegion(final int page, final float scale, final int left, final int top, final int width,
                             final int height, final Ui.Callback<Bitmap> done) {
        submit(() -> {
            Bitmap b = null;
            try {
                if (pdfRenderer != null) {
                    PdfRenderer.Page p = pdfRenderer.openPage(page);
                    try {
                        b = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
                        b.eraseColor(Ui.WHITE);
                        Matrix m = new Matrix();
                        m.postScale(scale, scale);
                        m.postTranslate(-left, -top);
                        p.render(b, null, m, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                    } finally {
                        p.close();
                    }
                }
            } catch (RuntimeException | OutOfMemoryError e) {
                b = null;
            }
            final Bitmap result = b;
            runOnUiThread(() -> {
                if (!isDestroyed()) done.run(result);
            });
        });
    }

    private void closeRenderer() {
        try {
            if (pdfRenderer != null) pdfRenderer.close();
        } catch (RuntimeException ignored) {
            // déjà fermé
        }
        pdfRenderer = null;
        Photos.closeQuietly(pfd);
        pfd = null;
    }

    // ------------------------------------------------------------------ Actions

    private boolean ready() {
        if (pdfFile == null || !pdfFile.exists()) {
            Ui.toast(this, "Le PDF n'est pas encore prêt.");
            return false;
        }
        return true;
    }

    private void share() {
        if (!ready()) return;
        Uri uri = ShareProvider.uriFor(this, pdfFile);
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("application/pdf");
        send.putExtra(Intent.EXTRA_STREAM, uri);
        send.putExtra(Intent.EXTRA_SUBJECT, insp.titleLabel() + " – " + insp.displayTitle());
        send.setClipData(ClipData.newRawUri(pdfFile.getName(), uri));
        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            startActivity(Intent.createChooser(send, "Partager le PDF"));
        } catch (ActivityNotFoundException e) {
            Ui.toast(this, "Aucune application ne permet de partager le PDF.");
        }
    }

    private void openWith() {
        if (!ready()) return;
        Uri uri = ShareProvider.uriFor(this, pdfFile);
        Intent view = new Intent(Intent.ACTION_VIEW);
        view.setDataAndType(uri, "application/pdf");
        view.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            startActivity(view);
        } catch (ActivityNotFoundException e) {
            Ui.toast(this, "Aucune application de lecture de PDF n'est installée. Utilisez « Partager ».");
        }
    }

    private void save() {
        if (!ready()) return;
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("application/pdf");
        i.putExtra(Intent.EXTRA_TITLE, pdfFile.getName());
        try {
            startActivityForResult(i, REQ_SAVE);
        } catch (ActivityNotFoundException e) {
            Ui.toast(this, "Enregistrement impossible sur ce téléphone. Utilisez « Partager ».");
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_SAVE || resultCode != RESULT_OK || data == null || data.getData() == null) return;
        final Uri target = data.getData();
        final File source = pdfFile;
        new Thread(() -> {
            boolean ok = false;
            InputStream in = null;
            OutputStream out = null;
            try {
                in = new FileInputStream(source);
                out = getContentResolver().openOutputStream(target);
                if (out != null) {
                    Photos.copy(in, out);
                    ok = true;
                }
            } catch (IOException | RuntimeException e) {
                ok = false;
            } finally {
                Photos.closeQuietly(in);
                Photos.closeQuietly(out);
            }
            final boolean success = ok;
            runOnUiThread(() -> Ui.toast(this, success ? "PDF enregistré." : "L'enregistrement a échoué."));
        }).start();
    }

    private void print() {
        if (!ready()) return;
        PrintManager pm = (PrintManager) getSystemService(Context.PRINT_SERVICE);
        if (pm == null) {
            Ui.toast(this, "L'impression n'est pas disponible sur ce téléphone.");
            return;
        }
        final File f = pdfFile;
        final String name = f.getName();
        final int count = pageCount;
        pm.print(name, new PrintDocumentAdapter() {
            @Override
            public void onLayout(PrintAttributes oldAttributes, PrintAttributes newAttributes,
                                 CancellationSignal cancellationSignal,
                                 PrintDocumentAdapter.LayoutResultCallback callback, Bundle extras) {
                if (cancellationSignal.isCanceled()) {
                    callback.onLayoutCancelled();
                    return;
                }
                PrintDocumentInfo info = new PrintDocumentInfo.Builder(name)
                        .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                        .setPageCount(count > 0 ? count : PrintDocumentInfo.PAGE_COUNT_UNKNOWN)
                        .build();
                callback.onLayoutFinished(info, true);
            }

            @Override
            public void onWrite(PageRange[] pageRanges, ParcelFileDescriptor destination,
                                CancellationSignal cancellationSignal,
                                PrintDocumentAdapter.WriteResultCallback callback) {
                InputStream in = null;
                OutputStream out = null;
                try {
                    in = new FileInputStream(f);
                    out = new FileOutputStream(destination.getFileDescriptor());
                    Photos.copy(in, out);
                    callback.onWriteFinished(new PageRange[]{PageRange.ALL_PAGES});
                } catch (IOException e) {
                    callback.onWriteFailed(e.getMessage());
                } finally {
                    Photos.closeQuietly(in);
                    Photos.closeQuietly(out);
                }
            }
        }, null);
    }
}
