package be.edl.etatdeslieux;

import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

import be.edl.etatdeslieux.model.Condition;
import be.edl.etatdeslieux.model.Inspection;

/** Petits outils pour construire l'interface en code (couleurs, cartes, boutons, dialogues). */
final class Ui {

    static final int PRIMARY = 0xFF155E75;
    static final int PRIMARY_DARK = 0xFF0E4456;
    static final int PRIMARY_LIGHT = 0xFFE7F1F4;
    static final int BG = 0xFFF2F4F7;
    static final int CARD = 0xFFFFFFFF;
    static final int TEXT = 0xFF1F2937;
    static final int MUTED = 0xFF6B7280;
    static final int HINT = 0xFF9CA3AF;
    static final int BORDER = 0xFFE2E8F0;
    static final int DANGER = 0xFFB91C1C;
    static final int EXIT = 0xFFC2410C;
    static final int WHITE = 0xFFFFFFFF;

    static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;

    /** Rappel avec une valeur. */
    interface Callback<T> {
        void run(T value);
    }

    /** Rappel avec un entier (position choisie…). */
    interface IntCallback {
        void run(int value);
    }

    private Ui() {
    }

    static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    static int conditionColor(String condition) {
        return 0xFF000000 | Condition.color(condition);
    }

    // ------------------------------------------------------------ Fonds

