package be.edl.etatdeslieux.store;

import java.nio.charset.Charset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.ListIterator;
import java.util.Map;

import be.edl.etatdeslieux.model.Inspection;
import be.edl.etatdeslieux.model.MapUtil;
import be.edl.etatdeslieux.pdf.PdfReader;

/**
 * Réimportation des rapports PDF : chaque PDF généré contient, en pièce jointe, les données complètes de
 * l'état des lieux (JSON) ; les photos sont celles imprimées dans le PDF (chacune porte son nom).
 */
public final class PdfExchange {

    /** Nom du fichier joint au PDF. */
    public static final String FILE_NAME = "edl-donnees.json";
    public static final String MIME_TYPE = "application/json";
    public static final String DESCRIPTION = "Données de l'état des lieux, pour le réimporter dans l'application EDL";
    /** Version du format des données jointes. */
    public static final int FORMAT = 1;

    private static final String APPLICATION = "EDL";
    private static final Charset UTF8 = Charset.forName("UTF-8");
    private static final String NOT_EDL = "Ce PDF ne contient pas les données d'un état des lieux de l'application "
            + "EDL. Seuls les PDF générés par l'application (version 1.3 ou plus récente) peuvent être importés, "
            + "tels qu'ils ont été partagés ou enregistrés (pas une impression ou un scan).";

    private PdfExchange() {
    }

    /** Erreur d'import, avec un message destiné à l'utilisateur. */
    public static final class ImportException extends Exception {
        private static final long serialVersionUID = 1L;

        public ImportException(String message) {
            super(message);
        }
    }

    /** Résultat de la lecture d'un PDF. */
    public static final class Imported {
        /** L'état des lieux ; ses photos portent de nouveaux noms, ceux de {@link #photos}. */
        public final Inspection inspection;
        /** Photos JPEG à enregistrer, par nom. */
        public final Map<String, byte[]> photos;
        /** Photos mentionnées dans les données mais absentes du PDF (retirées de l'état des lieux). */
        public final int missingPhotos;

        Imported(Inspection inspection, Map<String, byte[]> photos, int missingPhotos) {
            this.inspection = inspection;
            this.photos = photos;
            this.missingPhotos = missingPhotos;
        }
    }

    /** Données à joindre au PDF de cet état des lieux. */
    public static byte[] exportData(Inspection insp) {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("application", APPLICATION);
        root.put("format", FORMAT);
        root.put("exportedAt", System.currentTimeMillis());
        root.put("inspection", insp.toMap());
        return Json.stringify(root).getBytes(UTF8);
    }

    /** Lit un PDF généré par l'application. */
    public static Imported read(byte[] pdf) throws ImportException {
        if (!looksLikePdf(pdf)) throw new ImportException("Ce fichier n'est pas un PDF.");
        PdfReader.Content content = PdfReader.read(pdf);
        if (content.data == null) {
            throw new ImportException(hasEnd(pdf) ? NOT_EDL : "Ce PDF est incomplet (téléchargement ou copie "
                    + "interrompus ?). Réessayez avec le fichier complet.");
        }
        if (content.dataFormat > FORMAT) throw new ImportException(newerVersion());

        Map<String, Object> root;
        try {
            root = Json.parseObject(new String(content.data, UTF8));
        } catch (IllegalArgumentException | StackOverflowError e) {
            throw new ImportException("Les données de l'état des lieux contenues dans ce PDF sont illisibles.");
        }
        if (!APPLICATION.equals(MapUtil.str(root, "application")) || !(root.get("inspection") instanceof Map)) {
            throw new ImportException(NOT_EDL);
        }
        if (MapUtil.integer(root, "format", 0) > FORMAT) throw new ImportException(newerVersion());

        @SuppressWarnings("unchecked")
        Inspection insp = Inspection.fromMap((Map<String, Object>) root.get("inspection"));
        // L'identifiant sert de nom de fichier : on n'accepte que la forme produite par l'application.
        if (!insp.id.matches("[A-Za-z0-9-]{1,64}")) insp.id = MapUtil.newId();

        // Les photos reçoivent de nouveaux noms : aucun nom de fichier ne vient du PDF.
        Map<String, byte[]> photos = new LinkedHashMap<>();
        int missing = 0;
        for (List<String> list : insp.photoLists()) {
            for (ListIterator<String> it = list.listIterator(); it.hasNext(); ) {
                byte[] jpeg = content.photos.get(it.next());
                if (jpeg == null) {
                    it.remove();
                    missing++;
                    continue;
                }
                String fresh = Repository.newPhotoName();
                it.set(fresh);
                photos.put(fresh, jpeg);
            }
        }
        return new Imported(insp, photos, missing);
    }

    /** L'en-tête « %PDF- » doit se trouver dans les 1024 premiers octets. */
    private static boolean looksLikePdf(byte[] b) {
        if (b == null) return false;
        for (int i = 0; i + 5 <= b.length && i < 1024; i++) {
            if (b[i] == '%' && b[i + 1] == 'P' && b[i + 2] == 'D' && b[i + 3] == 'F' && b[i + 4] == '-') return true;
        }
        return false;
    }

    /** Un PDF complet se termine par « %%EOF » (éventuellement suivi d'espaces). */
    private static boolean hasEnd(byte[] b) {
        for (int i = b.length - 5; i >= 0 && i >= b.length - 1024; i--) {
            if (b[i] == '%' && b[i + 1] == '%' && b[i + 2] == 'E' && b[i + 3] == 'O' && b[i + 4] == 'F') return true;
        }
        return false;
    }

    private static String newerVersion() {
        return "Ce PDF a été créé par une version plus récente de l'application EDL. "
                + "Installez la dernière version pour pouvoir l'importer.";
    }
}
