package be.edl.etatdeslieux;

import android.app.AlertDialog;
import android.os.Bundle;
import android.text.InputType;
import android.view.Menu;
import android.view.MenuItem;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.util.Collections;

import be.edl.etatdeslieux.model.Defaults;
import be.edl.etatdeslieux.model.Inspection;
import be.edl.etatdeslieux.model.KeyItem;
import be.edl.etatdeslieux.model.Meter;
import be.edl.etatdeslieux.model.Room;

/** Vue d'ensemble d'un état des lieux : informations, pièces, compteurs, clés, remarques et PDF. */
public class InspectionActivity extends BaseActivity {

    private static final int MENU_PDF = 1;
    private static final int MENU_DELETE = 2;
    private static final int MENU_LOCK = 3;

    private Inspection insp;
    private LinearLayout content;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        insp = repo().get(getIntent().getStringExtra(EXTRA_INSPECTION));
        if (insp == null) {
            finish();
            return;
        }
        content = Ui.vertical(this);
        setContentView(Ui.scroll(this, content));
        if (savedInstanceState == null && getIntent().getBooleanExtra(EXTRA_NEW, false) && !insp.locked) {
            startActivity(intentFor(InfoActivity.class, insp.id));
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (insp == null) return;
        if (repo().get(insp.id) == null) {
            finish();
            return;
        }
        refresh();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (insp != null && !insp.locked && repo().get(insp.id) != null) repo().save(insp);
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        if (insp == null) return false;
        menu.add(0, MENU_LOCK, 0, insp.locked ? "Déverrouiller" : "Verrouiller")
                .setIcon(insp.locked ? R.drawable.ic_lock : R.drawable.ic_lock_open)
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
        menu.add(0, MENU_PDF, 1, "PDF")
                .setIcon(R.drawable.ic_pdf)
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
        if (!insp.locked) {
            menu.add(0, MENU_DELETE, 2, "Supprimer l'état des lieux")
                    .setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER);
        }
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == MENU_PDF) {
            generatePdf();
            return true;
        }
        if (item.getItemId() == MENU_LOCK) {
            toggleLock();
            return true;
        }
        if (item.getItemId() == MENU_DELETE) {
            Ui.confirm(this, "Supprimer ?", "Cet état des lieux et toutes ses photos seront définitivement supprimés.",
                    "Supprimer", () -> {
                        String id = insp.id;
                        insp = null;
                        repo().delete(id);
                        MainActivity.deleteRecursive(new File(getCacheDir(), "pdf/" + id));
                        finish();
                    });
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    /** Verrouille (plus aucune modification possible) ou déverrouille l'état des lieux. */
    private void toggleLock() {
        if (!insp.locked) {
            Ui.confirm(this, "Verrouiller l'état des lieux ?",
                    "Plus aucune modification ne sera possible : informations, pièces, éléments, compteurs, clés, "
                            + "remarques et photos. Le PDF pourra toujours être affiché, imprimé et partagé.\n\n"
                            + "Les textes du PDF définis dans les Réglages sont figés tels qu'ils sont aujourd'hui.",
                    "Verrouiller", () -> {
                        insp.frozenIntro = Prefs.pdfIntro(this);
                        insp.frozenSignature = Prefs.signatureText(this);
                        insp.lockedAt = System.currentTimeMillis();
                        insp.locked = true;
                        repo().save(insp);
                        invalidateOptionsMenu();
                        refresh();
                    });
        } else {
            Ui.confirm(this, "Déverrouiller ?",
                    "Les modifications seront de nouveau possibles. Si le PDF a déjà été signé, toute modification "
                            + "le rendra différent du document signé.",
                    "Déverrouiller", () -> {
                        insp.locked = false;
                        insp.lockedAt = 0;
                        repo().save(insp);
                        invalidateOptionsMenu();
                        refresh();
                    });
        }
    }

    private void refresh() {
        setupActionBar(insp.displayTitle(),
                insp.titleLabel() + (insp.date.isEmpty() ? "" : " · " + insp.date), true);
        content.removeAllViews();
        if (insp.locked) content.addView(Ui.lockBanner(this, insp));
        content.addView(infoCard());
        content.addView(roomsCard());
        content.addView(metersCard());
        content.addView(keysCard());
        content.addView(remarksCard());
        Button pdf = Ui.button(this, "Générer le PDF", true, R.drawable.ic_pdf);
        pdf.setOnClickListener(v -> generatePdf());
        content.addView(pdf, Ui.marginTop(this, 4));
        TextView hint = Ui.muted(this, "Les signatures se font sur le PDF imprimé : la dernière page prévoit "
                + "un cadre de signature par partie.");
        hint.setPadding(dp(4), dp(8), dp(4), 0);
        content.addView(hint);
    }

    private void generatePdf() {
        if (!insp.locked) repo().save(insp);
        startActivity(intentFor(PdfActivity.class, insp.id));
    }

    // ------------------------------------------------------------- Informations

    private LinearLayout infoCard() {
        LinearLayout card = Ui.card(this);
        card.addView(Ui.cardHeader(this, R.drawable.ic_info, "Informations", null));
        LinearLayout pills = Ui.horizontal(this);
        pills.addView(Ui.pill(this, insp.isExit() ? "SORTIE" : "ENTRÉE", insp.isExit() ? Ui.EXIT : Ui.PRIMARY));
        if (!insp.propertyType.trim().isEmpty()) {
            pills.addView(Ui.hspace(this, 6));
            pills.addView(Ui.pill(this, insp.propertyType.trim(), Ui.MUTED));
        }
        card.addView(pills, Ui.marginTop(this, 2));
        line(card, "Bien", insp.fullAddress());
        String when = insp.date + (insp.time.trim().isEmpty() ? "" : " à " + insp.time.trim());
        line(card, "Date", when);
        line(card, "Bailleur", insp.landlord.name);
        line(card, insp.tenants.size() > 1 ? "Locataires" : "Locataire", insp.tenantNames());
        if (!insp.inspector.trim().isEmpty()) line(card, "Établi par", insp.inspector);
        if (insp.hasEntryComparison()) {
            TextView t = Ui.muted(this, "Créé à partir de l'état des lieux d'entrée"
                    + (insp.sourceDate.isEmpty() ? "" : " du " + insp.sourceDate) + ".");
            t.setPadding(0, dp(6), 0, 0);
            card.addView(t);
        }
        Button edit = insp.locked ? Ui.button(this, "Voir les informations", false, R.drawable.ic_info)
                : Ui.button(this, "Modifier les informations", false, R.drawable.ic_edit);
        edit.setOnClickListener(v -> startActivity(intentFor(InfoActivity.class, insp.id)));
        card.addView(edit, Ui.marginTop(this, 12));
        return card;
    }

    private void line(LinearLayout card, String label, String value) {
        LinearLayout row = Ui.horizontal(this);
        row.setPadding(0, dp(6), 0, 0);
        TextView l = Ui.muted(this, label);
        row.addView(l, new LinearLayout.LayoutParams(dp(96), Ui.WRAP));
        String v = value == null ? "" : value.trim();
        TextView t = Ui.body(this, v.isEmpty() ? "—" : v);
        if (v.isEmpty()) t.setTextColor(Ui.HINT);
        row.addView(t, Ui.weight(1f));
        card.addView(row);
    }

    // ------------------------------------------------------------------ Pièces

    private LinearLayout roomsCard() {
        LinearLayout card = Ui.card(this);
        card.addView(Ui.cardHeader(this, R.drawable.ic_room, "Pièces",
                insp.rooms.isEmpty() ? null : String.valueOf(insp.rooms.size())));
        if (insp.rooms.isEmpty()) {
            card.addView(Ui.muted(this, "Ajoutez les pièces du bien (hall, séjour, cuisine, chambres…)."));
        }
        for (int k = 0; k < insp.rooms.size(); k++) {
            final Room r = insp.rooms.get(k);
            if (k > 0) card.addView(Ui.divider(this));
            int n = r.elements.size();
            String sub = Ui.plural(n, "élément", "éléments");
            if (n > 0) sub += " · " + r.evaluatedCount() + "/" + n + " évalués";
            int pc = r.photoCount();
            if (pc > 0) sub += " · " + Ui.plural(pc, "photo", "photos");
            if (insp.locked) {
                LinearLayout row = Ui.listRow(this, r.name, sub, Ui.icon(this, R.drawable.ic_chevron_right, Ui.HINT, 24));
                row.setOnClickListener(v -> openRoom(r, false));
                card.addView(row);
                continue;
            }
            ImageButton more = Ui.iconButton(this, R.drawable.ic_more, Ui.MUTED, "Actions");
            more.setOnClickListener(v -> roomActions(r));
            LinearLayout row = Ui.listRow(this, r.name, sub, more);
            row.setOnClickListener(v -> openRoom(r, false));
            row.setOnLongClickListener(v -> {
                roomActions(r);
                return true;
            });
            card.addView(row);
        }
        if (!insp.locked) {
            Button add = Ui.button(this, "Ajouter une pièce", true, R.drawable.ic_add);
            add.setOnClickListener(v -> addRoom());
            card.addView(add, Ui.marginTop(this, 10));
        }
        return card;
    }

    private void openRoom(Room r, boolean pickElements) {
        startActivity(intentFor(RoomActivity.class, insp.id)
                .putExtra(EXTRA_ROOM, r.id)
                .putExtra(EXTRA_NEW, pickElements));
    }

    private void addRoom() {
        LinearLayout box = Ui.vertical(this);
        box.setPadding(dp(20), dp(8), dp(20), 0);
        final EditText name = Ui.input(this, "Nom de la pièce", "", InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        box.addView(name, Ui.matchWrap());
        TextView label = Ui.muted(this, "Ou choisissez :");
        box.addView(label, Ui.marginTop(this, 12));
        FlowLayout chips = new FlowLayout(this, dp(6), dp(6));
        box.addView(chips, Ui.marginTop(this, 6));
        ScrollView scroll = new ScrollView(this);
        scroll.addView(box);

        final AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Nouvelle pièce")
                .setView(scroll)
                .setPositiveButton("Ajouter", (d, w) -> {
                    String v = name.getText().toString().trim();
                    if (!v.isEmpty()) createRoom(v);
                })
                .setNegativeButton("Annuler", null)
                .create();
        for (final String s : Defaults.ROOM_SUGGESTIONS) {
            TextView chip = Ui.chip(this, s, false, Ui.PRIMARY);
            chip.setOnClickListener(v -> {
                Ui.dismiss(dialog);
                createRoom(s);
            });
            chips.addView(chip);
        }
        dialog.show();
    }

    private void createRoom(String name) {
        Room r = new Room(insp.uniqueRoomName(name));
        insp.rooms.add(r);
        repo().save(insp);
        openRoom(r, true);
    }

    private void roomActions(final Room r) {
        String[] items = {"Renommer", "Dupliquer (sans les photos)", "Monter", "Descendre", "Supprimer"};
        Ui.choose(this, r.name, items, which -> {
            int idx = insp.rooms.indexOf(r);
            switch (which) {
                case 0:
                    Ui.prompt(this, "Renommer la pièce", "Nom de la pièce", r.name, Ui.textInput(), v -> {
                        r.name = v;
                        repo().save(insp);
                        refresh();
                    });
                    break;
                case 1:
                    Room copy = r.copyWithoutPhotos(insp.uniqueRoomName(r.name));
                    insp.rooms.add(idx + 1, copy);
                    repo().save(insp);
                    refresh();
                    break;
                case 2:
                    if (idx > 0) {
                        Collections.swap(insp.rooms, idx, idx - 1);
                        repo().save(insp);
                        refresh();
                    }
                    break;
                case 3:
                    if (idx >= 0 && idx < insp.rooms.size() - 1) {
                        Collections.swap(insp.rooms, idx, idx + 1);
                        repo().save(insp);
                        refresh();
                    }
                    break;
                case 4:
                    Ui.confirm(this, "Supprimer la pièce ?", "La pièce « " + r.name + " », ses éléments et ses photos "
                            + "seront supprimés.", "Supprimer", () -> {
                        insp.rooms.remove(r);
                        repo().deletePhotos(insp.id, r.allPhotos());
                        repo().save(insp);
                        refresh();
                    });
                    break;
                default:
                    break;
            }
        });
    }

    // --------------------------------------------------------------- Compteurs

    private LinearLayout metersCard() {
        LinearLayout card = Ui.card(this);
        card.addView(Ui.cardHeader(this, R.drawable.ic_meter, "Compteurs",
                insp.meters.isEmpty() ? null : String.valueOf(insp.meters.size())));
        if (insp.meters.isEmpty()) {
            card.addView(Ui.muted(this, "Électricité, gaz, eau : numéro (ou code EAN) et index relevé."));
        }
        for (int k = 0; k < insp.meters.size(); k++) {
            final Meter m = insp.meters.get(k);
            if (k > 0) card.addView(Ui.divider(this));
            StringBuilder sub = new StringBuilder();
            if (!m.number.trim().isEmpty()) sub.append(m.number.trim());
            if (!m.reading.trim().isEmpty()) {
                if (sub.length() > 0) sub.append(" · ");
                sub.append("Index ").append(m.reading.trim());
            }
            if (!m.photos.isEmpty()) {
                if (sub.length() > 0) sub.append(" · ");
                sub.append(Ui.plural(m.photos.size(), "photo", "photos"));
            }
            LinearLayout row = Ui.listRow(this, m.type, sub.length() == 0 ? "À compléter" : sub.toString(),
                    Ui.icon(this, R.drawable.ic_chevron_right, Ui.HINT, 24));
            row.setOnClickListener(v -> openMeter(m, false));
            card.addView(row);
        }
        if (!insp.locked) {
            Button add = Ui.button(this, "Ajouter un compteur", false, R.drawable.ic_add);
            add.setOnClickListener(v -> {
                Meter m = new Meter();
                m.type = nextMeterType();
                insp.meters.add(m);
                repo().save(insp);
                openMeter(m, true);
            });
            card.addView(add, Ui.marginTop(this, 10));
        }
        return card;
    }

    /** Propose électricité, puis gaz, puis eau… selon les compteurs déjà saisis. */
    private String nextMeterType() {
        for (String t : Defaults.METER_TYPES) {
            boolean used = false;
            for (Meter m : insp.meters) {
                if (m.type.equals(t)) used = true;
            }
            if (!used) return t;
        }
        return Defaults.METER_TYPES[0];
    }

    private void openMeter(Meter m, boolean isNew) {
        startActivity(intentFor(MeterActivity.class, insp.id)
                .putExtra(EXTRA_METER, m.id)
                .putExtra(EXTRA_NEW, isNew));
    }

    // -------------------------------------------------------------------- Clés

    private LinearLayout keysCard() {
        LinearLayout card = Ui.card(this);
        card.addView(Ui.cardHeader(this, R.drawable.ic_key, "Clés et accès",
                insp.keys.isEmpty() ? null : String.valueOf(insp.keys.size())));
        if (insp.keys.isEmpty()) {
            card.addView(Ui.muted(this, "Clés, badges et télécommandes remis au locataire, avec leurs photos."));
        }
        for (int k = 0; k < insp.keys.size(); k++) {
            final KeyItem key = insp.keys.get(k);
            if (k > 0) card.addView(Ui.divider(this));
            StringBuilder sub = new StringBuilder();
            if (!key.remarks.trim().isEmpty()) sub.append(key.remarks.trim());
            if (!key.photos.isEmpty()) {
                if (sub.length() > 0) sub.append(" · ");
                sub.append(Ui.plural(key.photos.size(), "photo", "photos"));
            }
            TextView qty = Ui.title(this, "× " + key.quantity);
            qty.setPadding(dp(8), 0, dp(4), 0);
            String title = key.description.trim().isEmpty() ? "Clés" : key.description.trim();
            LinearLayout row = Ui.listRow(this, title, sub.toString(), qty);
            row.setOnClickListener(v -> openKey(key, false));
            card.addView(row);
        }
        if (!insp.locked) {
            Button add = Ui.button(this, "Ajouter des clés", false, R.drawable.ic_add);
            add.setOnClickListener(v -> {
                KeyItem key = new KeyItem();
                insp.keys.add(key);
                repo().save(insp);
                openKey(key, true);
            });
            card.addView(add, Ui.marginTop(this, 10));
        }
        return card;
    }

    private void openKey(KeyItem key, boolean isNew) {
        startActivity(intentFor(KeyActivity.class, insp.id)
                .putExtra(EXTRA_KEY, key.id)
                .putExtra(EXTRA_NEW, isNew));
    }

    static int parseQuantity(String s, int def) {
        try {
            return Math.max(0, Integer.parseInt(s.trim()));
        } catch (NumberFormatException e) {
            return def;
        }
    }

    // --------------------------------------------------------------- Remarques

    private LinearLayout remarksCard() {
        LinearLayout card = Ui.card(this);
        card.addView(Ui.cardHeader(this, R.drawable.ic_notes, "Remarques générales", null));
        EditText e = Ui.input(this, "Propreté générale, détecteurs de fumée, travaux prévus…",
                insp.generalRemarks, Ui.multiLineInput());
        if (insp.locked) Ui.readOnly(e);
        else Ui.onChange(e, v -> insp.generalRemarks = v);
        card.addView(e, Ui.marginTop(this, 4));
        return card;
    }
}