    static GradientDrawable rounded(int color, float radiusPx, int strokeColor, int strokePx) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setCornerRadius(radiusPx);
        g.setColor(color);
        if (strokePx > 0) g.setStroke(strokePx, strokeColor);
        return g;
    }

    /** Effet d'appui (ondulation) limité à la forme du fond. */
    static Drawable ripple(Drawable content) {
        return new RippleDrawable(ColorStateList.valueOf(0x22000000), content, null);
    }

    /** Effet d'appui pour une ligne sans fond. */
    static Drawable rowRipple() {
        return new RippleDrawable(ColorStateList.valueOf(0x14000000), null, new ColorDrawable(WHITE));
    }

    // ------------------------------------------------------- Mise en page

    static LinearLayout vertical(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    static LinearLayout horizontal(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    static LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(MATCH, WRAP);
    }

    static LinearLayout.LayoutParams weight(float w) {
        return new LinearLayout.LayoutParams(0, WRAP, w);
    }

    static LinearLayout.LayoutParams marginTop(Context c, float topDp) {
        LinearLayout.LayoutParams lp = matchWrap();
        lp.topMargin = dp(c, topDp);
        return lp;
    }

    static View hspace(Context c, float widthDp) {
        View v = new View(c);
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(c, widthDp), 1));
        return v;
    }

    /** Écran défilant : fond gris clair et colonne de contenu. */
    static ScrollView scroll(Context c, LinearLayout content) {
        ScrollView sv = new ScrollView(c);
        sv.setBackgroundColor(BG);
        sv.setFillViewport(true);
        int p = dp(c, 12);
        content.setPadding(p, p, p, dp(c, 32));
        sv.addView(content, new FrameLayout.LayoutParams(MATCH, WRAP));
        return sv;
    }

    /** Carte blanche à coins arrondis. */
    static LinearLayout card(Context c) {
        LinearLayout card = vertical(c);
        card.setBackground(rounded(CARD, dp(c, 14), BORDER, dp(c, 1)));
        int p = dp(c, 16);
        card.setPadding(p, dp(c, 14), p, dp(c, 14));
        LinearLayout.LayoutParams lp = matchWrap();
        lp.bottomMargin = dp(c, 12);
        card.setLayoutParams(lp);
        return card;
    }

    /** Rend une carte cliquable (effet d'appui). */
    static void clickable(View card) {
        Context c = card.getContext();
        card.setBackground(ripple(rounded(CARD, dp(c, 14), BORDER, dp(c, 1))));
        card.setClickable(true);
        card.setFocusable(true);
    }

    static View divider(Context c) {
        View v = new View(c);
        v.setBackgroundColor(BORDER);
        v.setLayoutParams(new LinearLayout.LayoutParams(MATCH, Math.max(1, dp(c, 1))));
        return v;
    }

    // ------------------------------------------------------------- Textes

    static TextView text(Context c, CharSequence s, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return t;
    }

    static TextView title(Context c, CharSequence s) {
        return text(c, s, 18, TEXT, true);
    }

    static TextView body(Context c, CharSequence s) {
        return text(c, s, 15, TEXT, false);
    }

    static TextView muted(Context c, CharSequence s) {
        return text(c, s, 13, MUTED, false);
    }

    /** En-tête de carte : titre en couleur, éventuellement suivi d'un compteur. */
    static LinearLayout cardHeader(Context c, int iconRes, String title, String info) {
        LinearLayout row = horizontal(c);
        row.setPadding(0, 0, 0, dp(c, 6));
        if (iconRes != 0) {
            ImageView icon = icon(c, iconRes, PRIMARY, 20);
            row.addView(icon);
            row.addView(hspace(c, 8));
        }
        TextView t = text(c, title, 16, PRIMARY_DARK, true);
        row.addView(t, weight(1f));
        if (info != null && !info.isEmpty()) row.addView(text(c, info, 13, MUTED, false));
        return row;
    }

    /** Ligne de liste cliquable : titre, sous-titre et vue à droite. */
    static LinearLayout listRow(Context c, CharSequence title, CharSequence subtitle, View trailing) {
        LinearLayout row = horizontal(c);
        row.setBackground(rowRipple());
        row.setMinimumHeight(dp(c, 56));
        row.setPadding(0, dp(c, 8), 0, dp(c, 8));
        LinearLayout texts = vertical(c);
        texts.addView(text(c, title, 16, TEXT, true));
        if (subtitle != null && subtitle.length() > 0) {
            TextView s = muted(c, subtitle);
            s.setMaxLines(2);
            s.setEllipsize(TextUtils.TruncateAt.END);
            texts.addView(s);
        }
        row.addView(texts, weight(1f));
        if (trailing != null) row.addView(trailing);
        return row;
    }

    /** Pastille colorée (type d'état des lieux, état d'un élément…). */
    static TextView pill(Context c, String label, int color) {
        TextView t = text(c, label, 12, WHITE, true);
        t.setBackground(rounded(color, dp(c, 10), 0, 0));
        t.setPadding(dp(c, 9), dp(c, 3), dp(c, 9), dp(c, 3));
        t.setSingleLine(true);
        return t;
    }

    static TextView conditionPill(Context c, String condition) {
        return pill(c, Condition.shortLabel(condition), conditionColor(condition));
    }

    /** Puce sélectionnable. */
    static TextView chip(Context c, String label, boolean selected, int color) {
        TextView t = text(c, label, 14, selected ? WHITE : TEXT, selected);
        int r = dp(c, 18);
        t.setBackground(ripple(selected ? rounded(color, r, color, dp(c, 1)) : rounded(CARD, r, BORDER, dp(c, 1))));
        t.setPadding(dp(c, 14), dp(c, 8), dp(c, 14), dp(c, 8));
        t.setGravity(Gravity.CENTER);
        t.setClickable(true);
        return t;
    }

    // ------------------------------------------------------------ Boutons

    static Button button(Context c, String label, boolean primary) {
        Button b = new Button(c);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        b.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        int r = dp(c, 12);
        if (primary) {
            b.setTextColor(WHITE);
            b.setBackground(ripple(rounded(PRIMARY, r, PRIMARY, 0)));
        } else {
            b.setTextColor(PRIMARY);
            b.setBackground(ripple(rounded(CARD, r, PRIMARY, dp(c, 1.5f))));
        }
        b.setStateListAnimator(null);
        b.setMinHeight(dp(c, 48));
        b.setMinimumHeight(dp(c, 48));
        b.setPadding(dp(c, 14), 0, dp(c, 14), 0);
        return b;
    }

    static Button button(Context c, String label, boolean primary, int iconRes) {
        Button b = button(c, label, primary);
        if (iconRes != 0) {
            Drawable d = c.getDrawable(iconRes);
            if (d != null) {
                d = d.mutate();
                d.setTint(primary ? WHITE : PRIMARY);
                b.setCompoundDrawablesRelativeWithIntrinsicBounds(d, null, null, null);
                b.setCompoundDrawablePadding(dp(c, 8));
            }
        }
        return b;
    }

    /** Bouton « tuile » : icône au-dessus du libellé (boutons photo). */
    static Button tileButton(Context c, String label, int iconRes) {
        Button b = button(c, label, false);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        b.setPadding(dp(c, 4), dp(c, 10), dp(c, 4), dp(c, 8));
        b.setMinHeight(dp(c, 72));
        b.setMinimumHeight(dp(c, 72));
        Drawable d = c.getDrawable(iconRes);
        if (d != null) {
            d = d.mutate();
            d.setTint(PRIMARY);
            b.setCompoundDrawablesRelativeWithIntrinsicBounds(null, d, null, null);
            b.setCompoundDrawablePadding(dp(c, 4));
        }
        return b;
    }

    static ImageView icon(Context c, int res, int color, int sizeDp) {
        ImageView iv = new ImageView(c);
        iv.setImageResource(res);
        iv.setColorFilter(color);
        iv.setLayoutParams(new LinearLayout.LayoutParams(dp(c, sizeDp), dp(c, sizeDp)));
        return iv;
    }

    static ImageButton iconButton(Context c, int res, int color, String description) {
        ImageButton b = new ImageButton(c);
        b.setImageResource(res);
        b.setColorFilter(color);
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x22000000), null, null));
        b.setContentDescription(description);
        b.setScaleType(ImageView.ScaleType.CENTER);
        b.setLayoutParams(new LinearLayout.LayoutParams(dp(c, 44), dp(c, 44)));
        return b;
    }

    /** Bouton rond flottant. */
    static ImageButton fab(Context c, int iconRes, String description) {
        ImageButton b = new ImageButton(c);
        b.setImageResource(iconRes);
        b.setColorFilter(WHITE);
        GradientDrawable oval = new GradientDrawable();
        oval.setShape(GradientDrawable.OVAL);
        oval.setColor(PRIMARY);
        b.setBackground(ripple(oval));
        b.setElevation(dp(c, 6));
        b.setContentDescription(description);
        b.setScaleType(ImageView.ScaleType.CENTER);
        return b;
    }

    // ------------------------------------------------------------- Saisie

    static Drawable inputBackground(Context c) {
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_focused}, rounded(WHITE, dp(c, 10), PRIMARY, dp(c, 2)));
        s.addState(new int[]{}, rounded(0xFFF8FAFC, dp(c, 10), BORDER, dp(c, 1)));
        return s;
    }

    static EditText input(Context c, String hint, String value, int inputType) {
        EditText e = new EditText(c);
        e.setInputType(inputType);
        e.setHint(hint);
        e.setText(value);
        e.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        e.setTextColor(TEXT);
        e.setHintTextColor(HINT);
        e.setBackground(inputBackground(c));
        e.setPadding(dp(c, 12), dp(c, 11), dp(c, 12), dp(c, 11));
        if ((inputType & InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0) {
            e.setMinLines(3);
            e.setGravity(Gravity.TOP | Gravity.START);
        }
        return e;
    }

    static int textInput() {
        return InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES;
    }

    static int multiLineInput() {
        return InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                | InputType.TYPE_TEXT_FLAG_MULTI_LINE;
    }

    /** Rend un champ non modifiable (état des lieux verrouillé) en gardant un texte bien lisible. */
    static void readOnly(EditText e) {
        Context c = e.getContext();
        e.setFocusable(false);
        e.setFocusableInTouchMode(false);
        e.setCursorVisible(false);
        e.setKeyListener(null);
        e.setLongClickable(false);
        e.setBackground(rounded(0xFFF8FAFC, dp(c, 10), BORDER, dp(c, 1)));
        if (e.getText().length() == 0) e.setHint("—");
    }

    /** Bandeau affiché en haut des écrans d'un état des lieux verrouillé. */
    static LinearLayout lockBanner(Context c, Inspection insp) {
        LinearLayout box = horizontal(c);
        box.setBackground(rounded(0xFFFFF7E6, dp(c, 12), 0xFFF5C26B, dp(c, 1)));
        box.setPadding(dp(c, 14), dp(c, 10), dp(c, 14), dp(c, 10));
        box.addView(icon(c, R.drawable.ic_lock, 0xFFB45309, 22));
        box.addView(hspace(c, 10));
        String when = insp.lockedAt > 0
                ? " le " + new SimpleDateFormat("dd/MM/yyyy 'à' HH:mm", Locale.FRANCE).format(new Date(insp.lockedAt))
                : "";
        box.addView(text(c, "Verrouillé" + when + " : lecture seule, aucune modification possible.",
                14, 0xFF7C2D12, false), weight(1f));
        LinearLayout.LayoutParams lp = matchWrap();
        lp.bottomMargin = dp(c, 12);
        box.setLayoutParams(lp);
        return box;
    }

    /** Champ précédé de son libellé. */
    static LinearLayout field(Context c, String label, View input) {
        LinearLayout box = vertical(c);
        TextView l = text(c, label, 13, MUTED, false);
        l.setPadding(dp(c, 2), 0, 0, dp(c, 4));
        box.addView(l);
        box.addView(input, matchWrap());
        box.setLayoutParams(marginTop(c, 10));
        return box;
    }

    /** Appelle {@code cb} à chaque modification du texte. */
    static void onChange(EditText e, final Callback<String> cb) {
        e.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                cb.run(s.toString());
            }
        });
    }

    // ----------------------------------------------------------- Dialogues

    static void toast(Context c, String message) {
        Toast.makeText(c, message, Toast.LENGTH_LONG).show();
    }

    static void confirm(Context c, String title, String message, String okLabel, final Runnable onOk) {
        new AlertDialog.Builder(c)
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton(okLabel, (dialog, which) -> onOk.run())
                .setNegativeButton("Annuler", null)
                .show();
    }

    static void prompt(Context c, String title, String hint, String initial, int inputType,
                       final Callback<String> onOk) {
        final EditText e = input(c, hint, initial == null ? "" : initial, inputType);
        FrameLayout box = new FrameLayout(c);
        box.setPadding(dp(c, 20), dp(c, 8), dp(c, 20), 0);
        box.addView(e);
        AlertDialog d = new AlertDialog.Builder(c)
                .setTitle(title)
                .setView(box)
                .setPositiveButton("OK", (dialog, which) -> {
                    String v = e.getText().toString().trim();
                    if (!v.isEmpty()) onOk.run(v);
                })
                .setNegativeButton("Annuler", null)
                .create();
        showWithKeyboard(d);
        e.requestFocus();
        e.setSelection(e.getText().length());
    }

    static void showWithKeyboard(AlertDialog d) {
        Window w = d.getWindow();
        if (w != null) w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        d.show();
    }

    static void choose(Context c, String title, String[] items, final IntCallback cb) {
        new AlertDialog.Builder(c)
                .setTitle(title)
                .setItems(items, (dialog, which) -> cb.run(which))
                .show();
    }

    /** Choix rapide de l'état d'un élément ; renvoie la clé {@link Condition} (vide = non renseigné). */
    static void chooseCondition(Context c, String current, final Callback<String> cb) {
        final String[] keys = new String[Condition.ALL.length + 1];
        String[] labels = new String[keys.length];
        int checked = keys.length - 1;
        for (int i = 0; i < Condition.ALL.length; i++) {
            keys[i] = Condition.ALL[i];
            labels[i] = Condition.label(Condition.ALL[i]);
            if (Condition.ALL[i].equals(current)) checked = i;
        }
        keys[keys.length - 1] = Condition.NONE;
        labels[keys.length - 1] = "Non renseigné";
        new AlertDialog.Builder(c)
                .setTitle("État")
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    dialog.dismiss();
                    cb.run(keys[which]);
                })
                .setNegativeButton("Annuler", null)
                .show();
    }

    static AlertDialog progress(Context c, String message, TextView[] messageOut) {
        LinearLayout row = horizontal(c);
        int p = dp(c, 24);
        row.setPadding(p, p, p, p);
        ProgressBar bar = new ProgressBar(c);
        row.addView(bar, new LinearLayout.LayoutParams(dp(c, 36), dp(c, 36)));
        TextView t = body(c, message);
        t.setPadding(dp(c, 16), 0, 0, 0);
        row.addView(t, weight(1f));
        if (messageOut != null && messageOut.length > 0) messageOut[0] = t;
        AlertDialog d = new AlertDialog.Builder(c).setView(row).setCancelable(false).create();
        d.show();
        return d;
    }

    static void dismiss(Dialog d) {
        try {
            if (d != null && d.isShowing()) d.dismiss();
        } catch (RuntimeException ignored) {
            // fenêtre déjà fermée
        }
    }

    static String plural(int n, String one, String many) {
        return n + " " + (n > 1 ? many : one);
    }
}
