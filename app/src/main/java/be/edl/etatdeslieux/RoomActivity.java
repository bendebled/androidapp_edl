package be.edl.etatdeslieux;

import android.app.AlertDialog;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import be.edl.etatdeslieux.model.Condition;
import be.edl.etatdeslieux.model.Defaults;
import be.edl.etatdeslieux.model.Element;
import be.edl.etatdeslieux.model.Inspection;
import be.edl.etatdeslieux.model.Room;

/** Une pièce : ses éléments (avec leur état), ses photos d'ensemble et sa remarque. */
public class RoomActivity extends BaseActivity {

    private static final int MENU_RENAME = 1;
    private static final int MENU_DELETE = 2;

    private Inspection insp;
    private Room room;
    private LinearLayout content;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        insp = repo().get(getIntent().getStringExtra(EXTRA_INSPECTION));
        room = insp == null ? null : insp.findRoom(getIntent().getStringExtra(EXTRA_ROOM));
        if (room == null) {
            finish();
            return;
        }
        content = Ui.vertical(this);
        setContentView(Ui.scroll(this, content));
        if (savedInstanceState == null && getIntent().getBooleanExtra(EXTRA_NEW, false) && !insp.locked) {
            content.post(() -> pickElements(true));
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (room == null) return;
        if (repo().get(insp.id) == null || insp.findRoom(room.id) == null) {
            finish();
            return;
        }
        refresh();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (room != null && !insp.locked && repo().get(insp.id) != null) repo().save(insp);
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        if (insp == null || insp.locked) return false;
        menu.add(0, MENU_RENAME, 0, "Renommer").setIcon(R.drawable.ic_edit)
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM);
        menu.add(0, MENU_DELETE, 1, "Supprimer la pièce").setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == MENU_RENAME) {
            Ui.prompt(this, "Renommer la pièce", "Nom de la pièce", room.name, Ui.textInput(), v -> {
                room.name = v;
                repo().save(insp);
                refresh();
            });
            return true;
        }
        if (item.getItemId() == MENU_DELETE) {
            Ui.confirm(this, "Supprimer la pièce ?", "La pièce « " + room.name + " », ses éléments et ses photos "
                    + "seront supprimés.", "Supprimer", () -> {
                insp.rooms.remove(room);
                repo().deletePhotos(insp.id, room.allPhotos());
                repo().save(insp);
                room = null;
                finish();
            });
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void refresh() {
        setupActionBar(room.name, insp.displayTitle(), true);
        content.removeAllViews();
        if (insp.locked) content.addView(Ui.lockBanner(this, insp));
        content.addView(elementsCard());
        content.addView(photosCard());
        content.addView(remarksCard());
    }

    // ---------------------------------------------------------------- Éléments

    private LinearLayout elementsCard() {
        LinearLayout card = Ui.card(this);
        int n = room.elements.size();
        card.addView(Ui.cardHeader(this, R.drawable.ic_check, "Éléments",
                n == 0 ? null : room.evaluatedCount() + "/" + n + " évalués"));
        if (n == 0) {
            card.addView(Ui.muted(this, "Ajoutez les éléments à décrire : sol, murs, plafond, porte, mobilier…"));
        }
        for (int k = 0; k < n; k++) {
            final Element e = room.elements.get(k);
            if (k > 0) card.addView(Ui.divider(this));
            card.addView(elementRow(e));
        }
        if (!insp.locked) {
            Button add = Ui.button(this, "Ajouter des éléments", true, R.drawable.ic_add);
            add.setOnClickListener(v -> pickElements(false));
            card.addView(add, Ui.marginTop(this, 10));
        }
        return card;
    }

    private LinearLayout elementRow(final Element e) {
        StringBuilder sub = new StringBuilder();
        if (!e.description.trim().isEmpty()) sub.append(e.description.trim());
        if (!e.remarks.trim().isEmpty()) {
            if (sub.length() > 0) sub.append(" — ");
            sub.append(e.remarks.trim());
        }
        if (!e.photos.isEmpty()) {
            if (sub.length() > 0) sub.append(" · ");
            sub.append(Ui.plural(e.photos.size(), "photo", "photos"));
        }
        if (insp.hasEntryComparison() && Condition.isSet(e.entryCondition)) {
            if (sub.length() > 0) sub.append(" · ");
            sub.append("Entrée : ").append(Condition.label(e.entryCondition));
        }

        LinearLayout trailing = Ui.horizontal(this);
        TextView pill = Ui.conditionPill(this, e.condition);
        trailing.addView(pill);
        if (insp.locked) {
            trailing.addView(Ui.icon(this, R.drawable.ic_chevron_right, Ui.HINT, 24));
        } else {
            pill.setOnClickListener(v -> Ui.chooseCondition(this, e.condition, c -> {
                e.condition = c;
                repo().save(insp);
                refresh();
            }));
            ImageButton more = Ui.iconButton(this, R.drawable.ic_more, Ui.MUTED, "Actions");
            more.setOnClickListener(v -> elementActions(e));
            trailing.addView(more);
        }

        String title = e.name + (e.quantity > 1 ? "  ×" + e.quantity : "");
        LinearLayout row = Ui.listRow(this, title, sub.toString(), trailing);
        row.setOnClickListener(v -> openElement(e));
        if (!insp.locked) {
            row.setOnLongClickListener(v -> {
                elementActions(e);
                return true;
            });
        }
        return row;
    }

    private void openElement(Element e) {
        if (!insp.locked) repo().save(insp);
        startActivity(intentFor(ElementActivity.class, insp.id)
                .putExtra(EXTRA_ROOM, room.id)
                .putExtra(EXTRA_ELEMENT, e.id));
    }

    private void elementActions(final Element e) {
        String[] items = {"Ouvrir", "Changer l'état", "Renommer", "Dupliquer (sans les photos)", "Monter", "Descendre", "Supprimer"};
        Ui.choose(this, e.name, items, which -> {
            int idx = room.elements.indexOf(e);
            switch (which) {
                case 0:
                    openElement(e);
                    break;
                case 1:
                    Ui.chooseCondition(this, e.condition, c -> {
                        e.condition = c;
                        repo().save(insp);
                        refresh();
                    });
                    break;
                case 2:
                    Ui.prompt(this, "Renommer l'élément", "Nom de l'élément", e.name, Ui.textInput(), v -> {
                        e.name = v;
                        repo().save(insp);
                        refresh();
                    });
                    break;
                case 3:
                    room.elements.add(idx + 1, e.copyWithoutPhotos());
                    repo().save(insp);
                    refresh();
                    break;
                case 4:
                    if (idx > 0) {
                        Collections.swap(room.elements, idx, idx - 1);
                        repo().save(insp);
                        refresh();
                    }
                    break;
                case 5:
                    if (idx >= 0 && idx < room.elements.size() - 1) {
                        Collections.swap(room.elements, idx, idx + 1);
                        repo().save(insp);
                        refresh();
                    }
                    break;
                case 6:
                    Ui.confirm(this, "Supprimer l'élément ?", "« " + e.name + " » et ses photos seront supprimés.",
                            "Supprimer", () -> {
                                room.elements.remove(e);
                                repo().deletePhotos(insp.id, e.photos);
                                repo().save(insp);
                                refresh();
                            });
                    break;
                default:
                    break;
            }
        });
    }

    /**
     * Choix des éléments à ajouter dans la liste par défaut (réglable dans les Réglages),
     * ou saisie d'un élément personnalisé.
     */
    private void pickElements(boolean justCreated) {
        final List<String> catalog = Prefs.elements(this);
        if (catalog.isEmpty()) {
            addCustomElement();
            return;
        }
        final String[] names = catalog.toArray(new String[0]);
        final boolean[] checked = new boolean[names.length];
        if (justCreated) {
            List<String> pre = Arrays.asList(Defaults.PRECHECKED);
            for (int i = 0; i < names.length; i++) checked[i] = pre.contains(names[i]);
        }
        new AlertDialog.Builder(this)
                .setTitle("Ajouter des éléments")
                .setMultiChoiceItems(names, checked, (dialog, which, isChecked) -> checked[which] = isChecked)
                .setPositiveButton("Ajouter", (dialog, which) -> {
                    int added = 0;
                    for (int i = 0; i < names.length; i++) {
                        if (checked[i]) {
                            room.elements.add(new Element(names[i]));
                            added++;
                        }
                    }
                    if (added > 0) {
                        repo().save(insp);
                        refresh();
                    }
                })
                .setNeutralButton("Autre…", (dialog, which) -> addCustomElement())
                .setNegativeButton("Annuler", null)
                .show();
    }

    private void addCustomElement() {
        Ui.prompt(this, "Élément personnalisé", "Ex. : radiateur, fenêtre, prise…", "", Ui.textInput(), v -> {
            room.elements.add(new Element(v));
            repo().save(insp);
            refresh();
        });
    }

    // ------------------------------------------------------------------ Photos

    private LinearLayout photosCard() {
        LinearLayout card = Ui.card(this);
        card.addView(Ui.cardHeader(this, R.drawable.ic_camera, "Photos de la pièce",
                room.photos.isEmpty() ? null : String.valueOf(room.photos.size())));
        card.addView(PhotoStrip.build(this, insp.id, room.photos, insp.locked));
        return card;
    }

    @Override
    String photoInspectionId() {
        return insp == null ? null : insp.id;
    }

    @Override
    void onPhotosImported(List<String> names) {
        if (room == null) return;
        room.photos.addAll(names);
        repo().save(insp);
        if (!isFinishing() && !isDestroyed()) refresh();
    }

    // --------------------------------------------------------------- Remarque

    private LinearLayout remarksCard() {
        LinearLayout card = Ui.card(this);
        card.addView(Ui.cardHeader(this, R.drawable.ic_notes, "Remarque sur la pièce", null));
        EditText e = Ui.input(this, "Facultatif : impression générale, odeurs, travaux…", room.remarks,
                Ui.multiLineInput());
        if (insp.locked) Ui.readOnly(e);
        else Ui.onChange(e, v -> room.remarks = v);
        card.addView(e, Ui.marginTop(this, 4));
        return card;
    }
}
