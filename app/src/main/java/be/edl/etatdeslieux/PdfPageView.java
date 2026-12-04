package be.edl.etatdeslieux;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.SystemClock;
import android.util.LruCache;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.widget.OverScroller;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import be.edl.etatdeslieux.pdf.PdfDoc;

/**
 * Affichage du rapport PDF : pages les unes sous les autres, défilement, zoom (pincer ou double appui)
 * et liens internes (étiquettes « Photo N », résumé des pièces). Une fois le zoom stabilisé, la partie
 * visible est rendue à nouveau en haute définition pour rester nette.
 */
class PdfPageView extends View {

    /** Rendu des pages (fait par l'écran, sur un fil d'exécution unique). */
    interface PageRenderer {
        /** Page entière, {@code widthPx} pixels de large. */
        void renderPage(int page, int widthPx, Ui.Callback<Bitmap> done);

        /** Zone d'une page : {@code scale} pixels par point, zone commençant à (left, top) pixels du coin de la page. */
        void renderRegion(int page, float scale, int left, int top, int width, int height, Ui.Callback<Bitmap> done);
    }

    /** Zone rendue en haute définition pour le zoom courant. */
    private static final class Detail {
        final int page;
        final float zoom;
        final float left;
        final float top;
        final Bitmap bitmap;

        Detail(int page, float zoom, float left, float top, Bitmap bitmap) {
            this.page = page;
            this.zoom = zoom;
            this.left = left;
            this.top = top;
            this.bitmap = bitmap;
        }
    }

    private static final float MAX_ZOOM = 5f;
    private static final float DOUBLE_TAP_ZOOM = 2.5f;

    private final float pad;
    private final float gap;
    private int pageCount;
    private float pageWpt = 595.28f;
    private float pageHpt = 841.89f;
    private List<PdfDoc.Link> links = Collections.emptyList();
    private PageRenderer renderer;

    private float zoom = 1f;
    private float offX;
    private float offY;
    private int baseWidthPx;
    private int generation;

    private final int cacheBytes;
    private final LruCache<Integer, Bitmap> pages;
    private final Set<Integer> pending = new HashSet<>();
    private final List<Detail> details = new ArrayList<>();

    private final ScaleGestureDetector scaleDetector;
    private final GestureDetector gestureDetector;
    private final OverScroller scroller;
    private ValueAnimator zoomAnimator;

    private final Paint bitmapPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint pagePaint = new Paint();
    private final Paint borderPaint = new Paint();
    private final Paint indicatorPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint indicatorBackground = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private long indicatorUntil;

    private final Runnable detailTask = this::renderDetails;
    private final Runnable hideIndicator = this::invalidate;

    PdfPageView(Context context) {
        super(context);
        pad = Ui.dp(context, 12);
        gap = Ui.dp(context, 12);
        pagePaint.setColor(Ui.WHITE);
        borderPaint.setColor(Ui.BORDER);
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(Math.max(1, Ui.dp(context, 1)));
        indicatorPaint.setColor(Ui.WHITE);
        indicatorPaint.setTextSize(Ui.dp(context, 13));
        indicatorPaint.setTextAlign(Paint.Align.CENTER);
        indicatorBackground.setColor(0xB3111827);

        cacheBytes = (int) Math.min(Runtime.getRuntime().maxMemory() / 6, 48L * 1024 * 1024);
        pages = new LruCache<Integer, Bitmap>(cacheBytes) {
            @Override
            protected int sizeOf(Integer key, Bitmap value) {
                return value.getByteCount();
            }
        };
        scroller = new OverScroller(context);
        scaleDetector = new ScaleGestureDetector(context, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override
            public boolean onScaleBegin(ScaleGestureDetector detector) {
                stopAnimations();
                return true;
            }

            @Override
            public boolean onScale(ScaleGestureDetector detector) {
                zoomAround(zoom * detector.getScaleFactor(), detector.getFocusX(), detector.getFocusY());
                return true;
            }
        });
        gestureDetector = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDown(MotionEvent e) {
                stopAnimations();
                return true;
            }

