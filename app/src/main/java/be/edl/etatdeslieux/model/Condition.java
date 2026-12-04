package be.edl.etatdeslieux.model;

/**
 * États possibles d'un élément, du meilleur au pire.
 * La valeur stockée est une courte clé (ex. "bon") ; une chaîne vide signifie « non renseigné ».
 */
public final class Condition {

    public static final String NONE = "";
    public static final String NEUF = "neuf";
    public static final String BON = "bon";
    public static final String USAGE = "usage";
    public static final String MAUVAIS = "mauvais";
    public static final String HORS_SERVICE = "hs";

    /** Tous les états, du meilleur au pire. */
    public static final String[] ALL = {NEUF, BON, USAGE, MAUVAIS, HORS_SERVICE};

    private Condition() {
    }

    public static String label(String c) {
        if (NEUF.equals(c)) return "Neuf";
        if (BON.equals(c)) return "Bon état";
        if (USAGE.equals(c)) return "État d'usage";
        if (MAUVAIS.equals(c)) return "Mauvais état";
        if (HORS_SERVICE.equals(c)) return "Hors service";
        return "Non renseigné";
    }

    /** Libellé court pour les petites pastilles. */
    public static String shortLabel(String c) {
        if (NEUF.equals(c)) return "Neuf";
        if (BON.equals(c)) return "Bon";
        if (USAGE.equals(c)) return "Usagé";
        if (MAUVAIS.equals(c)) return "Mauvais";
        if (HORS_SERVICE.equals(c)) return "H.S.";
        return "À évaluer";
    }

    /** Couleur associée, au format 0xRRGGBB (sans alpha). */
    public static int color(String c) {
        if (NEUF.equals(c)) return 0x0F766E;
        if (BON.equals(c)) return 0x15803D;
        if (USAGE.equals(c)) return 0xA16207;
        if (MAUVAIS.equals(c)) return 0xC2410C;
        if (HORS_SERVICE.equals(c)) return 0xB91C1C;
        return 0x9CA3AF;
    }

    /** 0 = neuf … 4 = hors service ; -1 = non renseigné. */
    public static int rank(String c) {
        for (int i = 0; i < ALL.length; i++) {
            if (ALL[i].equals(c)) return i;
        }
        return -1;
    }

    public static boolean isSet(String c) {
        return rank(c) >= 0;
    }

    /** Vrai si l'état {@code now} est moins bon que l'état {@code before} (les deux renseignés). */
    public static boolean isWorse(String now, String before) {
        int a = rank(now);
        int b = rank(before);
        return a >= 0 && b >= 0 && a > b;
    }
}
