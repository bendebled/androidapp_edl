package be.edl.etatdeslieux;

import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.DialogInterface;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.Calendar;
import java.util.Locale;

import be.edl.etatdeslieux.model.Defaults;
import be.edl.etatdeslieux.model.Inspection;
import be.edl.etatdeslieux.model.Party;

/** Informations générales : type, date, bien, bailleur, locataires. */
public class InfoActivity extends BaseActivity {

    private Inspection insp;
    private LinearLayout content;
    private ScrollView scroll;
    private EditText dateField;
    private EditText timeField;
    /** Lecture seule (état des lieux verrouillé). */
    private boolean ro;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        insp = repo().get(getIntent().getStringExtra(EXTRA_INSPECTION));
        if (insp == null) {
            finish();
            return;
        }
        setupActionBar("Informations", insp.titleLabel(), true);
        content = Ui.vertical(this);
        scroll = Ui.scroll(this, content);
        setContentView(scroll);
        build();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (insp != null && !insp.locked && repo().get(insp.id) != null) repo().save(insp);
    }

    private void build() {
        ro = insp.locked;
        content.removeAllViews();
        if (ro) content.addView(Ui.lockBanner(this, insp));

        // Type et date
        LinearLayout general = Ui.card(this);
        general.addView(Ui.cardHeader(this, R.drawable.ic_info, "État des lieux", null));
        general.addView(Ui.muted(this, "Type"));
        FlowLayout types = new FlowLayout(this, dp(8), dp(8));
        addTypeChip(types, Inspection.ENTREE, "Entrée");
        addTypeChip(types, Inspection.SORTIE, "Sortie");
        general.addView(types, Ui.marginTop(this, 6));

        LinearLayout when = Ui.horizontal(this);
        dateField = pickerField(insp.date, "jj/mm/aaaa");
        if (!ro) dateField.setOnClickListener(v -> pickDate());
        LinearLayout dateBox = Ui.field(this, "Date", dateField);
        timeField = pickerField(insp.time, "hh:mm");
        if (!ro) timeField.setOnClickListener(v -> pickTime());
        LinearLayout timeBox = Ui.field(this, "Heure (facultatif)", timeField);
        when.addView(dateBox, Ui.weight(1.3f));
        when.addView(Ui.hspace(this, 10));
        when.addView(timeBox, Ui.weight(1f));
        when.setGravity(Gravity.TOP);
        general.addView(when);

        general.addView(Ui.field(this, "Établi par (facultatif)",
                bind(insp.inspector, "Nom de la personne qui réalise l'état des lieux", Ui.textInput() | InputType.TYPE_TEXT_FLAG_CAP_WORDS,
                        v -> insp.inspector = v)));
        content.addView(general);

        // Le bien
        LinearLayout property = Ui.card(this);
        property.addView(Ui.cardHeader(this, R.drawable.ic_home, "Le bien", null));
        property.addView(Ui.field(this, "Rue, numéro, boîte",
                bind(insp.street, "Ex. : Rue de la Loi 16, boîte 3", InputType.TYPE_CLASS_TEXT
                        | InputType.TYPE_TEXT_VARIATION_POSTAL_ADDRESS | InputType.TYPE_TEXT_FLAG_CAP_WORDS,
                        v -> insp.street = v)));
        LinearLayout city = Ui.horizontal(this);
        city.setGravity(Gravity.TOP);
        city.addView(Ui.field(this, "Code postal",
                bind(insp.postalCode, "1000", InputType.TYPE_CLASS_NUMBER, v -> insp.postalCode = v)), Ui.weight(1f));
        city.addView(Ui.hspace(this, 10));
        city.addView(Ui.field(this, "Commune",
                bind(insp.city, "Bruxelles", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS,
                        v -> insp.city = v)), Ui.weight(2f));
        property.addView(city);
        TextView typeLabel = Ui.muted(this, "Type de bien");
        property.addView(typeLabel, Ui.marginTop(this, 12));
        FlowLayout kinds = new FlowLayout(this, dp(8), dp(8));
        for (String k : Defaults.PROPERTY_TYPES) addPropertyChip(kinds, k);
        property.addView(kinds, Ui.marginTop(this, 6));
        property.addView(Ui.field(this, "Description (facultatif)",
                bind(insp.propertyDetails, "Ex. : 2 chambres, 2e étage, cave n° 4", Ui.multiLineInput(),
                        v -> insp.propertyDetails = v)));
        content.addView(property);

        content.addView(partyCard("Bailleur", insp.landlord, false));
        int n = insp.tenants.size();
        for (int k = 0; k < n; k++) {
            content.addView(partyCard(n == 1 ? "Locataire" : "Locataire " + (k + 1), insp.tenants.get(k), n > 1));
        }
        if (!ro) {
            Button add = Ui.button(this, "Ajouter un locataire", false, R.drawable.ic_person_add);
            add.setOnClickListener(v -> {
                insp.tenants.add(new Party());
                build();
                scroll.post(() -> scroll.fullScroll(View.FOCUS_DOWN));
            });
            content.addView(add, Ui.matchWrap());
        }
    }

    private LinearLayout partyCard(String title, final Party p, boolean removable) {
        LinearLayout card = Ui.card(this);
        LinearLayout header = Ui.cardHeader(this, 0, title, null);
        if (removable && !ro) {
            ImageButton remove = Ui.iconButton(this, R.drawable.ic_delete, Ui.DANGER, "Retirer ce locataire");
            remove.setOnClickListener(v -> removeTenant(p, title));
            header.addView(remove);
        }
        card.addView(header);
        card.addView(Ui.field(this, "Nom et prénom (ou société)",
                bind(p.name, "Nom", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PERSON_NAME
                        | InputType.TYPE_TEXT_FLAG_CAP_WORDS, v -> p.name = v)));
        card.addView(Ui.field(this, "Adresse",
                bind(p.address, "Adresse complète", InputType.TYPE_CLASS_TEXT
                        | InputType.TYPE_TEXT_VARIATION_POSTAL_ADDRESS | InputType.TYPE_TEXT_FLAG_CAP_WORDS,
                        v -> p.address = v)));
        card.addView(Ui.field(this, "Téléphone",
                bind(p.phone, "+32 …", InputType.TYPE_CLASS_PHONE, v -> p.phone = v)));
        card.addView(Ui.field(this, "E-mail",
                bind(p.email, "nom@exemple.be", InputType.TYPE_CLASS_TEXT
                        | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS, v -> p.email = v)));
        return card;
    }

    private void removeTenant(final Party p, String title) {
        if (p.isEmpty()) {
            insp.tenants.remove(p);
            build();
            return;
        }
        String who = p.name.trim().isEmpty() ? title.toLowerCase(Locale.FRENCH) : "« " + p.name.trim() + " »";
        Ui.confirm(this, "Retirer le locataire ?", "Les informations de " + who + " seront supprimées.", "Retirer",
                () -> {
                    insp.tenants.remove(p);
                    build();
                });
    }

    private EditText bind(String value, String hint, int inputType, Ui.Callback<String> onChange) {
        EditText e = Ui.input(this, hint, value, inputType);
        if (ro) Ui.readOnly(e);
        else Ui.onChange(e, onChange);
        return e;
    }

    private EditText pickerField(String value, String hint) {
        EditText e = Ui.input(this, hint, value, InputType.TYPE_NULL);
        e.setFocusable(false);
        e.setClickable(true);
        e.setCursorVisible(false);
        return e;
    }

    private void addTypeChip(FlowLayout parent, final String type, String label) {
        boolean selected = type.equals(insp.type);
        if (ro && !selected) return;
        TextView chip = Ui.chip(this, label, selected, type.equals(Inspection.SORTIE) ? Ui.EXIT : Ui.PRIMARY);
        parent.addView(chip);
        if (ro) {
            chip.setClickable(false);
            return;
        }
        chip.setOnClickListener(v -> {
            insp.type = type;
            setupActionBar("Informations", insp.titleLabel(), true);
            build();
        });
    }

    private void addPropertyChip(FlowLayout parent, final String kind) {
        boolean selected = kind.equals(insp.propertyType);
        if (ro && !selected) return;
        TextView chip = Ui.chip(this, kind, selected, Ui.PRIMARY);
        parent.addView(chip);
        if (ro) {
            chip.setClickable(false);
            return;
        }
        chip.setOnClickListener(v -> {
            insp.propertyType = selected ? "" : kind;
            build();
        });
    }

    private void pickDate() {
        Calendar cal = Calendar.getInstance();
        int[] dmy = parseDate(insp.date);
        if (dmy != null) cal.set(dmy[2], dmy[1] - 1, dmy[0]);
        new DatePickerDialog(this, (view, year, month, dayOfMonth) -> {
            insp.date = String.format(Locale.FRANCE, "%02d/%02d/%04d", dayOfMonth, month + 1, year);
            dateField.setText(insp.date);
        }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show();
    }

    private void pickTime() {
        Calendar cal = Calendar.getInstance();
        int hour = cal.get(Calendar.HOUR_OF_DAY);
        int minute = 0;
        String[] hm = insp.time.split(":");
        if (hm.length == 2) {
            try {
                hour = Integer.parseInt(hm[0].trim());
                minute = Integer.parseInt(hm[1].trim());
            } catch (NumberFormatException ignored) {
                // heure par défaut
            }
        }
        TimePickerDialog d = new TimePickerDialog(this, (view, h, m) -> {
            insp.time = String.format(Locale.FRANCE, "%02d:%02d", h, m);
            timeField.setText(insp.time);
        }, hour, minute, true);
        d.setButton(DialogInterface.BUTTON_NEUTRAL, "Effacer", (dialog, which) -> {
            insp.time = "";
            timeField.setText("");
        });
        d.show();
    }

    /** « 15/09/2026 » -> {15, 9, 2026}, ou null. */
    static int[] parseDate(String s) {
        String[] p = s == null ? new String[0] : s.trim().split("/");
        if (p.length != 3) return null;
        try {
            int d = Integer.parseInt(p[0].trim());
            int m = Integer.parseInt(p[1].trim());
            int y = Integer.parseInt(p[2].trim());
            if (d < 1 || d > 31 || m < 1 || m > 12 || y < 1900) return null;
            return new int[]{d, m, y};
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