            @Override
            public boolean onScroll(MotionEvent e1, MotionEvent e2, float distanceX, float distanceY) {
                if (scaleDetector.isInProgress()) return true;
                offX += distanceX;
                offY += distanceY;
                clampOffsets();
                showIndicator();
                invalidate();
                return true;
            }

            @Override
            public boolean onFling(MotionEvent e1, MotionEvent e2, float velocityX, float velocityY) {
                if (scaleDetector.isInProgress() || e2.getPointerCount() > 1) return true;
                scroller.fling(Math.round(offX), Math.round(offY), Math.round(-velocityX), Math.round(-velocityY),
                        0, Math.round(maxOffX()), 0, Math.round(maxOffY()));
                postInvalidateOnAnimation();
                return true;
            }

            @Override
            public boolean onDoubleTap(MotionEvent e) {
                animateZoom(zoom < 1.6f ? DOUBLE_TAP_ZOOM : 1f, e.getX(), e.getY());
                return true;
            }

            @Override
            public boolean onSingleTapConfirmed(MotionEvent e) {
                followLink(e.getX(), e.getY());
                return true;
            }
        });
    }

    /** Affiche un document de {@code count} pages (taille en points) avec ses liens internes. */
    void setDocument(int count, float pageWidthPt, float pageHeightPt, List<PdfDoc.Link> documentLinks,
                     PageRenderer pageRenderer) {
        pageCount = count;
        if (pageWidthPt > 0 && pageHeightPt > 0) {
            pageWpt = pageWidthPt;
            pageHpt = pageHeightPt;
        }
        links = documentLinks == null ? Collections.<PdfDoc.Link>emptyList() : documentLinks;
        renderer = pageRenderer;
        updateBaseWidthPx();
        zoom = 1f;
        offX = 0f;
        offY = 0f;
        pages.evictAll();
        pending.clear();
        details.clear();
        generation++;
        showIndicator();
        invalidate();
        scheduleDetails();
    }

    // ---------------------------------------------------------------- Géométrie

    /** Largeur d'une page à l'échelle 1 (ajustée à la largeur de l'écran). */
    private float baseWidth() {
        return Math.max(1f, getWidth() - 2 * pad);
    }

    /** Pixels par point PDF à l'échelle 1. */
    private float baseScale() {
        return baseWidth() / pageWpt;
    }

    private float pageHeight1() {
        return pageHpt * baseScale();
    }

    private float pageTop1(int page) {
        return pad + page * (pageHeight1() + gap);
    }

    private float contentHeight1() {
        return 2 * pad + pageCount * pageHeight1() + Math.max(0, pageCount - 1) * gap;
    }

    /** Largeur de rendu des pages entières : celle de l'écran, mais au moins trois pages doivent tenir en mémoire. */
    private void updateBaseWidthPx() {
        if (getWidth() == 0) return;
        int w = Math.max(200, Math.min(1400, Math.round(baseWidth())));
        int fit = (int) Math.sqrt(cacheBytes / (3f * 4f * (pageHpt / pageWpt)));
        baseWidthPx = Math.max(120, Math.min(w, fit));
    }

    private float maxOffX() {
        return Math.max(0f, getWidth() * zoom - getWidth());
    }

    private float maxOffY() {
        return Math.max(0f, contentHeight1() * zoom - getHeight());
    }

    private void clampOffsets() {
        offX = Math.max(0f, Math.min(offX, maxOffX()));
        offY = Math.max(0f, Math.min(offY, maxOffY()));
    }

    /** Page au centre de l'écran. */
    private int currentPage() {
        if (pageCount == 0) return 0;
        int k = (int) (((offY + getHeight() / 2f) / zoom - pad) / (pageHeight1() + gap));
        return Math.max(0, Math.min(pageCount - 1, k));
    }

    // ------------------------------------------------------------------- Dessin

    @Override
    protected void onDraw(Canvas canvas) {
        canvas.drawColor(Ui.BG);
        if (pageCount == 0 || getWidth() == 0 || renderer == null) return;
        float pw = baseWidth() * zoom;
        float ph = pageHeight1() * zoom;
        float left = pad * zoom - offX;
        int first = Math.max(0, (int) ((offY / zoom - pad) / (pageHeight1() + gap)));
        for (int k = first; k < pageCount; k++) {
            float top = pageTop1(k) * zoom - offY;
            if (top > getHeight()) break;
            if (top + ph < 0) continue;
            rect.set(left, top, left + pw, top + ph);
            canvas.drawRect(rect, pagePaint);
            Bitmap b = pages.get(k);
            if (b != null) {
                canvas.drawBitmap(b, null, rect, bitmapPaint);
            } else {
                requestPage(k);
            }
            for (Detail d : details) {
                if (d.page == k && d.zoom == zoom) canvas.drawBitmap(d.bitmap, d.left - offX, d.top - offY, bitmapPaint);
            }
            canvas.drawRect(rect, borderPaint);
        }
        if (SystemClock.uptimeMillis() < indicatorUntil) {
            String label = (currentPage() + 1) + " / " + pageCount;
            float w = indicatorPaint.measureText(label) + Ui.dp(getContext(), 24);
            float h = Ui.dp(getContext(), 30);
            float cx = getWidth() / 2f;
            float by = getHeight() - Ui.dp(getContext(), 20);
            rect.set(cx - w / 2f, by - h, cx + w / 2f, by);
            canvas.drawRoundRect(rect, h / 2f, h / 2f, indicatorBackground);
            canvas.drawText(label, cx, by - h / 2f + indicatorPaint.getTextSize() / 3f, indicatorPaint);
        }
    }

    private void requestPage(final int page) {
        if (pending.contains(page) || baseWidthPx <= 0) return;
        pending.add(page);
        final int width = baseWidthPx;
        renderer.renderPage(page, width, bitmap -> {
            pending.remove(page);
            if (bitmap == null || bitmap.getWidth() != baseWidthPx) return;
            pages.put(page, bitmap);
            invalidate();
        });
    }

    /** Rend en haute définition la partie visible des pages (après un zoom). */
    private void renderDetails() {
        final int gen = ++generation;
        // Inutile tant que les pages entières en cache sont assez nettes pour l'agrandissement courant.
        if (renderer == null || pageCount == 0 || getWidth() == 0 || baseWidth() * zoom <= baseWidthPx * 1.05f) {
            details.clear();
            invalidate();
            return;
        }
        float scale = baseScale() * zoom;
        float pw = baseWidth() * zoom;
        float ph = pageHeight1() * zoom;
        float left = pad * zoom - offX;
        for (int k = 0; k < pageCount; k++) {
            float top = pageTop1(k) * zoom - offY;
            if (top > getHeight() || top + ph < 0) continue;
            int x0 = (int) Math.max(0f, left);
            int y0 = (int) Math.max(0f, top);
            int x1 = (int) Math.min(getWidth(), left + pw);
            int y1 = (int) Math.min(getHeight(), top + ph);
            if (x1 - x0 < 2 || y1 - y0 < 2) continue;
            final int page = k;
            final float z = zoom;
            final float contentLeft = x0 + offX;
            final float contentTop = y0 + offY;
            renderer.renderRegion(page, scale, Math.round(x0 - left), Math.round(y0 - top), x1 - x0, y1 - y0,
                    bitmap -> {
                        if (bitmap == null || gen != generation || z != zoom) return;
                        // L'ancienne zone nette reste affichée jusqu'à l'arrivée de la nouvelle ;
                        // celles qui ne sont plus à l'écran sont libérées.
                        for (int i = details.size() - 1; i >= 0; i--) {
                            Detail d = details.get(i);
                            if (d.page == page || d.zoom != zoom || !onScreen(d)) details.remove(i);
                        }
                        details.add(new Detail(page, z, contentLeft, contentTop, bitmap));
                        invalidate();
                    });
        }
    }

    private boolean onScreen(Detail d) {
        float x = d.left - offX;
        float y = d.top - offY;
        return x < getWidth() && x + d.bitmap.getWidth() > 0 && y < getHeight() && y + d.bitmap.getHeight() > 0;
    }

    private void scheduleDetails() {
        removeCallbacks(detailTask);
        postDelayed(detailTask, 180);
    }

    private void showIndicator() {
        indicatorUntil = SystemClock.uptimeMillis() + 1300;
        removeCallbacks(hideIndicator);
        postDelayed(hideIndicator, 1350);
    }

    // ----------------------------------------------------------------- Gestes

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        scaleDetector.onTouchEvent(event);
        gestureDetector.onTouchEvent(event);
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) scheduleDetails();
        return true;
    }

    @Override
    public void computeScroll() {
        if (scroller.computeScrollOffset()) {
            offX = scroller.getCurrX();
            offY = scroller.getCurrY();
            clampOffsets();
            showIndicator();
            postInvalidateOnAnimation();
            if (scroller.isFinished()) scheduleDetails();
        }
    }

    /** Change le zoom en gardant fixe le point (fx, fy) de l'écran. */
    private void zoomAround(float newZoom, float fx, float fy) {
        float z = Math.max(1f, Math.min(MAX_ZOOM, newZoom));
        if (z == zoom) return;
        float cx = (fx + offX) / zoom;
        float cy = (fy + offY) / zoom;
        zoom = z;
        offX = cx * z - fx;
        offY = cy * z - fy;
        clampOffsets();
        generation++;
        details.clear();
        showIndicator();
        invalidate();
    }

    private void animateZoom(float target, final float fx, final float fy) {
        stopAnimations();
        zoomAnimator = ValueAnimator.ofFloat(zoom, target);
        zoomAnimator.setDuration(220);
        zoomAnimator.addUpdateListener(animation -> zoomAround((Float) animation.getAnimatedValue(), fx, fy));
        zoomAnimator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                scheduleDetails();
            }
        });
        zoomAnimator.start();
    }

    private void stopAnimations() {
        if (!scroller.isFinished()) scroller.forceFinished(true);
        if (zoomAnimator != null) {
            zoomAnimator.cancel();
            zoomAnimator = null;
        }
    }

    /** Suit le lien interne touché (étiquette photo, photo, ligne du résumé des pièces). */
    private void followLink(float x, float y) {
        if (pageCount == 0) return;
        float scale = baseScale() * zoom;
        float left = pad * zoom - offX;
        float slop = Ui.dp(getContext(), 6);
        for (PdfDoc.Link l : links) {
            float top = pageTop1(l.page) * zoom - offY;
            float lx = left + l.x * scale;
            float ly = top + l.y * scale;
            if (x >= lx - slop && x <= lx + l.w * scale + slop && y >= ly - slop && y <= ly + l.h * scale + slop) {
                stopAnimations();
                offY = pageTop1(l.targetPage) * zoom + l.targetY * scale;
                clampOffsets();
                generation++;
                details.clear();
                showIndicator();
                invalidate();
                scheduleDetails();
                return;
            }
        }
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (oldw > 0 && w != oldw) {
            float ratio = w / (float) oldw;
            offX *= ratio;
            offY *= ratio;
        }
        updateBaseWidthPx();
        pages.evictAll();
        pending.clear();
        details.clear();
        generation++;
        clampOffsets();
        invalidate();
        if (renderer != null) scheduleDetails();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        removeCallbacks(detailTask);
        removeCallbacks(hideIndicator);
        stopAnimations();
    }
}
