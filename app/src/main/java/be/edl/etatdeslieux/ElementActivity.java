package be.edl.etatdeslieux;

import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.Menu;
import android.view.MenuItem;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;
import java.util.Locale;

import be.edl.etatdeslieux.model.Condition;
import be.edl.etatdeslieux.model.Defaults;
import be.edl.etatdeslieux.model.Element;
import be.edl.etatdeslieux.model.Inspection;
import be.edl.etatdeslieux.model.Room;

/** Fiche d'un élément : état, description, observations, photos. */
public class ElementActivity extends BaseActivity {

    private static final int MENU_DELETE = 1;

    private Inspection insp;
    private Room room;
    private Element element;
    private LinearLayout content;
    private EditText remarksField;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        insp = repo().get(getIntent().getStringExtra(EXTRA_INSPECTION));
        room = insp == null ? null : insp.findRoom(getIntent().getStringExtra(EXTRA_ROOM));
        element = room == null ? null : room.findElement(getIntent().getStringExtra(EXTRA_ELEMENT));
        if (element == null) {
            finish();
            return;
        }
        content = Ui.vertical(this);
        setContentView(Ui.scroll(this, content));
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (element == null) return;
        if (repo().get(insp.id) == null || insp.findRoom(room.id) == null || room.findElement(element.id) == null) {
            finish();
            return;
        }
        build();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (element != null && !insp.locked && repo().get(insp.id) != null) repo().save(insp);
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        if (insp == null || insp.locked) return false;
        menu.add(0, MENU_DELETE, 0, "Supprimer").setIcon(R.drawable.ic_delete)
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == MENU_DELETE) {
            Ui.confirm(this, "Supprimer l'élément ?", "« " + element.name + " » et ses photos seront supprimés.",
                    "Supprimer", () -> {
                        room.elements.remove(element);
                        repo().deletePhotos(insp.id, element.photos);
                        repo().save(insp);
                        element = null;
                        finish();
                    });
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void build() {
        final boolean ro = insp.locked;
        setupActionBar(element.name, room.name, true);
        content.removeAllViews();
        if (ro) content.addView(Ui.lockBanner(this, insp));

        // Nom et quantité
        LinearLayout ident = Ui.card(this);
        LinearLayout row = Ui.horizontal(this);
        row.setGravity(Gravity.TOP);
        EditText name = Ui.input(this, "Nom de l'élément", element.name, Ui.textInput());
        if (ro) {
            Ui.readOnly(name);
        } else {
            Ui.onChange(name, v -> {
                element.name = v.trim().isEmpty() ? element.name : v.trim();
                setupActionBar(element.name, room.name, true);
            });
        }
        row.addView(Ui.field(this, "Élément", name), Ui.weight(3f));
        row.addView(Ui.hspace(this, 10));
        EditText qty = Ui.input(this, "1", String.valueOf(element.quantity), InputType.TYPE_CLASS_NUMBER);
        if (ro) Ui.readOnly(qty);
        else Ui.onChange(qty, v -> element.quantity = Math.max(1, InspectionActivity.parseQuantity(v, 1)));
        row.addView(Ui.field(this, "Quantité", qty), Ui.weight(1f));
        ident.addView(row);
        content.addView(ident);

        // État
        LinearLayout state = Ui.card(this);
        state.addView(Ui.cardHeader(this, R.drawable.ic_check, "État", null));
        if (insp.hasEntryComparison()) {
            String entry = "À l'entrée : " + Condition.label(element.entryCondition);
            if (!element.entryRemarks.trim().isEmpty()) entry += " — " + element.entryRemarks.trim();
            TextView t = Ui.muted(this, entry);
            t.setPadding(0, 0, 0, dp(8));
            state.addView(t);
        }
        FlowLayout chips = new FlowLayout(this, dp(8), dp(8));
        for (final String c : Condition.ALL) {
            boolean selected = c.equals(element.condition);
            if (ro && !selected) continue;
            TextView chip = Ui.chip(this, Condition.label(c), selected, Ui.conditionColor(c));
            if (ro) {
                chip.setClickable(false);
            } else {
                chip.setOnClickListener(v -> {
                    element.condition = selected ? Condition.NONE : c;
                    repo().save(insp);
                    build();
                });
            }
            chips.addView(chip);
        }
        if (ro && !Condition.isSet(element.condition)) state.addView(Ui.muted(this, "Non renseigné."));
        state.addView(chips);
        content.addView(state);

        // Description
        LinearLayout desc = Ui.card(this);
        desc.addView(Ui.cardHeader(this, R.drawable.ic_info, "Description", null));
        EditText d = Ui.input(this, "Nature, matériau, couleur… Ex. : parquet chêne, peinture blanche",
                element.description, Ui.multiLineInput());
        d.setMinLines(2);
        if (ro) Ui.readOnly(d);
        else Ui.onChange(d, v -> element.description = v);
        desc.addView(d, Ui.marginTop(this, 4));
        content.addView(desc);

        // Observations
        LinearLayout obs = Ui.card(this);
        obs.addView(Ui.cardHeader(this, R.drawable.ic_notes, "Observations", null));
        remarksField = Ui.input(this, "Défauts constatés, fonctionnement… Ex. : rayure de 10 cm près de la fenêtre",
                element.remarks, Ui.multiLineInput());
        obs.addView(remarksField, Ui.marginTop(this, 4));
        if (ro) {
            Ui.readOnly(remarksField);
        } else {
            Ui.onChange(remarksField, v -> element.remarks = v);
            FlowLayout quick = new FlowLayout(this, dp(6), dp(6));
            for (final String s : Defaults.REMARK_CHIPS) {
                TextView chip = Ui.chip(this, s, false, Ui.PRIMARY);
                chip.setTextSize(13);
                chip.setPadding(dp(11), dp(6), dp(11), dp(6));
                chip.setOnClickListener(v -> appendRemark(s));
                quick.addView(chip);
            }
            obs.addView(quick, Ui.marginTop(this, 10));
        }
        content.addView(obs);

        // Photos
        LinearLayout photos = Ui.card(this);
        photos.addView(Ui.cardHeader(this, R.drawable.ic_camera, "Photos",
                element.photos.isEmpty() ? null : String.valueOf(element.photos.size())));
        photos.addView(PhotoStrip.build(this, insp.id, element.photos, ro));
        content.addView(photos);

        // Navigation entre les éléments de la pièce
        int idx = room.indexOfElement(element.id);
        LinearLayout nav = Ui.horizontal(this);
        Button prev = Ui.button(this, "Précédent", false, R.drawable.ic_previous);
        prev.setEnabled(idx > 0);
        prev.setAlpha(idx > 0 ? 1f : 0.4f);
        prev.setOnClickListener(v -> goTo(idx - 1));
        Button next = Ui.button(this, idx < room.elements.size() - 1 ? "Suivant" : "Terminer", true,
                idx < room.elements.size() - 1 ? R.drawable.ic_next : R.drawable.ic_check);
        next.setOnClickListener(v -> goTo(idx + 1));
        nav.addView(prev, Ui.weight(1f));
        nav.addView(Ui.hspace(this, 10));
        nav.addView(next, Ui.weight(1f));
        content.addView(nav, Ui.marginTop(this, 4));
    }

    private void appendRemark(String s) {
        String current = remarksField.getText().toString().trim();
        String add = current.isEmpty() ? s : s.toLowerCase(Locale.FRENCH);
        String text = current.isEmpty() ? add : current + (current.endsWith(".") ? " " + s : ", " + add);
        remarksField.setText(text);
        remarksField.setSelection(remarksField.getText().length());
    }

    /** Ouvre l'élément à la position {@code index} de la pièce (ou revient à la pièce). */
    private void goTo(int index) {
        if (!insp.locked) repo().save(insp);
        if (index >= 0 && index < room.elements.size()) {
            startActivity(intentFor(ElementActivity.class, insp.id)
                    .putExtra(EXTRA_ROOM, room.id)
                    .putExtra(EXTRA_ELEMENT, room.elements.get(index).id));
        }
        finish();
    }

    @Override
    String photoInspectionId() {
        return insp == null ? null : insp.id;
    }

    @Override
    void onPhotosImported(List<String> names) {
        if (element == null) return;
        element.photos.addAll(names);
        repo().save(insp);
        if (!isFinishing() && !isDestroyed()) build();
    }
}
