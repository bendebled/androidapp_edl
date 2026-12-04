package be.edl.etatdeslieux;

import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.Menu;
import android.view.MenuItem;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.util.List;

import be.edl.etatdeslieux.model.Inspection;

/** Écran d'accueil : liste des états des lieux. */
public class MainActivity extends BaseActivity {

    private static final int MENU_SETTINGS = 1;
    private static final int MENU_IMPORT = 2;

    private LinearLayout list;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setupActionBar("États des lieux", null, false);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Ui.BG);
        list = Ui.vertical(this);
        ScrollView scroll = Ui.scroll(this, list);
        list.setPadding(dp(12), dp(12), dp(12), dp(100));
        root.addView(scroll, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));

        ImageButton fab = Ui.fab(this, R.drawable.ic_add, "Nouvel état des lieux");
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dp(60), dp(60), Gravity.BOTTOM | Gravity.END);
        lp.setMargins(0, 0, dp(20), dp(24));
        fab.setOnClickListener(v -> createNew());
        root.addView(fab, lp);
        setContentView(root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        menu.add(0, MENU_IMPORT, 0, "Importer un PDF")
                .setIcon(R.drawable.ic_import)
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM);
        menu.add(0, MENU_SETTINGS, 1, "Réglages")
                .setIcon(R.drawable.ic_settings)
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == MENU_SETTINGS) {
            startActivity(new Intent(this, SettingsActivity.class));
            return true;
        }
        if (item.getItemId() == MENU_IMPORT) {
            importPdf();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void refresh() {
        list.removeAllViews();
        List<Inspection> all = repo().all();
        if (all.isEmpty()) {
            list.addView(emptyState());
            return;
        }
        for (Inspection i : all) list.addView(card(i));
    }

    private LinearLayout emptyState() {
        LinearLayout card = Ui.card(this);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setPadding(dp(24), dp(32), dp(24), dp(28));
        card.addView(Ui.icon(this, R.drawable.ic_home, Ui.PRIMARY, 56));
        TextView title = Ui.title(this, "Aucun état des lieux");
        title.setGravity(Gravity.CENTER);
        card.addView(title, Ui.marginTop(this, 12));
        TextView text = Ui.muted(this, "Créez votre premier état des lieux, ajoutez les pièces et leurs éléments, "
                + "puis générez le rapport PDF à imprimer et signer.");
        text.setGravity(Gravity.CENTER);
        card.addView(text, Ui.marginTop(this, 6));
        Button create = Ui.button(this, "Nouvel état des lieux", true, R.drawable.ic_add);
        create.setOnClickListener(v -> createNew());
        card.addView(create, Ui.marginTop(this, 18));
        Button importButton = Ui.button(this, "Importer un PDF", false, R.drawable.ic_import);
        importButton.setOnClickListener(v -> importPdf());
        card.addView(importButton, Ui.marginTop(this, 8));
        TextView hint = Ui.muted(this, "Un PDF généré par l'application peut être réimporté, par exemple sur un "
                + "autre téléphone, avec ses photos.");
        hint.setGravity(Gravity.CENTER);
        card.addView(hint, Ui.marginTop(this, 8));
        return card;
    }

    private void importPdf() {
        startActivity(new Intent(this, ImportActivity.class));
    }

    private LinearLayout card(final Inspection i) {
        LinearLayout card = Ui.card(this);
        Ui.clickable(card);
        card.setPadding(dp(16), dp(10), dp(4), dp(14));

        LinearLayout top = Ui.horizontal(this);
        top.addView(Ui.pill(this, i.isExit() ? "SORTIE" : "ENTRÉE", i.isExit() ? Ui.EXIT : Ui.PRIMARY));
        if (i.locked) {
            top.addView(Ui.hspace(this, 8));
            top.addView(Ui.icon(this, R.drawable.ic_lock, 0xFFB45309, 18));
            TextView l = Ui.text(this, "Verrouillé", 12, 0xFFB45309, true);
            l.setPadding(dp(3), 0, 0, 0);
            top.addView(l);
        }
        TextView date = Ui.muted(this, i.date);
        date.setPadding(dp(10), 0, 0, 0);
        top.addView(date, Ui.weight(1f));
        ImageButton more = Ui.iconButton(this, R.drawable.ic_more, Ui.MUTED, "Actions");
        more.setOnClickListener(v -> actions(i));
        top.addView(more);
        card.addView(top);

        LinearLayout texts = Ui.vertical(this);
        texts.setPadding(0, 0, dp(12), 0);
        texts.addView(Ui.title(this, i.displayTitle()));
        String tenant = i.tenantNames();
        String landlord = i.landlord.name.trim();
        if (!tenant.isEmpty()) {
            texts.addView(Ui.body(this, (tenant.contains(",") ? "Locataires : " : "Locataire : ") + tenant));
        }
        if (!landlord.isEmpty()) texts.addView(Ui.body(this, "Bailleur : " + landlord));
        String stats = Ui.plural(i.rooms.size(), "pièce", "pièces") + "  ·  "
                + i.evaluatedCount() + "/" + i.elementCount() + " éléments évalués  ·  "
                + Ui.plural(i.photoCount(), "photo", "photos");
        TextView s = Ui.muted(this, stats);
        s.setPadding(0, dp(4), 0, 0);
        texts.addView(s);
        card.addView(texts);

        card.setOnClickListener(v -> open(i, false));
        card.setOnLongClickListener(v -> {
            actions(i);
            return true;
        });
        return card;
    }

    private void createNew() {
        Inspection i = repo().create(Prefs.inspector(this));
        open(i, true);
    }

    private void open(Inspection i, boolean isNew) {
        startActivity(intentFor(InspectionActivity.class, i.id).putExtra(EXTRA_NEW, isNew));
    }

    private void actions(final Inspection i) {
        // Actions possibles : 0 Ouvrir, 1 Créer la sortie, 2 Dupliquer, 3 Supprimer (pas si verrouillé).
        final java.util.List<Integer> codes = new java.util.ArrayList<>();
        java.util.List<String> labels = new java.util.ArrayList<>();
        codes.add(0);
        labels.add("Ouvrir");
        if (!i.isExit()) {
            codes.add(1);
            labels.add("Créer l'état des lieux de sortie");
        }
        codes.add(2);
        labels.add("Dupliquer");
        if (!i.locked) {
            codes.add(3);
            labels.add("Supprimer");
        }
        String title = (i.locked ? "Verrouillé · " : "") + i.displayTitle();
        Ui.choose(this, title, labels.toArray(new String[0]), which -> {
            int action = codes.get(which);
            switch (action) {
                case 0:
                    open(i, false);
                    break;
                case 1:
                    Ui.confirm(this, "État des lieux de sortie",
                            "Un nouvel état des lieux de sortie va être créé avec les mêmes pièces et éléments. "
                                    + "L'état constaté à l'entrée sera rappelé pour chaque élément et comparé dans le PDF.",
                            "Créer", () -> {
                                Inspection exit = repo().createExitFrom(i);
                                open(exit, false);
                            });
                    break;
                case 2:
                    Inspection copy = repo().duplicate(i);
                    Ui.toast(this, "Copie créée.");
                    open(copy, false);
                    break;
                case 3:
                    Ui.confirm(this, "Supprimer ?", "L'état des lieux « " + i.displayTitle()
                                    + " » et toutes ses photos seront définitivement supprimés.", "Supprimer",
                            () -> {
                                repo().delete(i.id);
                                deleteRecursive(new File(getCacheDir(), "pdf/" + i.id));
                                refresh();
                            });
                    break;
                default:
                    break;
            }
        });
    }

    static void deleteRecursive(File f) {
        File[] children = f.listFiles();
        if (children != null) {
            for (File c : children) deleteRecursive(c);
        }
        //noinspection ResultOfMethodCallIgnored
        f.delete();
    }
}
