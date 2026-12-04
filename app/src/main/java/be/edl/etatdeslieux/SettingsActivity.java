package be.edl.etatdeslieux;

import android.os.Bundle;
import android.text.InputType;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Collections;
import java.util.List;

/** Réglages : éléments proposés par défaut et nom de la personne qui établit les états des lieux. */
public class SettingsActivity extends BaseActivity {

    private LinearLayout content;
    private List<String> elements;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setupActionBar("Réglages", null, true);
        content = Ui.vertical(this);
        setContentView(Ui.scroll(this, content));
        elements = Prefs.elements(this);
        build();
    }

    private void build() {
        content.removeAllViews();

        LinearLayout list = Ui.card(this);
        list.addView(Ui.cardHeader(this, R.drawable.ic_check, "Éléments proposés", String.valueOf(elements.size())));
        list.addView(Ui.muted(this, "Liste affichée quand vous ajoutez des éléments à une pièce. "
                + "Vous pouvez aussi saisir un élément personnalisé à tout moment."));
        for (int k = 0; k < elements.size(); k++) {
            final int index = k;
            String name = elements.get(k);
            if (k == 0) list.addView(Ui.vertical(this), Ui.marginTop(this, 6));
            else list.addView(Ui.divider(this));
            LinearLayout row = Ui.horizontal(this);
            row.setMinimumHeight(dp(48));
            TextView t = Ui.body(this, name);
            row.addView(t, Ui.weight(1f));
            ImageButton up = Ui.iconButton(this, R.drawable.ic_up, k > 0 ? Ui.MUTED : 0x33000000, "Monter");
            up.setOnClickListener(v -> move(index, index - 1));
            row.addView(up);
            ImageButton down = Ui.iconButton(this, R.drawable.ic_down,
                    k < elements.size() - 1 ? Ui.MUTED : 0x33000000, "Descendre");
            down.setOnClickListener(v -> move(index, index + 1));
            row.addView(down);
            ImageButton del = Ui.iconButton(this, R.drawable.ic_delete, Ui.DANGER, "Retirer");
            del.setOnClickListener(v -> {
                elements.remove(index);
                Prefs.setElements(this, elements);
                build();
            });
            row.addView(del);
            list.addView(row);
        }

        LinearLayout addRow = Ui.horizontal(this);
        final EditText input = Ui.input(this, "Nouvel élément (ex. : radiateur)", "", Ui.textInput());
        addRow.addView(input, Ui.weight(1f));
        addRow.addView(Ui.hspace(this, 8));
        Button add = Ui.button(this, "Ajouter", true);
        add.setOnClickListener(v -> {
            String s = input.getText().toString().trim();
            if (s.isEmpty()) return;
            elements.add(s);
            Prefs.setElements(this, elements);
            build();
        });
        addRow.addView(add);
        list.addView(addRow, Ui.marginTop(this, 12));

        Button reset = Ui.button(this, "Rétablir la liste d'origine", false);
        reset.setOnClickListener(v -> Ui.confirm(this, "Rétablir la liste ?",
                "Sol, mur, plafond, porte, lit, garde-robe, bureau, chaise, table, évier, WC, douche, escalier.",
                "Rétablir", () -> {
                    Prefs.resetElements(this);
                    elements = Prefs.elements(this);
                    build();
                }));
        list.addView(reset, Ui.marginTop(this, 10));
        content.addView(list);

        LinearLayout who = Ui.card(this);
        who.addView(Ui.cardHeader(this, R.drawable.ic_edit, "Établi par", null));
        who.addView(Ui.muted(this, "Nom pré-rempli dans chaque nouvel état des lieux (vous, votre agence…)."));
        EditText name = Ui.input(this, "Nom", Prefs.inspector(this),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        Ui.onChange(name, v -> Prefs.setInspector(this, v));
        who.addView(name, Ui.marginTop(this, 10));
        content.addView(who);

        // Texte imprimé avant « Le bien »
        LinearLayout intro = Ui.card(this);
        intro.addView(Ui.cardHeader(this, R.drawable.ic_pdf, "Texte d'introduction du PDF", null));
        intro.addView(Ui.muted(this, "Imprimé en haut du rapport, juste avant « Le bien » : coordonnées de votre "
                + "agence, référence du bail, mention particulière… Laissez vide pour ne rien imprimer."));
        EditText introText = Ui.input(this, "Texte d'introduction (facultatif)", Prefs.pdfIntro(this),
                Ui.multiLineInput());
        Ui.onChange(introText, v -> Prefs.setPdfIntro(this, v));
        intro.addView(introText, Ui.marginTop(this, 10));
        content.addView(intro);

        // Texte au-dessus des signatures
        LinearLayout sign = Ui.card(this);
        sign.addView(Ui.cardHeader(this, R.drawable.ic_edit, "Texte de la signature", null));
        sign.addView(Ui.muted(this, "Remplace le texte imprimé au-dessus des cadres de signature "
                + "(la ligne « Fait à …, le … » reste affichée). Laissez vide pour ne rien imprimer."));
        EditText signText = Ui.input(this, "Texte au-dessus des signatures", Prefs.signatureText(this),
                Ui.multiLineInput());
        signText.setMinLines(4);
        Ui.onChange(signText, v -> Prefs.setSignatureText(this, v));
        sign.addView(signText, Ui.marginTop(this, 10));
        Button resetSign = Ui.button(this, "Rétablir le texte par défaut", false);
        resetSign.setOnClickListener(v -> {
            Prefs.resetSignatureText(this);
            build();
        });
        sign.addView(resetSign, Ui.marginTop(this, 10));
        TextView frozen = Ui.muted(this, "Les états des lieux verrouillés gardent les textes en vigueur au moment "
                + "de leur verrouillage.");
        frozen.setPadding(0, dp(8), 0, 0);
        sign.addView(frozen);
        content.addView(sign);

        LinearLayout about = Ui.card(this);
        about.addView(Ui.cardHeader(this, R.drawable.ic_info, "À propos", null));
        about.addView(Ui.muted(this, "EDL — états des lieux d'entrée et de sortie, version 1.3.\n"
                + "Les données et les photos restent sur ce téléphone. Les PDF se partagent, s'impriment "
                + "ou s'enregistrent depuis l'écran du rapport ; les signatures se font sur papier.\n"
                + "Chaque PDF contient aussi les données de l'état des lieux : il peut être réimporté "
                + "(accueil › Importer un PDF, ou « Partager » › EDL depuis une autre application)."));
        content.addView(about);
    }

    private void move(int from, int to) {
        if (to < 0 || to >= elements.size()) return;
        Collections.swap(elements, from, to);
        Prefs.setElements(this, elements);
        build();
    }
}
