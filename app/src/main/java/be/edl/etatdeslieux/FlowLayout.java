package be.edl.etatdeslieux;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;

/** Disposition qui aligne ses enfants de gauche à droite et passe à la ligne si nécessaire (puces, vignettes). */
class FlowLayout extends ViewGroup {

    private final int hGap;
    private final int vGap;

    FlowLayout(Context context, int hGapPx, int vGapPx) {
        super(context);
        this.hGap = hGapPx;
        this.vGap = vGapPx;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int widthMode = MeasureSpec.getMode(widthMeasureSpec);
        int widthSize = MeasureSpec.getSize(widthMeasureSpec);
        boolean bounded = widthMode != MeasureSpec.UNSPECIFIED;
        int maxWidth = widthSize - getPaddingLeft() - getPaddingRight();
        int childHeightSpec = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED);

        int x = 0;
        int y = 0;
        int rowHeight = 0;
        int usedWidth = 0;
        int count = getChildCount();
        for (int i = 0; i < count; i++) {
            View child = getChildAt(i);
            if (child.getVisibility() == GONE) continue;
            measureChild(child, widthMeasureSpec, childHeightSpec);
            int cw = child.getMeasuredWidth();
            int ch = child.getMeasuredHeight();
            if (bounded && x > 0 && x + cw > maxWidth) {
                x = 0;
                y += rowHeight + vGap;
                rowHeight = 0;
            }
            x += cw + hGap;
            usedWidth = Math.max(usedWidth, x - hGap);
            rowHeight = Math.max(rowHeight, ch);
        }
        int height = y + rowHeight + getPaddingTop() + getPaddingBottom();
        int width = bounded ? widthSize : usedWidth + getPaddingLeft() + getPaddingRight();
        setMeasuredDimension(resolveSize(width, widthMeasureSpec), resolveSize(height, heightMeasureSpec));
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int maxWidth = r - l - getPaddingLeft() - getPaddingRight();
        int x = 0;
        int y = 0;
        int rowHeight = 0;
        int count = getChildCount();
        for (int i = 0; i < count; i++) {
            View child = getChildAt(i);
            if (child.getVisibility() == GONE) continue;
            int cw = child.getMeasuredWidth();
            int ch = child.getMeasuredHeight();
            if (x > 0 && x + cw > maxWidth) {
                x = 0;
                y += rowHeight + vGap;
                rowHeight = 0;
            }
            int left = getPaddingLeft() + x;
            int top = getPaddingTop() + y;
            child.layout(left, top, left + cw, top + ch);
            x += cw + hGap;
            rowHeight = Math.max(rowHeight, ch);
        }
    }
}
