package be.edl.etatdeslieux;

import android.content.Context;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;

import java.util.List;

/**
 * Bloc « photos » : vignettes (appui = plein écran) et boutons Photo / Grand angle / Galerie.
 * En lecture seule (état des lieux verrouillé), seules les vignettes sont affichées.
 */
final class PhotoStrip {

    private PhotoStrip() {
    }

    static LinearLayout build(final BaseActivity a, final String inspectionId, List<String> photos,
                              boolean readOnly) {
        LinearLayout box = Ui.vertical(a);
        if (!photos.isEmpty()) {
            FlowLayout grid = new FlowLayout(a, Ui.dp(a, 8), Ui.dp(a, 8));
            int size = thumbSize(a);
            for (final String name : photos) {
                ImageView iv = new ImageView(a);
                iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                iv.setBackground(Ui.rounded(0xFFE5E7EB, Ui.dp(a, 10), 0, 0));
                iv.setClipToOutline(true);
                iv.setLayoutParams(new ViewGroup.LayoutParams(size, size));
                iv.setContentDescription("Photo");
                Photos.loadThumb(iv, a.repo().photoFile(inspectionId, name), size);
                iv.setOnClickListener(v -> PhotoActivity.open(a, inspectionId, name));
                grid.addView(iv);
            }
            box.addView(grid, Ui.matchWrap());
        } else if (readOnly) {
            box.addView(Ui.muted(a, "Aucune photo."));
        }
        if (readOnly) return box;

        LinearLayout buttons = Ui.horizontal(a);
        Button camera = Ui.tileButton(a, "Photo", R.drawable.ic_camera);
        camera.setOnClickListener(v -> a.takePhoto());
        Button wide = Ui.tileButton(a, "Grand angle", R.drawable.ic_wide);
        wide.setOnClickListener(v -> a.takeWideAnglePhotos());
        Button gallery = Ui.tileButton(a, "Galerie", R.drawable.ic_gallery);
        gallery.setOnClickListener(v -> a.pickPhotos());
        buttons.addView(camera, Ui.weight(1f));
        buttons.addView(Ui.hspace(a, 8));
        buttons.addView(wide, Ui.weight(1f));
        buttons.addView(Ui.hspace(a, 8));
        buttons.addView(gallery, Ui.weight(1f));
        box.addView(buttons, Ui.marginTop(a, photos.isEmpty() ? 2 : 12));
        return box;
    }

    /** Taille d'une vignette : trois par ligne dans une carte. */
    private static int thumbSize(Context c) {
        int screen = c.getResources().getDisplayMetrics().widthPixels;
        int available = screen - Ui.dp(c, 12 * 2 + 16 * 2 + 2);
        return Math.max(Ui.dp(c, 72), (available - Ui.dp(c, 8) * 2) / 3);
    }
}
