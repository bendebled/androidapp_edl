package be.edl.etatdeslieux;

import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.Menu;
import android.view.MenuItem;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;
import java.util.Locale;

import be.edl.etatdeslieux.model.Defaults;
import be.edl.etatdeslieux.model.Inspection;
import be.edl.etatdeslieux.model.KeyItem;

/** Fiche « clés » : désignation, nombre, observations et photos. */
public class KeyActivity extends BaseActivity {

    private static final int MENU_DELETE = 1;

    private Inspection insp;
    private KeyItem key;
    private LinearLayout content;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        insp = repo().get(getIntent().getStringExtra(EXTRA_INSPECTION));
        key = insp == null ? null : insp.findKey(getIntent().getStringExtra(EXTRA_KEY));
        if (key == null) {
            finish();
            return;
        }
        content = Ui.vertical(this);
        setContentView(Ui.scroll(this, content));
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (key == null) return;
        if (repo().get(insp.id) == null || insp.findKey(key.id) == null) {
            finish();
            return;
        }
        build();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (key == null || insp.locked || repo().get(insp.id) == null) return;
        // Une ligne « clés » ajoutée puis laissée vide est retirée en quittant l'écran.
        if (isFinishing() && key.description.trim().isEmpty() && key.remarks.trim().isEmpty()
                && key.photos.isEmpty()) {
            insp.keys.remove(key);
        }
        repo().save(insp);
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
            Ui.confirm(this, "Supprimer ?", "Cette ligne « clés » et ses photos seront supprimées.", "Supprimer", () -> {
                insp.keys.remove(key);
                repo().deletePhotos(insp.id, key.photos);
                repo().save(insp);
                key = null;
                finish();
            });
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void build() {
        boolean ro = insp.locked;
        setupActionBar(key.description.trim().isEmpty() ? "Clés" : key.description.trim(), insp.displayTitle(), true);
        content.removeAllViews();
        if (ro) content.addView(Ui.lockBanner(this, insp));

        LinearLayout card = Ui.card(this);
        card.addView(Ui.cardHeader(this, R.drawable.ic_key, "Clés et accès", null));
        final EditText desc = Ui.input(this, "Ex. : clé de la porte d'entrée", key.description, Ui.textInput());
        card.addView(Ui.field(this, "Désignation", desc));
        if (ro) {
            Ui.readOnly(desc);
        } else {
            Ui.onChange(desc, v -> {
                key.description = v;
                setupActionBar(v.trim().isEmpty() ? "Clés" : v.trim(), insp.displayTitle(), true);
            });
            FlowLayout chips = new FlowLayout(this, dp(6), dp(6));
            for (final String s : Defaults.KEY_SUGGESTIONS) {
                TextView chip = Ui.chip(this, s, false, Ui.PRIMARY);
                chip.setTextSize(13);
                chip.setPadding(dp(11), dp(6), dp(11), dp(6));
                chip.setOnClickListener(v -> {
                    desc.setText(s);
                    desc.setSelection(desc.getText().length());
                });
                chips.addView(chip);
            }
            card.addView(chips, Ui.marginTop(this, 10));
        }

        LinearLayout row = Ui.horizontal(this);
        row.setGravity(Gravity.TOP);
        EditText qty = Ui.input(this, "1", String.valueOf(key.quantity), InputType.TYPE_CLASS_NUMBER);
        if (ro) {
            Ui.readOnly(qty);
        } else {
            Ui.onChange(qty, v -> key.quantity = InspectionActivity.parseQuantity(v, 1));
        }
        row.addView(Ui.field(this, "Nombre", qty), Ui.weight(1f));
        row.addView(Ui.hspace(this, 10));
        row.addView(new LinearLayout(this), Ui.weight(2f));
        card.addView(row);

        final EditText remarks = Ui.input(this, "Facultatif : état, couleur, numéro gravé…", key.remarks,
                Ui.multiLineInput());
        remarks.setMinLines(2);
        if (ro) {
            Ui.readOnly(remarks);
        } else {
            Ui.onChange(remarks, v -> key.remarks = v);
        }
        card.addView(Ui.field(this, "Observations", remarks));
        if (!ro) {
            FlowLayout quick = new FlowLayout(this, dp(6), dp(6));
            for (final String s : Defaults.KEY_REMARK_CHIPS) {
                TextView chip = Ui.chip(this, s, false, Ui.PRIMARY);
                chip.setTextSize(13);
                chip.setPadding(dp(11), dp(6), dp(11), dp(6));
                chip.setOnClickListener(v -> appendRemark(remarks, s));
                quick.addView(chip);
            }
            card.addView(quick, Ui.marginTop(this, 10));
        }
        content.addView(card);

        LinearLayout photos = Ui.card(this);
        photos.addView(Ui.cardHeader(this, R.drawable.ic_camera, "Photos des clés",
                key.photos.isEmpty() ? null : String.valueOf(key.photos.size())));
        photos.addView(PhotoStrip.build(this, insp.id, key.photos, ro));
        content.addView(photos);
    }

    /** Ajoute une observation rapide (« Neuf », « Non plié »…) à la suite du texte. */
    private static void appendRemark(EditText field, String s) {
        String current = field.getText().toString().trim();
        String add = current.isEmpty() ? s : s.toLowerCase(Locale.FRENCH);
        if (current.toLowerCase(Locale.FRENCH).contains(s.toLowerCase(Locale.FRENCH))) return;
        String text = current.isEmpty() ? add : current + (current.endsWith(".") ? " " + s : ", " + add);
        field.setText(text);
        field.setSelection(field.getText().length());
    }

    @Override
    String photoInspectionId() {
        return insp == null ? null : insp.id;
    }

    @Override
    void onPhotosImported(List<String> names) {
        if (key == null) return;
        key.photos.addAll(names);
        repo().save(insp);
        if (!isFinishing() && !isDestroyed()) build();
    }
}
