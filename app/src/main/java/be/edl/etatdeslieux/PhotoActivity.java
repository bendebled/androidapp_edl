package be.edl.etatdeslieux;

import android.app.ActionBar;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
import android.widget.FrameLayout;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import be.edl.etatdeslieux.model.Inspection;

/**
 * Photos en plein écran : on glisse pour passer d'une photo à l'autre (photos du même élément, de la même
 * pièce, du même compteur ou des mêmes clés). Rotation et suppression de la photo affichée.
 */
public class PhotoActivity extends BaseActivity {

    private static final int MENU_ROTATE = 1;
    private static final int MENU_DELETE = 2;

    private Inspection insp;
    /** Noms des photos de la série affichée. */
    private final List<String> group = new ArrayList<>();
    private PhotoPagerView pager;

    static void open(Context c, String inspectionId, String photoName) {
        c.startActivity(new Intent(c, PhotoActivity.class)
                .putExtra(EXTRA_INSPECTION, inspectionId)
                .putExtra(EXTRA_PHOTO, photoName));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        insp = repo().get(getIntent().getStringExtra(EXTRA_INSPECTION));
        String photo = getIntent().getStringExtra(EXTRA_PHOTO);
        if (insp == null || photo == null) {
            finish();
            return;
        }
        group.addAll(insp.photoGroup(photo));
        if (!group.contains(photo)) group.add(photo);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF111111);
        pager = new PhotoPagerView(this);
        pager.setContentDescription("Photo");
        root.addView(pager, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));
        setContentView(root);

        pager.setListener(new PhotoPagerView.Listener() {
            @Override
            public void onPageChanged(int index) {
                updateTitle();
            }

            @Override
            public void onTap() {
                ActionBar ab = getActionBar();
                if (ab == null) return;
                if (ab.isShowing()) ab.hide();
                else ab.show();
            }
        });
        pager.setFiles(files(), group.indexOf(photo));
    }

    private List<File> files() {
        List<File> out = new ArrayList<>();
        for (String name : group) out.add(repo().photoFile(insp.id, name));
        return out;
    }

    private void updateTitle() {
        if (group.isEmpty()) return;
        int i = pager.index();
        String where = insp.photoLocation(group.get(i));
        String title = group.size() > 1 ? "Photo " + (i + 1) + " / " + group.size() : "Photo";
        setupActionBar(title, where.isEmpty() ? null : where, true);
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        if (insp == null || insp.locked) return false;
        menu.add(0, MENU_ROTATE, 0, "Pivoter").setIcon(R.drawable.ic_rotate)
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
        menu.add(0, MENU_DELETE, 1, "Supprimer").setIcon(R.drawable.ic_delete)
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (group.isEmpty()) return super.onOptionsItemSelected(item);
        final int i = pager.index();
        final String name = group.get(i);
        if (item.getItemId() == MENU_ROTATE) {
            if (Photos.rotate(repo().photoFile(insp.id, name))) {
                pager.refresh();
            } else {
                Ui.toast(this, "Impossible de pivoter la photo.");
            }
            return true;
        }
        if (item.getItemId() == MENU_DELETE) {
            Ui.confirm(this, "Supprimer la photo ?", "La photo sera définitivement supprimée.", "Supprimer", () -> {
                insp.removePhoto(name);
                repo().deletePhotos(insp.id, Collections.singletonList(name));
                repo().save(insp);
                group.remove(name);
                if (group.isEmpty()) {
                    finish();
                } else {
                    pager.setFiles(files(), Math.min(i, group.size() - 1));
                }
            });
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
}
