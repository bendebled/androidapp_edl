package be.edl.etatdeslieux;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import be.edl.etatdeslieux.model.Defaults;
import be.edl.etatdeslieux.pdf.ReportBuilder;

/** Réglages de l'application (liste d'éléments proposés, nom de la personne qui établit l'état des lieux). */
final class Prefs {

    private static final String FILE = "edl_settings";
    private static final String KEY_ELEMENTS = "default_elements";
    private static final String KEY_INSPECTOR = "inspector";
    private static final String KEY_PDF_INTRO = "pdf_intro";
    private static final String KEY_SIGNATURE_TEXT = "signature_text";
    private static final String KEY_WIDE_HINT = "wide_angle_hint_shown";
    private static final String KEY_MEDIA_ASKED = "media_permission_asked";

    private Prefs() {
    }

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    /** Éléments proposés lors de l'ajout d'éléments à une pièce. */
    static List<String> elements(Context c) {
        String raw = sp(c).getString(KEY_ELEMENTS, null);
        if (raw == null) return new ArrayList<>(Arrays.asList(Defaults.ELEMENTS));
        List<String> out = new ArrayList<>();
        for (String s : raw.split("\n")) {
            if (!s.trim().isEmpty()) out.add(s.trim());
        }
        return out;
    }

    static void setElements(Context c, List<String> list) {
        StringBuilder sb = new StringBuilder();
        for (String s : list) {
            String v = s.replace('\n', ' ').trim();
            if (v.isEmpty()) continue;
            if (sb.length() > 0) sb.append('\n');
            sb.append(v);
        }
        sp(c).edit().putString(KEY_ELEMENTS, sb.toString()).apply();
    }

    static void resetElements(Context c) {
        sp(c).edit().remove(KEY_ELEMENTS).apply();
    }

    static String inspector(Context c) {
        return sp(c).getString(KEY_INSPECTOR, "");
    }

    static void setInspector(Context c, String name) {
        sp(c).edit().putString(KEY_INSPECTOR, name == null ? "" : name.trim()).apply();
    }

    /** Texte imprimé dans le PDF avant la section « Le bien » (vide par défaut). */
    static String pdfIntro(Context c) {
        return sp(c).getString(KEY_PDF_INTRO, "");
    }

    static void setPdfIntro(Context c, String text) {
        sp(c).edit().putString(KEY_PDF_INTRO, text == null ? "" : text).apply();
    }

    /** Texte imprimé au-dessus des cadres de signature (texte par défaut tant qu'il n'a pas été modifié). */
    static String signatureText(Context c) {
        return sp(c).getString(KEY_SIGNATURE_TEXT, ReportBuilder.DEFAULT_SIGNATURE_TEXT);
    }

    static void setSignatureText(Context c, String text) {
        sp(c).edit().putString(KEY_SIGNATURE_TEXT, text == null ? "" : text).apply();
    }

    static void resetSignatureText(Context c) {
        sp(c).edit().remove(KEY_SIGNATURE_TEXT).apply();
    }

    static boolean wideAngleHintShown(Context c) {
        return sp(c).getBoolean(KEY_WIDE_HINT, false);
    }

    static void setWideAngleHintShown(Context c) {
        sp(c).edit().putBoolean(KEY_WIDE_HINT, true).apply();
    }

    static boolean mediaPermissionAsked(Context c) {
        return sp(c).getBoolean(KEY_MEDIA_ASKED, false);
    }

    static void setMediaPermissionAsked(Context c) {
        sp(c).edit().putBoolean(KEY_MEDIA_ASKED, true).apply();
    }

    /** Textes du PDF : ceux figés au verrouillage, sinon ceux des Réglages. */
    static ReportBuilder.Options reportOptions(Context c, be.edl.etatdeslieux.model.Inspection insp) {
        ReportBuilder.Options o = new ReportBuilder.Options();
        if (insp.locked) {
            o.intro = insp.frozenIntro;
            o.signatureText = insp.frozenSignature;
        } else {
            o.intro = pdfIntro(c);
            o.signatureText = signatureText(c);
        }
        return o;
    }
}
