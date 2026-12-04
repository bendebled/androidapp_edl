package be.edl.etatdeslieux;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Handler;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;

/** Affichage plein écran d'une série de photos : on glisse le doigt pour passer à la suivante ou à la précédente. */
class PhotoPagerView extends View {

    interface Listener {
        /** La photo affichée a changé. */
        void onPageChanged(int index);

        /** Appui simple sur la photo. */
        void onTap();
    }

    private final List<File> files = new ArrayList<>();
    private int index;
    /** Photo affichée, lue par le fil de chargement pour ignorer les photos devenues inutiles. */
    private volatile int shownIndex;
    /** Change à chaque modification d'un fichier (rotation) pour forcer un nouveau décodage. */
    private int version;

    /** Décalage horizontal en cours (doigt ou animation), en pixels. */
    private float dragX;
    private float downX;
    private float downY;
    private float lastX;
    private int activePointer = -1;
    private boolean dragging;
    private boolean moved;
    private VelocityTracker velocity;
    private ValueAnimator animator;
    private Listener listener;

    private final int touchSlop;
    private final int minFling;
    private final float gap;
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final RectF rect = new RectF();
    /** Photos décodées : seulement la photo affichée et ses deux voisines. */
    private final Map<String, Bitmap> loaded = new HashMap<>();
    private final Set<String> loading = new HashSet<>();
    private final ExecutorService loader = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());

    PhotoPagerView(Context context) {
        super(context);
        ViewConfiguration vc = ViewConfiguration.get(context);
        touchSlop = vc.getScaledTouchSlop();
        minFling = vc.getScaledMinimumFlingVelocity();
        gap = Ui.dp(context, 16);
    }

    void setListener(Listener l) {
        listener = l;
    }

    void setFiles(List<File> list, int start) {
        if (animator != null) animator.cancel();
        files.clear();
        files.addAll(list);
        dragX = 0f;
        setIndex(files.isEmpty() ? 0 : Math.max(0, Math.min(start, files.size() - 1)));
    }

    int index() {
        return index;
    }

    /** À appeler quand le fichier d'une photo a changé (rotation). */
    void refresh() {
        version++;
        trim();
        invalidate();
    }

    private void setIndex(int i) {
        index = i;
        shownIndex = i;
        trim();
        invalidate();
        if (listener != null) listener.onPageChanged(index);
    }

    // ------------------------------------------------------------------- Photos

    private String key(int i) {
        return files.get(i).getAbsolutePath() + "#" + version;
    }

    private boolean wanted(String key) {
        for (int i = index - 1; i <= index + 1; i++) {
            if (i >= 0 && i < files.size() && key(i).equals(key)) return true;
        }
        return false;
    }

    /** Libère les photos qui ne sont plus la photo affichée ou une voisine. */
    private void trim() {
        List<String> drop = new ArrayList<>();
        for (String k : loaded.keySet()) {
            if (!wanted(k)) drop.add(k);
        }
        for (String k : drop) loaded.remove(k);
    }

    /** Photo décodée à la taille de l'écran ; null pendant son chargement (en arrière-plan). */
    private Bitmap bitmap(final int i) {
        final String key = key(i);
        Bitmap b = loaded.get(key);
        if (b == null && !loader.isShutdown() && loading.add(key)) {
            final File f = files.get(i);
            final int size = Math.max(320, Math.max(getWidth(), getHeight()) / 2);
            try {
                loader.execute(() -> {
                    final Bitmap decoded = Math.abs(i - shownIndex) <= 1 ? Photos.decodeSampled(f, size) : null;
                    main.post(() -> {
                        loading.remove(key);
                        if (decoded != null && wanted(key)) {
                            loaded.put(key, decoded);
                            invalidate();
                        }
                    });
                });
            } catch (RejectedExecutionException e) {
                loading.remove(key);
            }
        }
        return b;
    }

    // ------------------------------------------------------------------- Dessin

    @Override
    protected void onDraw(Canvas canvas) {
        canvas.drawColor(0xFF111111);
        if (files.isEmpty() || getWidth() == 0) return;
        float page = getWidth() + gap;
        drawPhoto(canvas, index, dragX);
        if (dragX < 0 && index + 1 < files.size()) drawPhoto(canvas, index + 1, dragX + page);
        if (dragX > 0 && index > 0) drawPhoto(canvas, index - 1, dragX - page);
        // Préchargement des voisines pour un passage immédiat.
        if (index + 1 < files.size()) bitmap(index + 1);
        if (index > 0) bitmap(index - 1);
    }

    private void drawPhoto(Canvas canvas, int i, float offset) {
        Bitmap b = bitmap(i);
        if (b == null) return;
        float scale = Math.min(getWidth() / (float) b.getWidth(), getHeight() / (float) b.getHeight());
        float w = b.getWidth() * scale;
        float h = b.getHeight() * scale;
        float left = offset + (getWidth() - w) / 2f;
        float top = (getHeight() - h) / 2f;
        rect.set(left, top, left + w, top + h);
        canvas.drawBitmap(b, null, rect, paint);
    }

    // ----------------------------------------------------------------- Gestes

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (velocity == null) velocity = VelocityTracker.obtain();
        velocity.addMovement(e);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (animator != null) animator.cancel();
                activePointer = e.getPointerId(0);
                downX = e.getX();
                downY = e.getY();
                lastX = downX;
                dragging = false;
                moved = false;
                return true;
            case MotionEvent.ACTION_POINTER_DOWN:
                moved = true;
                return true;
            case MotionEvent.ACTION_POINTER_UP: {
                int up = e.getActionIndex();
                if (e.getPointerId(up) == activePointer) {
                    int other = up == 0 ? 1 : 0;
                    activePointer = e.getPointerId(other);
                    lastX = e.getX(other);
                }
                return true;
            }
            case MotionEvent.ACTION_MOVE: {
                int p = e.findPointerIndex(activePointer);
                if (p < 0) return true;
                float x = e.getX(p);
                if (!dragging && Math.abs(x - downX) > touchSlop) {
                    dragging = true;
                    moved = true;
                    if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                }
                if (Math.abs(e.getY(p) - downY) > touchSlop) moved = true;
                if (dragging) {
                    float dx = x - lastX;
                    boolean edge = (index == 0 && dragX + dx > 0) || (index == files.size() - 1 && dragX + dx < 0);
                    dragX += edge ? dx * 0.3f : dx;
                    invalidate();
                }
                lastX = x;
                return true;
            }
            case MotionEvent.ACTION_UP: {
                velocity.computeCurrentVelocity(1000);
                float vx = velocity.getXVelocity(activePointer);
                releaseVelocity();
                if (moved) {
                    settle(vx);
                } else {
                    settle(0f);
                    performClick();
                }
                return true;
            }
            case MotionEvent.ACTION_CANCEL:
                releaseVelocity();
                settle(0f);
                return true;
            default:
                return true;
        }
    }

    @Override
    public boolean performClick() {
        super.performClick();
        if (listener != null) listener.onTap();
        return true;
    }

    private void releaseVelocity() {
        if (velocity != null) {
            velocity.recycle();
            velocity = null;
        }
    }

    /** Termine le geste : photo suivante, précédente, ou retour sur la photo courante. */
    private void settle(float vx) {
        float page = getWidth() + gap;
        float threshold = getWidth() / 4f;
        boolean fast = Math.abs(vx) > minFling * 6;
        if (dragX < 0 && index + 1 < files.size() && (dragX < -threshold || (fast && vx < 0))) {
            animateTo(-page, 1);
        } else if (dragX > 0 && index > 0 && (dragX > threshold || (fast && vx > 0))) {
            animateTo(page, -1);
        } else {
            animateTo(0f, 0);
        }
    }

    private void animateTo(float target, final int step) {
        if (animator != null) animator.cancel();
        if (dragX == target && step == 0) return;
        final boolean[] cancelled = {false};
        animator = ValueAnimator.ofFloat(dragX, target);
        animator.setDuration(220);
        animator.addUpdateListener(animation -> {
            dragX = (Float) animation.getAnimatedValue();
            invalidate();
        });
        animator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationCancel(Animator animation) {
                cancelled[0] = true;
            }

            @Override
            public void onAnimationEnd(Animator animation) {
                if (cancelled[0] || step == 0) return;
                dragX = 0f;
                setIndex(index + step);
            }
        });
        animator.start();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (animator != null) animator.cancel();
        loader.shutdownNow();
        loaded.clear();
    }
}
