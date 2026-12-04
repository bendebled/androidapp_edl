package be.edl.etatdeslieux;

import android.os.Bundle;
import android.text.InputType;
import android.view.Menu;
import android.view.MenuItem;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;

import be.edl.etatdeslieux.model.Defaults;
import be.edl.etatdeslieux.model.Inspection;
import be.edl.etatdeslieux.model.Meter;

/** Fiche d'un compteur : type, numéro / EAN, index relevé, observations, photos. */
public class MeterActivity extends BaseActivity {

    private static final int MENU_DELETE = 1;

    private Inspection insp;
    private Meter meter;
    private LinearLayout content;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        insp = repo().get(getIntent().getStringExtra(EXTRA_INSPECTION));
        meter = insp == null ? null : insp.findMeter(getIntent().getStringExtra(EXTRA_METER));
        if (meter == null) {
            finish();
            return;
        }
        content = Ui.vertical(this);
        setContentView(Ui.scroll(this, content));
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (meter == null) return;
        if (repo().get(insp.id) == null || insp.findMeter(meter.id) == null) {
            finish();
            return;
        }
        build();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (meter == null || insp.locked || repo().get(insp.id) == null) return;
        // Un compteur ajouté puis laissé vide est retiré en quittant l'écran.
        if (isFinishing() && isEmpty(meter)) insp.meters.remove(meter);
        repo().save(insp);
    }

    private static boolean isEmpty(Meter m) {
        return m.number.trim().isEmpty() && m.reading.trim().isEmpty() && m.remarks.trim().isEmpty()
                && m.photos.isEmpty() && m.entryReading.trim().isEmpty();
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
            Ui.confirm(this, "Supprimer le compteur ?", "Le compteur et ses photos seront supprimés.", "Supprimer", () -> {
                insp.meters.remove(meter);
                repo().deletePhotos(insp.id, meter.photos);
                repo().save(insp);
                meter = null;
                finish();
            });
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void build() {
        final boolean ro = insp.locked;
        setupActionBar("Compteur " + meter.type.toLowerCase(java.util.Locale.FRENCH), insp.displayTitle(), true);
        content.removeAllViews();
        if (ro) content.addView(Ui.lockBanner(this, insp));

        LinearLayout card = Ui.card(this);
        card.addView(Ui.cardHeader(this, R.drawable.ic_meter, "Type de compteur", null));
        FlowLayout types = new FlowLayout(this, dp(8), dp(8));
        for (final String t : Defaults.METER_TYPES) {
            boolean selected = t.equals(meter.type);
            if (ro && !selected) continue;
            TextView chip = Ui.chip(this, t, selected, Ui.PRIMARY);
            if (ro) {
                chip.setClickable(false);
            } else {
                chip.setOnClickListener(v -> {
                    meter.type = t;
                    build();
                });
            }
            types.addView(chip);
        }
        card.addView(types, Ui.marginTop(this, 4));

        EditText number = Ui.input(this, "Numéro du compteur ou code EAN (54…)", meter.number,
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        if (ro) Ui.readOnly(number);
        else Ui.onChange(number, v -> meter.number = v);
        card.addView(Ui.field(this, "N° de compteur / EAN", number));

        if (insp.hasEntryComparison() && !meter.entryReading.trim().isEmpty()) {
            TextView entry = Ui.muted(this, "Index à l'entrée : " + meter.entryReading.trim());
            entry.setPadding(0, dp(10), 0, 0);
            card.addView(entry);
        }
        EditText reading = Ui.input(this, "Ex. : 12345,6 kWh  ou  Jour 1234 / Nuit 567", meter.reading,
                InputType.TYPE_CLASS_TEXT);
        if (ro) Ui.readOnly(reading);
        else Ui.onChange(reading, v -> meter.reading = v);
        card.addView(Ui.field(this, "Index relevé", reading));

        EditText remarks = Ui.input(this, "Facultatif : emplacement, compteur à budget…", meter.remarks,
                Ui.multiLineInput());
        remarks.setMinLines(2);
        if (ro) Ui.readOnly(remarks);
        else Ui.onChange(remarks, v -> meter.remarks = v);
        card.addView(Ui.field(this, "Observations", remarks));
        content.addView(card);

        LinearLayout photos = Ui.card(this);
        photos.addView(Ui.cardHeader(this, R.drawable.ic_camera, "Photo de l'index",
                meter.photos.isEmpty() ? null : String.valueOf(meter.photos.size())));
        photos.addView(PhotoStrip.build(this, insp.id, meter.photos, ro));
        content.addView(photos);
    }

    @Override
    String photoInspectionId() {
        return insp == null ? null : insp.id;
    }

    @Override
    void onPhotosImported(List<String> names) {
        if (meter == null) return;
        meter.photos.addAll(names);
        repo().save(insp);
        if (!isFinishing() && !isDestroyed()) build();
    }
}
