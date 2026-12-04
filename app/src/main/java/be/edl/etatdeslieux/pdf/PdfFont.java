package be.edl.etatdeslieux.pdf;

/**
 * Les polices standard PDF (aucun fichier de police à embarquer), en codage WinAnsi
 * qui couvre tous les caractères du français (é, è, à, ç, œ, €, « »…).
 */
public enum PdfFont {

    REGULAR("F1", "Helvetica", false),
    BOLD("F2", "Helvetica-Bold", true),
    ITALIC("F3", "Helvetica-Oblique", false),
    BOLD_ITALIC("F4", "Helvetica-BoldOblique", true);

    final String resourceName;
    final String baseFont;
    private final boolean bold;

    PdfFont(String resourceName, String baseFont, boolean bold) {
        this.resourceName = resourceName;
        this.baseFont = baseFont;
        this.bold = bold;
    }

    /** Largeur du texte en points. */
    public float width(String s, float size) {
        if (s == null || s.isEmpty()) return 0f;
        short[] widths = bold ? Metrics.HELVETICA_BOLD : Metrics.HELVETICA;
        int total = 0;
        for (int i = 0; i < s.length(); ) {
            int cp = s.codePointAt(i);
            i += Character.charCount(cp);
            int code = encode(cp);
            int w = widths[code - 32];
            total += w > 0 ? w : 500;
        }
        return total * size / 1000f;
    }

    /** Code WinAnsi (32..255) d'un caractère Unicode ; « ? » s'il n'existe pas. */
    static int encode(int cp) {
        if (cp >= 0x20 && cp <= 0x7E) return cp;
        if (cp >= 0xA0 && cp <= 0xFF) return cp;
        switch (cp) {
            case 0x20AC: return 0x80; // €
            case 0x201A: return 0x82;
            case 0x0192: return 0x83;
            case 0x201E: return 0x84;
            case 0x2026: return 0x85; // …
            case 0x2020: return 0x86;
            case 0x2021: return 0x87;
            case 0x02C6: return 0x88;
            case 0x2030: return 0x89;
            case 0x0160: return 0x8A;
            case 0x2039: return 0x8B;
            case 0x0152: return 0x8C; // Œ
            case 0x017D: return 0x8E;
            case 0x2018: return 0x91;
            case 0x2019: return 0x92; // ’
            case 0x201C: return 0x93;
            case 0x201D: return 0x94;
            case 0x2022: return 0x95; // •
            case 0x2013: return 0x96; // –
            case 0x2014: return 0x97; // —
            case 0x02DC: return 0x98;
            case 0x2122: return 0x99;
            case 0x0161: return 0x9A;
            case 0x203A: return 0x9B;
            case 0x0153: return 0x9C; // œ
            case 0x017E: return 0x9E;
            case 0x0178: return 0x9F;
            // Équivalences pratiques
            case 0x09: // tabulation
            case 0x2002:
            case 0x2003:
            case 0x2009:
                return 0x20;
            case 0x202F: // espace fine insécable
            case 0x2007:
                return 0xA0;
            case 0x2010:
            case 0x2011:
            case 0x2212:
                return '-';
            case 0x2032:
                return '\'';
            case 0x2033:
                return '"';
            default:
                return '?';
        }
    }

    /** Largeurs (1/1000 em) des caractères 32 à 255 en WinAnsi, d'après les métriques AFM d'Adobe. */
    private static final class Metrics {
        static final short[] HELVETICA = {
                278, 278, 355, 556, 556, 889, 667, 191, 333, 333, 389, 584, 278, 333, 278, 278,
                556, 556, 556, 556, 556, 556, 556, 556, 556, 556, 278, 278, 584, 584, 584, 556,
                1015, 667, 667, 722, 722, 667, 611, 778, 722, 278, 500, 667, 556, 833, 722, 778,
                667, 778, 722, 667, 611, 722, 667, 944, 667, 667, 611, 278, 278, 278, 469, 556,
                333, 556, 556, 500, 556, 556, 278, 556, 556, 222, 222, 500, 222, 833, 556, 556,
                556, 556, 333, 500, 278, 556, 500, 722, 500, 500, 500, 334, 260, 334, 584, 350,
                556, 0, 222, 556, 333, 1000, 556, 556, 333, 1000, 667, 333, 1000, 0, 611, 0,
                0, 222, 222, 333, 333, 350, 556, 1000, 333, 1000, 500, 333, 944, 0, 500, 667,
                278, 333, 556, 556, 556, 556, 260, 556, 333, 737, 370, 556, 584, 333, 737, 333,
                400, 584, 333, 333, 333, 556, 537, 278, 333, 333, 365, 556, 834, 834, 834, 611,
                667, 667, 667, 667, 667, 667, 1000, 722, 667, 667, 667, 667, 278, 278, 278, 278,
                722, 722, 778, 778, 778, 778, 778, 584, 778, 722, 722, 722, 722, 667, 667, 611,
                556, 556, 556, 556, 556, 556, 889, 500, 556, 556, 556, 556, 278, 278, 278, 278,
                556, 556, 556, 556, 556, 556, 556, 584, 611, 556, 556, 556, 556, 500, 556, 500
        };

        static final short[] HELVETICA_BOLD = {
                278, 333, 474, 556, 556, 889, 722, 238, 333, 333, 389, 584, 278, 333, 278, 278,
                556, 556, 556, 556, 556, 556, 556, 556, 556, 556, 333, 333, 584, 584, 584, 611,
                975, 722, 722, 722, 722, 667, 611, 778, 722, 278, 556, 722, 611, 833, 722, 778,
                667, 778, 722, 667, 611, 722, 667, 944, 667, 667, 611, 333, 278, 333, 584, 556,
                333, 556, 611, 556, 611, 556, 333, 611, 611, 278, 278, 556, 278, 889, 611, 611,
                611, 611, 389, 556, 333, 611, 556, 778, 556, 556, 500, 389, 280, 389, 584, 350,
                556, 0, 278, 556, 500, 1000, 556, 556, 333, 1000, 667, 333, 1000, 0, 611, 0,
                0, 278, 278, 500, 500, 350, 556, 1000, 333, 1000, 556, 333, 944, 0, 500, 667,
                278, 333, 556, 556, 556, 556, 280, 556, 333, 737, 370, 556, 584, 333, 737, 333,
                400, 584, 333, 333, 333, 611, 556, 278, 333, 333, 365, 556, 834, 834, 834, 611,
                722, 722, 722, 722, 722, 722, 1000, 722, 667, 667, 667, 667, 278, 278, 278, 278,
                722, 722, 778, 778, 778, 778, 778, 584, 778, 722, 722, 722, 722, 667, 667, 611,
                556, 556, 556, 556, 556, 556, 889, 556, 556, 556, 556, 556, 278, 278, 278, 278,
                611, 611, 611, 611, 611, 611, 611, 584, 611, 611, 611, 611, 611, 556, 611, 556
        };
    }
}
