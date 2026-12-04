package be.edl.etatdeslieux.pdf;

import java.io.IOException;
import java.io.OutputStream;
import java.text.Normalizer;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import be.edl.etatdeslieux.model.Condition;
import be.edl.etatdeslieux.model.Element;
import be.edl.etatdeslieux.model.Inspection;
import be.edl.etatdeslieux.model.KeyItem;
import be.edl.etatdeslieux.model.Meter;
import be.edl.etatdeslieux.model.Party;
import be.edl.etatdeslieux.model.Room;
import be.edl.etatdeslieux.store.PdfExchange;

/**
 * Met en page le rapport PDF d'un état des lieux.
 * Les signatures ne sont pas faites dans l'application : le PDF prévoit des cadres de signature
 * à compléter à la main après impression. Les étiquettes « Photo N » et le résumé des pièces sont des liens internes.
 * Le PDF contient aussi, en pièce jointe, les données de l'état des lieux pour sa réimportation ({@link PdfExchange}).
 */
public final class ReportBuilder {

    /** Fournit les photos (JPEG) à partir de leur nom de fichier. */
    public interface PhotoSource {
        /** @return les octets JPEG, ou null si la photo est introuvable */
        byte[] load(String photoName);
    }

    /** Suivi de l'avancement (chargement des photos). */
    public interface Progress {
        void onPhoto(int done, int total);
    }

    /** Texte imprimé par défaut au-dessus des cadres de signature. */
    public static final String DEFAULT_SIGNATURE_TEXT = "Le présent état des lieux a été établi contradictoirement "
            + "entre les parties, qui en reconnaissent l'exactitude. Il fait partie intégrante du contrat de bail "
            + "et est établi en autant d'exemplaires originaux que de parties, chacune reconnaissant avoir reçu le sien.";

    /** Textes personnalisables du rapport (définis dans les Réglages de l'application). */
    public static final class Options {
        /** Texte placé avant la section « Le bien » (vide = aucun). */
        public String intro = "";
        /** Texte placé au-dessus des cadres de signature (vide = aucun). */
        public String signatureText = DEFAULT_SIGNATURE_TEXT;
    }

    // Couleurs
    private static final int PRIMARY = 0x155E75;
    private static final int PRIMARY_DARK = 0x0E4456;
    private static final int PRIMARY_LIGHT = 0xE7F1F4;
    private static final int BAND_TEXT = 0xCFE7EE;
    private static final int TEXT = 0x1F2937;
    private static final int MUTED = 0x6B7280;
    private static final int BORDER = 0xCBD5E1;
    private static final int HEADER_BG = 0xF1F5F9;
    private static final int PHOTO_BG = 0xF3F4F6;
    private static final int WORSE_BG = 0xFDECEC;
    private static final int WHITE = 0xFFFFFF;

    // Mise en page (points)
    private static final float MARGIN = 40f;
    private static final float TOP = 52f;
    private static final float FOOTER = 60f;
    private static final float PAD_H = 5f;
    private static final float PAD_V = 4f;
    private static final float HEADER_H = 18f;

    private static final PdfFont REGULAR = PdfFont.REGULAR;
    private static final PdfFont BOLD = PdfFont.BOLD;
    private static final PdfFont ITALIC = PdfFont.ITALIC;

    private final Inspection insp;
    private final Options options;
    private final PhotoSource photos;
    private final Progress progress;
    private final PdfDoc doc = new PdfDoc();
    private final float pageW = doc.width();
    private final float pageH = doc.height();
    private final float left = MARGIN;
    private final float right = pageW - MARGIN;
    private final float width = right - left;
    private final float bottom = pageH - FOOTER;
    private final Map<String, Integer> photoNumbers = new HashMap<>();
    private int photosTotal;
    private int photosDone;
    private float y;
    /** Numéros de page du résumé des pièces, écrits une fois la mise en page terminée : {page, x, ligne, pièce}. */
    private final List<float[]> pageRefs = new ArrayList<>();

    private static final float TAG_GAP = 4f;

    private ReportBuilder(Inspection insp, Options options, PhotoSource photos, Progress progress) {
        this.insp = insp;
        this.options = options == null ? new Options() : options;
        this.photos = photos;
        this.progress = progress;
    }

    /**
     * Génère le PDF de l'état des lieux dans {@code out}.
     * @return les liens internes du document (étiquettes photo, résumé des pièces…), utilisés par la visionneuse
     */
    public static List<PdfDoc.Link> write(Inspection insp, Options options, PhotoSource photos, Progress progress,
                                          OutputStream out) throws IOException {
        ReportBuilder b = new ReportBuilder(insp, options, photos, progress);
        b.build();
        // Données complètes de l'état des lieux, pour pouvoir réimporter le PDF dans l'application.
        b.doc.attach(PdfExchange.FILE_NAME, PdfExchange.MIME_TYPE, PdfExchange.DESCRIPTION,
                PdfExchange.exportData(insp), PdfExchange.FORMAT);
        b.doc.write(out);
        return b.doc.resolvedLinks();
    }

    /** Nom de fichier proposé, ex. « EDL_entree_Rue-de-la-Loi-16_2026-12-03.pdf ». */
    public static String suggestedFileName(Inspection i) {
        StringBuilder sb = new StringBuilder("EDL_").append(i.isExit() ? "sortie" : "entree");
        String place = slug(i.street.trim().isEmpty() ? i.city : i.street);
        if (!place.isEmpty()) sb.append('_').append(place);
        String[] d = i.date.split("/");
        if (d.length == 3) sb.append('_').append(d[2].trim()).append('-').append(d[1].trim()).append('-').append(d[0].trim());
        return sb.append(".pdf").toString();
    }

    private static String slug(String s) {
        String n = Normalizer.normalize(s == null ? "" : s, Normalizer.Form.NFD);
        StringBuilder sb = new StringBuilder();
        boolean dash = false;
        for (int i = 0; i < n.length() && sb.length() < 40; i++) {
            char c = n.charAt(i);
            if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9')) {
                sb.append(c);
                dash = false;
            } else if (Character.getType(c) == Character.NON_SPACING_MARK) {
                // accent retiré
            } else if (!dash && sb.length() > 0) {
                sb.append('-');
                dash = true;
            }
        }
        while (sb.length() > 0 && sb.charAt(sb.length() - 1) == '-') sb.setLength(sb.length() - 1);
        return sb.toString();
    }

    // ====================================================================== Plan

    private void build() {
        numberPhotos();
        doc.setInfo(clean(insp.titleLabel() + " - " + insp.displayTitle()), clean(insp.inspector),
                clean(insp.titleLabel()));
        doc.newPage();
        titleBand();
        sectionIntro();
        sectionProperty();
        sectionParties();
        sectionMeters();
        sectionKeys();
        sectionRooms();
        sectionDegradations();
        sectionRemarks();
        sectionSignatures();
        fillPageRefs();
        footers();
    }

    private void numberPhotos() {
        int n = 0;
        List<String> all = new ArrayList<>();
        for (Meter m : insp.meters) all.addAll(m.photos);
        for (KeyItem k : insp.keys) all.addAll(k.photos);
        for (Room r : insp.rooms) all.addAll(r.allPhotos());
        for (String p : all) {
            if (!photoNumbers.containsKey(p)) photoNumbers.put(p, ++n);
        }
        photosTotal = all.size();
    }

    // ================================================================ Sections

    private void titleBand() {
        float bandH = 94f;
        doc.fillRect(0, 0, pageW, bandH, PRIMARY);
        String title = insp.isExit() ? "ÉTAT DES LIEUX DE SORTIE" : "ÉTAT DES LIEUX D'ENTRÉE";
        doc.text(left, 44, BOLD, 21, WHITE, title);

        String address = clean(insp.fullAddress());
        if (address.isEmpty()) address = "Adresse du bien non renseignée";
        List<String> lines = wrap(address, REGULAR, 11, width - 150);
        float ly = 65;
        for (int i = 0; i < lines.size() && i < 2; i++) {
            doc.text(left, ly, REGULAR, 11, BAND_TEXT, lines.get(i));
            ly += 13.5f;
        }
        String date = insp.date.trim().isEmpty() ? "Date : ___ / ___ / ______" : "Date : " + clean(insp.date);
        rightText(right, 41, BOLD, 10.5f, WHITE, date);
        if (!insp.time.trim().isEmpty()) rightText(right, 56, REGULAR, 9.5f, BAND_TEXT, "Heure : " + clean(insp.time));

        y = bandH + 14;
        if (insp.hasEntryComparison()) {
            String src = insp.sourceDate.trim().isEmpty() ? "" : " du " + insp.sourceDate.trim();
            paragraph("Établi à partir de l'état des lieux d'entrée" + src + ". Pour chaque élément, l'état constaté "
                    + "à l'entrée est rappelé à côté de l'état constaté à la sortie ; les éléments dégradés "
                    + "sont surlignés.", ITALIC, 8.5f, MUTED);
        }
    }

    /** Texte libre (Réglages) imprimé avant la section « Le bien ». */
    private void sectionIntro() {
        String text = clean(options.intro).trim();
        if (text.isEmpty()) return;
        y += 6;
        paragraph(text, REGULAR, 9.5f, TEXT);
        y += 2;
    }

    private void sectionProperty() {
        sectionTitle("Le bien");
        keyValue("Adresse", insp.fullAddress().isEmpty() ? "—" : insp.fullAddress());
        if (!insp.propertyType.trim().isEmpty()) keyValue("Type de bien", insp.propertyType);
        if (!insp.propertyDetails.trim().isEmpty()) keyValue("Description", insp.propertyDetails);
        String when = insp.date.trim().isEmpty() ? "—" : insp.date.trim();
        if (!insp.time.trim().isEmpty()) when += " à " + insp.time.trim();
        keyValue("Date de l'état des lieux", when);
        if (!insp.inspector.trim().isEmpty()) keyValue("Établi par", insp.inspector);
        int rooms = insp.rooms.size();
        keyValue("Contenu du rapport", plural(rooms, "pièce", "pièces") + ", "
                + plural(insp.elementCount(), "élément", "éléments") + ", "
                + plural(insp.photoCount(), "photo", "photos"));
    }

    private void sectionParties() {
        sectionTitle("Les parties");
        float gap = 14f;
        float bw = (width - gap) / 2f;
        List<String> titles = new ArrayList<>();
        List<List<Line>> contents = new ArrayList<>();
        titles.add("BAILLEUR");
        contents.add(partyLines(insp.landlord, bw - 2 * 10f));
        int n = insp.tenants.size();
        for (int k = 0; k < n; k++) {
            titles.add(n == 1 ? "LOCATAIRE" : "LOCATAIRE " + (k + 1));
            contents.add(partyLines(insp.tenants.get(k), bw - 2 * 10f));
        }
        for (int k = 0; k < titles.size(); k += 2) {
            List<Line> a = contents.get(k);
            List<Line> b = k + 1 < titles.size() ? contents.get(k + 1) : null;
            float h = 22f + Math.max(height(a), b == null ? 0f : height(b)) + 6f;
            if (y + h > bottom) newPage();
            partyBox(left, y, bw, h, titles.get(k), a);
            if (b != null) partyBox(left + bw + gap, y, bw, h, titles.get(k + 1), b);
            y += h + 8;
        }
        y -= 4;
    }

    private List<Line> partyLines(Party p, float maxW) {
        List<Line> out = new ArrayList<>();
        field(out, "Nom et prénom / société", p.name, maxW, BOLD);
        field(out, "Adresse", p.address, maxW, REGULAR);
        field(out, "Téléphone", p.phone, maxW, REGULAR);
        field(out, "E-mail", p.email, maxW, REGULAR);
        return out;
    }

    private void field(List<Line> out, String label, String value, float maxW, PdfFont font) {
        out.add(Line.text(label, REGULAR, 7f, MUTED));
        String v = clean(value).trim();
        if (v.isEmpty()) {
            out.add(Line.blank(14f));
        } else {
            for (String s : wrap(v, font, 9.5f, maxW)) out.add(Line.text(s, font, 9.5f, TEXT));
        }
        out.add(Line.gap(3f));
    }

    private void partyBox(float x, float top, float w, float h, String title, List<Line> lines) {
        doc.fillRect(x, top, w, 18f, PRIMARY_LIGHT);
        doc.strokeRect(x, top, w, h, BORDER, 0.7f);
        doc.text(x + 10, top + 12.5f, BOLD, 8.5f, PRIMARY_DARK, title);
        float ly = top + 22f;
        for (Line l : lines) {
            drawLine(l, x + 10, ly, w - 20);
            ly += l.height;
        }
    }

    private void sectionMeters() {
        if (insp.meters.isEmpty()) return;
        sectionTitle("Compteurs");
        boolean cmp = insp.hasEntryComparison();
        String[] head;
        float[] w;
        if (cmp) {
            head = new String[]{"Compteur", "N° compteur / EAN", "Index entrée", "Index sortie", "Observations"};
            w = cols(0.16f, 0.24f, 0.17f, 0.17f, 0.26f);
        } else {
            head = new String[]{"Compteur", "N° compteur / EAN", "Index relevé", "Observations"};
            w = cols(0.18f, 0.27f, 0.22f, 0.33f);
        }
        startTable(head, w);
        List<PhotoItem> pics = new ArrayList<>();
        for (Meter m : insp.meters) {
            List<List<Line>> cells = new ArrayList<>();
            cells.add(cellLines(m.type, BOLD, 9, TEXT, w[0]));
            cells.add(cellLines(m.number, REGULAR, 9, TEXT, w[1]));
            int c = 2;
            if (cmp) cells.add(cellLines(m.entryReading, REGULAR, 9, TEXT, w[c++]));
            cells.add(cellLines(m.reading, cmp ? BOLD : REGULAR, 9, TEXT, w[c++]));
            List<Line> obs = cellLines(m.remarks, ITALIC, 8.5f, TEXT, w[c]);
            addPhotoRefs(obs, m.photos, w[c]);
            cells.add(obs);
            tableRow(w, cells, -1, head);
            for (String p : m.photos) pics.add(new PhotoItem(p, "Photo " + num(p) + " — Compteur " + m.type));
        }
        if (!pics.isEmpty()) {
            y += 8;
            photoGrid(pics);
        }
    }

    private void sectionKeys() {
        if (insp.keys.isEmpty()) return;
        sectionTitle("Clés et accès remis");
        String[] head = {"Désignation", "Nombre", "Observations"};
        float[] w = cols(0.45f, 0.13f, 0.42f);
        startTable(head, w);
        List<PhotoItem> pics = new ArrayList<>();
        for (KeyItem k : insp.keys) {
            List<List<Line>> cells = new ArrayList<>();
            cells.add(cellLines(k.description, BOLD, 9, TEXT, w[0]));
            cells.add(cellLines(Integer.toString(k.quantity), REGULAR, 9, TEXT, w[1]));
            List<Line> obs = cellLines(k.remarks, ITALIC, 8.5f, TEXT, w[2]);
            addPhotoRefs(obs, k.photos, w[2]);
            cells.add(obs);
            tableRow(w, cells, -1, head);
            for (String p : k.photos) pics.add(new PhotoItem(p, "Photo " + num(p) + " — Clés · " + k.description));
        }
        if (!pics.isEmpty()) {
            y += 8;
            photoGrid(pics);
        }
    }

    private void sectionRooms() {
        sectionTitle("Pièces et éléments", insp.rooms.isEmpty() ? 70f : 175f);
        if (insp.rooms.isEmpty()) {
            paragraph("Aucune pièce n'a été ajoutée.", ITALIC, 9, MUTED);
            return;
        }
        roomSummary();
        legend();
        int index = 0;
        for (Room r : insp.rooms) {
            index++;
            roomBlock(index, r);
        }
    }

    /** Résumé des pièces : nom (lien vers la pièce), éléments, états constatés, photos et page. */
    private void roomSummary() {
        boolean cmp = insp.hasEntryComparison();
        String[] head = {"Pièce", "Éléments", "États constatés", "Photos", "Page"};
        float[] w = cols(0.29f, 0.11f, 0.42f, 0.09f, 0.09f);
        startTable(head, w);
        float rowH = 19f;
        for (int k = 0; k < insp.rooms.size(); k++) {
            Room r = insp.rooms.get(k);
            if (y + rowH > bottom) {
                newPage();
                tableHeader(head, w);
            }
            float base = y + 12.5f;
            float x = left;
            String name = (k + 1) + ". " + clean(r.name.trim().isEmpty() ? "Pièce" : r.name.trim());
            doc.text(x + PAD_H, base, BOLD, 8.5f, PRIMARY, ellipsize(name, BOLD, 8.5f, w[0] - 2 * PAD_H));
            x += w[0];
            doc.text(x + PAD_H, base, REGULAR, 8.5f, TEXT, String.valueOf(r.elements.size()));
            x += w[1];

            int[] counts = new int[Condition.ALL.length];
            int notSet = 0;
            int worse = 0;
            for (Element e : r.elements) {
                int rank = Condition.rank(e.condition);
                if (rank < 0) notSet++;
                else counts[rank]++;
                if (cmp && Condition.isWorse(e.condition, e.entryCondition)) worse++;
            }
            float bx = x + PAD_H;
            float limit = x + w[2] - PAD_H;
            for (int c = 0; c < counts.length; c++) {
                if (counts[c] > 0) {
                    bx = miniBadge(bx, limit, y + 4f, countLabel(Condition.ALL[c], counts[c]),
                            Condition.color(Condition.ALL[c]));
                }
            }
            if (notSet > 0) bx = miniBadge(bx, limit, y + 4f, notSet + " à évaluer", Condition.color(Condition.NONE));
            if (worse > 0) miniBadge(bx, limit, y + 4f, worse + (worse > 1 ? " dégradés" : " dégradé"), 0x7F1D1D);
            if (r.elements.isEmpty()) doc.text(x + PAD_H, base, REGULAR, 8.5f, MUTED, "—");
            x += w[2];
            doc.text(x + PAD_H, base, REGULAR, 8.5f, TEXT, String.valueOf(r.photoCount()));
            x += w[3];
            pageRefs.add(new float[]{doc.currentPage(), x + PAD_H, base, k + 1});

            doc.line(left, y + rowH, right, y + rowH, BORDER, 0.5f);
            float vx = left;
            doc.line(vx, y, vx, y + rowH, BORDER, 0.5f);
            for (float cw : w) {
                vx += cw;
                doc.line(vx, y, vx, y + rowH, BORDER, 0.5f);
            }
            doc.addLink(left, y, width, rowH, "room-" + (k + 1));
            y += rowH;
        }
        y += 10;
    }

    /** Petite pastille « 3 bons » du résumé ; retourne la position suivante. */
    private float miniBadge(float x, float limit, float top, String label, int color) {
        if (x >= limit) return x;
        float size = 6.8f;
        float w = BOLD.width(label, size) + 8f;
        if (x + w > limit) {
            doc.text(x, top + 8.2f, BOLD, 8f, MUTED, "…");
            return limit;
        }
        doc.roundRect(x, top, w, 11f, 3f, color, -1, 0);
        doc.text(x + 4f, top + 8.1f, BOLD, size, WHITE, label);
        return x + w + 3f;
    }

    private static String countLabel(String condition, int n) {
        boolean many = n > 1;
        if (Condition.NEUF.equals(condition)) return n + (many ? " neufs" : " neuf");
        if (Condition.BON.equals(condition)) return n + (many ? " bons" : " bon");
        if (Condition.USAGE.equals(condition)) return n + (many ? " usagés" : " usagé");
        if (Condition.MAUVAIS.equals(condition)) return n + " mauvais";
        if (Condition.HORS_SERVICE.equals(condition)) return n + " H.S.";
        return n + " à évaluer";
    }

    /** Écrit les numéros de page du résumé des pièces, connus seulement après la mise en page. */
    private void fillPageRefs() {
        for (float[] ref : pageRefs) {
            int page = doc.anchorPage("room-" + (int) ref[3]);
            if (page < 0) continue;
            doc.selectPage((int) ref[0]);
            doc.text(ref[1], ref[2], REGULAR, 8.5f, PRIMARY, String.valueOf(page + 1));
        }
    }

    private void legend() {
        if (y + 20 > bottom) newPage();
        float x = left;
        String label = "LÉGENDE";
        doc.text(x, y + 9, BOLD, 7.5f, MUTED, label);
        x += BOLD.width(label, 7.5f) + 8;
        for (String c : Condition.ALL) {
            x += badge(x, y, c) + 5;
        }
        y += 20;
    }

    private void roomBlock(int index, Room r) {
        boolean cmp = insp.hasEntryComparison();
        // Le titre de la pièce reste sur la même page que le début de son tableau.
        float need = 34f + (r.photos.isEmpty() ? 0f : 18f) + (r.remarks.trim().isEmpty() ? 0f : 16f) + HEADER_H + 36f;
        if (y + need > bottom) newPage();
        y += 6;
        doc.addAnchor("room-" + index, y - 10f);
        float barH = 22f;
        doc.roundRect(left, y, width, barH, 3f, PRIMARY_DARK, -1, 0);
        String info = plural(r.elements.size(), "élément", "éléments");
        int pc = r.photoCount();
        if (pc > 0) info += "  ·  " + plural(pc, "photo", "photos");
        float infoW = REGULAR.width(info, 8);
        doc.text(left + 9, y + 15, BOLD, 11, WHITE,
                ellipsize(index + ". " + clean(r.name.trim().isEmpty() ? "Pièce" : r.name), BOLD, 11, width - infoW - 30));
        rightText(right - 9, y + 14.5f, REGULAR, 8, BAND_TEXT, info);
        y += barH + 6;

        if (!r.photos.isEmpty()) {
            tagLine("Vue d'ensemble :", r.photos);
            y += 2;
        }

        if (!r.remarks.trim().isEmpty()) {
            paragraph("Remarque : " + r.remarks.trim(), ITALIC, 9, TEXT);
            y += 3;
        }

        if (r.elements.isEmpty()) {
            paragraph("Aucun élément renseigné pour cette pièce.", ITALIC, 9, MUTED);
        } else {
            String[] head;
            float[] w;
            if (cmp) {
                head = new String[]{"Élément", "À l'entrée", "À la sortie", "Description et observations"};
                w = cols(0.21f, 0.19f, 0.17f, 0.43f);
            } else {
                head = new String[]{"Élément", "État", "Description et observations"};
                w = cols(0.23f, 0.17f, 0.60f);
            }
            int last = w.length - 1;
            startTable(head, w);
            for (Element e : r.elements) {
                List<List<Line>> cells = new ArrayList<>();
                List<Line> c0 = cellLines(e.name.trim().isEmpty() ? "Élément" : e.name, BOLD, 9, TEXT, w[0]);
                if (e.quantity > 1) c0.add(Line.text("Quantité : " + e.quantity, REGULAR, 7.5f, MUTED));
                cells.add(c0);
                if (cmp) {
                    List<Line> c1 = new ArrayList<>();
                    c1.add(Line.badge(e.entryCondition));
                    c1.addAll(cellLines(e.entryRemarks, ITALIC, 7.5f, MUTED, w[1]));
                    cells.add(c1);
                }
                List<Line> c2 = new ArrayList<>();
                c2.add(Line.badge(e.condition));
                cells.add(c2);
                List<Line> c3 = new ArrayList<>();
                c3.addAll(cellLines(e.description, REGULAR, 9, TEXT, w[last]));
                c3.addAll(cellLines(e.remarks, ITALIC, 9, TEXT, w[last]));
                addPhotoRefs(c3, e.photos, w[last]);
                if (c3.isEmpty()) c3.add(Line.text("—", REGULAR, 9, MUTED));
                cells.add(c3);
                int bg = cmp && Condition.isWorse(e.condition, e.entryCondition) ? WORSE_BG : -1;
                tableRow(w, cells, bg, head);
            }
        }

        List<PhotoItem> pics = new ArrayList<>();
        String roomName = r.name.trim().isEmpty() ? "Pièce" : r.name.trim();
        for (String p : r.photos) {
            pics.add(new PhotoItem(p, "Photo " + num(p) + " — " + roomName + " (vue d'ensemble)"));
        }
        for (Element e : r.elements) {
            for (String p : e.photos) pics.add(new PhotoItem(p, "Photo " + num(p) + " — " + roomName + " · " + e.name));
        }
        if (!pics.isEmpty()) {
            y += 8;
            photoGrid(pics);
        }
        y += 8;
    }

    private void sectionDegradations() {
        if (!insp.hasEntryComparison()) return;
        List<String[]> rows = new ArrayList<>();
        for (Room r : insp.rooms) {
            for (Element e : r.elements) {
                if (Condition.isWorse(e.condition, e.entryCondition)) {
                    rows.add(new String[]{r.name, e.name, e.entryCondition, e.condition, e.remarks});
                }
            }
        }
        sectionTitle("Synthèse des dégradations");
        if (rows.isEmpty()) {
            paragraph("Aucun élément n'est dans un état moins bon qu'à l'entrée.", ITALIC, 9, MUTED);
            return;
        }
        paragraph(plural(rows.size(), "élément est", "éléments sont") + " dans un état moins bon qu'à l'entrée :",
                REGULAR, 9, TEXT);
        y += 4;
        String[] head = {"Pièce", "Élément", "Entrée", "Sortie", "Observations à la sortie"};
        float[] w = cols(0.18f, 0.18f, 0.16f, 0.16f, 0.32f);
        startTable(head, w);
        for (String[] row : rows) {
            List<List<Line>> cells = new ArrayList<>();
            cells.add(cellLines(row[0], REGULAR, 9, TEXT, w[0]));
            cells.add(cellLines(row[1], BOLD, 9, TEXT, w[1]));
            cells.add(Collections.singletonList(Line.badge(row[2])));
            cells.add(Collections.singletonList(Line.badge(row[3])));
            cells.add(cellLines(row[4], ITALIC, 8.5f, TEXT, w[4]));
            tableRow(w, cells, -1, head);
        }
    }

    private void sectionRemarks() {
        if (insp.generalRemarks.trim().isEmpty()) return;
        sectionTitle("Remarques générales");
        paragraph(insp.generalRemarks.trim(), REGULAR, 9.5f, TEXT);
    }

    private void sectionSignatures() {
        // Un cadre par signataire : bailleur, chaque locataire, et la personne qui a établi l'état des lieux
        // si ce n'est pas l'une des parties.
        List<String[]> boxes = new ArrayList<>();
        boxes.add(new String[]{"LE BAILLEUR", "ou son représentant", insp.landlord.name});
        int n = insp.tenants.size();
        for (int k = 0; k < n; k++) {
            boxes.add(new String[]{n == 1 ? "LE LOCATAIRE" : "LOCATAIRE " + (k + 1), null, insp.tenants.get(k).name});
        }
        String inspector = insp.inspector.trim();
        boolean third = !inspector.isEmpty() && !inspector.equalsIgnoreCase(insp.landlord.name.trim());
        for (Party p : insp.tenants) {
            if (inspector.equalsIgnoreCase(p.name.trim())) third = false;
        }
        if (third) boxes.add(new String[]{"ÉTABLI PAR", null, insp.inspector});

        float boxH = 180f;
        String text = clean(options.signatureText).trim();
        float textH = text.isEmpty() ? 0f : wrap(text, REGULAR, 9, width).size() * 9 * 1.38f + 6f;
        float needed = 33f + textH + 14f + 10f + boxH + 12f;
        if (y + needed > bottom) newPage();
        sectionTitle("Signatures", needed - 33f);
        if (!text.isEmpty()) {
            paragraph(text, REGULAR, 9, TEXT);
            y += 6;
        }
        String place = insp.city.trim().isEmpty() ? "____________________________" : insp.city.trim();
        String date = insp.date.trim().isEmpty() ? "____ / ____ / ________" : insp.date.trim();
        paragraph("Fait à " + place + ", le " + date + ".", REGULAR, 9.5f, TEXT);
        y += 10;
        float gap = 14f;
        float bw = (width - gap) / 2f;
        for (int k = 0; k < boxes.size(); k += 2) {
            if (y + boxH > bottom) newPage();
            String[] a = boxes.get(k);
            signatureBox(left, y, bw, boxH, a[0], a[1], a[2]);
            if (k + 1 < boxes.size()) {
                String[] b = boxes.get(k + 1);
                signatureBox(left + bw + gap, y, bw, boxH, b[0], b[1], b[2]);
            }
            y += boxH + 12;
        }
        String now = new SimpleDateFormat("dd/MM/yyyy 'à' HH:mm", Locale.FRANCE).format(new Date());
        if (y + 12 > bottom) newPage();
        doc.text(left, y + 8, ITALIC, 7, MUTED, "Document généré le " + now + " avec l'application EDL.");
        y += 12;
    }

    private void signatureBox(float x, float top, float w, float h, String title, String sub, String name) {
        doc.roundRect(x, top, w, h, 4f, -1, BORDER, 0.8f);
        doc.text(x + 10, top + 16, BOLD, 9, PRIMARY_DARK, title);
        if (sub != null) {
            doc.text(x + 14 + BOLD.width(title, 9), top + 16, ITALIC, 7.5f, MUTED, "(" + sub + ")");
        }
        String n = clean(name).trim();
        doc.text(x + 10, top + 33, REGULAR, 8, MUTED, "Nom :");
        if (n.isEmpty()) {
            doc.dottedLine(x + 38, top + 34, x + w - 10, MUTED, 0.6f);
        } else {
            doc.text(x + 38, top + 33, BOLD, 9, TEXT, ellipsize(n, BOLD, 9, w - 50));
        }
    }

    // ================================================================ Tableaux

    private float[] cols(float... fractions) {
        float[] w = new float[fractions.length];
        float sum = 0;
        for (int i = 0; i < w.length; i++) {
            w[i] = width * fractions[i];
            sum += w[i];
        }
        w[w.length - 1] += width - sum;
        return w;
    }

    private void startTable(String[] head, float[] widths) {
        if (y + HEADER_H + 34 > bottom) newPage();
        tableHeader(head, widths);
    }

    private void tableHeader(String[] head, float[] widths) {
        doc.fillRect(left, y, width, HEADER_H, HEADER_BG);
        float x = left;
        for (int i = 0; i < head.length; i++) {
            doc.text(x + PAD_H, y + 12, BOLD, 7, MUTED,
                    ellipsize(head[i].toUpperCase(Locale.FRANCE), BOLD, 7, widths[i] - 2 * PAD_H));
            x += widths[i];
        }
        doc.line(left, y, right, y, BORDER, 0.6f);
        doc.line(left, y + HEADER_H, right, y + HEADER_H, BORDER, 0.6f);
        float vx = left;
        doc.line(vx, y, vx, y + HEADER_H, BORDER, 0.5f);
        for (float w : widths) {
            vx += w;
            doc.line(vx, y, vx, y + HEADER_H, BORDER, 0.5f);
        }
        y += HEADER_H;
    }

    /** Dessine une ligne de tableau, en la coupant sur plusieurs pages si elle est trop haute. */
    private void tableRow(float[] widths, List<List<Line>> cells, int background, String[] head) {
        List<List<Line>> rest = new ArrayList<>();
        for (List<Line> c : cells) rest.add(new ArrayList<>(c));
        float freshTop = TOP + HEADER_H;
        while (true) {
            float need = contentHeight(rest) + 2 * PAD_V;
            if (y + need <= bottom) {
                drawRow(widths, rest, background);
                return;
            }
            boolean freshPage = y <= freshTop + 0.5f;
            if (!freshPage && (need <= bottom - freshTop || bottom - y < 70)) {
                newPage();
                tableHeader(head, widths);
                continue;
            }
            // Ligne plus haute qu'une page : on remplit la page puis on continue sur la suivante.
            float space = bottom - y - 2 * PAD_V;
            List<List<Line>> part = new ArrayList<>();
            for (List<Line> c : rest) {
                List<Line> p = new ArrayList<>();
                float h = 0;
                while (!c.isEmpty() && h + c.get(0).height <= space) {
                    h += c.get(0).height;
                    p.add(c.remove(0));
                }
                part.add(p);
            }
            drawRow(widths, part, background);
            newPage();
            tableHeader(head, widths);
            boolean empty = true;
            for (List<Line> c : rest) {
                if (!c.isEmpty()) {
                    empty = false;
                    break;
                }
            }
            if (empty) return;
        }
    }

    private void drawRow(float[] widths, List<List<Line>> cells, int background) {
        float h = contentHeight(cells) + 2 * PAD_V;
        if (background >= 0) doc.fillRect(left, y, width, h, background);
        float x = left;
        for (int i = 0; i < cells.size(); i++) {
            float cy = y + PAD_V;
            for (Line l : cells.get(i)) {
                drawLine(l, x + PAD_H, cy, widths[i] - 2 * PAD_H);
                cy += l.height;
            }
            x += widths[i];
        }
        doc.line(left, y + h, right, y + h, BORDER, 0.5f);
        float vx = left;
        doc.line(vx, y, vx, y + h, BORDER, 0.5f);
        for (float w : widths) {
            vx += w;
            doc.line(vx, y, vx, y + h, BORDER, 0.5f);
        }
        y += h;
    }

    private static float contentHeight(List<List<Line>> cells) {
        float max = 0;
        for (List<Line> c : cells) max = Math.max(max, height(c));
        return Math.max(max, 12f);
    }

    private static float height(List<Line> lines) {
        float h = 0;
        for (Line l : lines) h += l.height;
        return h;
    }

    private List<Line> cellLines(String text, PdfFont font, float size, int color, float colWidth) {
        List<Line> out = new ArrayList<>();
        for (String s : wrap(clean(text), font, size, colWidth - 2 * PAD_H)) {
            out.add(Line.text(s, font, size, color));
        }
        return out;
    }

    /** Étiquettes « Photo N » (cliquables) à la fin d'une cellule, sur autant de lignes que nécessaire. */
    private void addPhotoRefs(List<Line> lines, List<String> names, float colWidth) {
        List<Integer> nums = numbers(names);
        if (nums.isEmpty()) return;
        if (!lines.isEmpty()) lines.add(Line.gap(2f));
        float maxW = colWidth - 2 * PAD_H;
        List<Integer> row = new ArrayList<>();
        float x = 0f;
        for (int n : nums) {
            float w = tagWidth(n);
            if (!row.isEmpty() && x + w > maxW) {
                lines.add(Line.tags(row));
                row = new ArrayList<>();
                x = 0f;
            }
            row.add(n);
            x += w + TAG_GAP;
        }
        if (!row.isEmpty()) lines.add(Line.tags(row));
    }

    /** Ligne « Vue d'ensemble : [Photo 4] [Photo 5] » sous le titre d'une pièce. */
    private void tagLine(String label, List<String> names) {
        List<Integer> nums = numbers(names);
        if (nums.isEmpty()) return;
        if (y + 16 > bottom) newPage();
        float labelW = ITALIC.width(label, 8.5f) + 6f;
        doc.text(left, y + 10, ITALIC, 8.5f, MUTED, label);
        float x = left + labelW;
        for (int n : nums) {
            float w = tagWidth(n);
            if (x + w > right) {
                y += 15;
                x = left + labelW;
                if (y + 16 > bottom) newPage();
            }
            drawTag(x, y, n);
            x += w + TAG_GAP;
        }
        y += 16;
    }

    private List<Integer> numbers(List<String> names) {
        List<Integer> nums = new ArrayList<>();
        for (String p : names) {
            Integer k = photoNumbers.get(p);
            if (k != null) nums.add(k);
        }
        Collections.sort(nums);
        return nums;
    }

    private static float tagWidth(int n) {
        return BOLD.width("Photo " + n, 7f) + 10f;
    }

    /**
     * Étiquette « Photo N » : renvoie vers la photo, et la photo renvoie ici (ancre « ref-N »).
     * {@code top} : haut de la ligne de 15 points qui contient l'étiquette.
     */
    private void drawTag(float x, float top, int n) {
        float w = tagWidth(n);
        doc.roundRect(x, top + 1.5f, w, 12f, 3f, PRIMARY_LIGHT, PRIMARY, 0.6f);
        doc.text(x + 5f, top + 10.2f, BOLD, 7f, PRIMARY, "Photo " + n);
        doc.addLink(x - 2f, top, w + 4f, 15f, "photo-" + n);
        doc.addAnchor("ref-" + n, top - 60f);
    }

    // ================================================================= Photos

    private static final class PhotoItem {
        final String name;
        final String caption;

        PhotoItem(String name, String caption) {
            this.name = name;
            this.caption = caption;
        }
    }

    private void photoGrid(List<PhotoItem> items) {
        final int perRow = 3;
        final float gap = 10f;
        float cellW = (width - gap * (perRow - 1)) / perRow;
        float boxH = cellW * 0.75f;
        float rowH = boxH + 28f;
        for (int i = 0; i < items.size(); i += perRow) {
            if (y + rowH > bottom) newPage();
            for (int c = 0; c < perRow && i + c < items.size(); c++) {
                PhotoItem it = items.get(i + c);
                float x = left + c * (cellW + gap);
                Integer number = photoNumbers.get(it.name);
                if (number != null) {
                    doc.addAnchor("photo-" + number, y - 24f);
                    doc.addLink(x, y, cellW, boxH, "ref-" + number);
                }
                doc.fillRect(x, y, cellW, boxH, PHOTO_BG);
                int img = loadImage(it.name);
                if (img >= 0) {
                    float iw = doc.imageWidth(img);
                    float ih = doc.imageHeight(img);
                    float scale = Math.min(cellW / iw, boxH / ih);
                    float dw = iw * scale;
                    float dh = ih * scale;
                    doc.drawImage(img, x + (cellW - dw) / 2f, y + (boxH - dh) / 2f, dw, dh);
                } else {
                    String msg = "Photo indisponible";
                    doc.text(x + (cellW - ITALIC.width(msg, 8)) / 2f, y + boxH / 2f + 3, ITALIC, 8, MUTED, msg);
                }
                doc.strokeRect(x, y, cellW, boxH, BORDER, 0.5f);
                List<String> cap = wrap(clean(it.caption), REGULAR, 7.5f, cellW);
                float cy = y + boxH + 10f;
                for (int k = 0; k < cap.size() && k < 2; k++) {
                    String s = cap.get(k);
                    if (k == 1 && cap.size() > 2) s = ellipsize(s + " …", REGULAR, 7.5f, cellW);
                    doc.text(x, cy, REGULAR, 7.5f, MUTED, s);
                    cy += 9.5f;
                }
            }
            y += rowH;
        }
    }

    private int loadImage(String name) {
        byte[] data = null;
        try {
            data = photos == null ? null : photos.load(name);
        } catch (RuntimeException ignored) {
            // photo illisible
        }
        photosDone++;
        if (progress != null) progress.onPhoto(photosDone, photosTotal);
        return data == null ? -1 : doc.addJpeg(data, name);
    }

    // ================================================================ Textes

    private void sectionTitle(String t) {
        sectionTitle(t, 70f);
    }

    /** Titre de section ; passe à la page suivante s'il ne reste pas {@code keepWith} points sous le titre. */
    private void sectionTitle(String t, float keepWith) {
        if (y + keepWith > bottom) newPage();
        y += 10;
        doc.text(left, y + 10, BOLD, 10.5f, PRIMARY, t.toUpperCase(Locale.FRANCE));
        y += 15;
        doc.line(left, y, right, y, PRIMARY, 1f);
        y += 8;
    }

    private void keyValue(String key, String value) {
        float labelW = 132f;
        float size = 9.5f;
        float lh = 12.5f;
        List<String> lines = wrap(clean(value), REGULAR, size, width - labelW);
        if (lines.isEmpty()) lines = Collections.singletonList("—");
        float h = lines.size() * lh + 3;
        if (y + h > bottom) newPage();
        doc.text(left, y + 9.5f, BOLD, 8, MUTED, key);
        float ly = y + 9.5f;
        for (String s : lines) {
            doc.text(left + labelW, ly, REGULAR, size, TEXT, s);
            ly += lh;
        }
        y += h;
    }

    private void paragraph(String text, PdfFont font, float size, int color) {
        float lh = size * 1.38f;
        for (String s : wrap(clean(text), font, size, width)) {
            if (y + lh > bottom) newPage();
            doc.text(left, y + size, font, size, color, s);
            y += lh;
        }
    }

    private void rightText(float xRight, float baseline, PdfFont font, float size, int color, String s) {
        String c = clean(s);
        doc.text(xRight - font.width(c, size), baseline, font, size, color, c);
    }

    /** Pastille colorée d'un état ; retourne sa largeur. */
    private float badge(float x, float top, String condition) {
        String label = Condition.label(condition);
        float size = 7.2f;
        float w = BOLD.width(label, size) + 10f;
        doc.roundRect(x, top + 1f, w, 12f, 3f, Condition.color(condition), -1, 0);
        doc.text(x + 5f, top + 9.6f, BOLD, size, WHITE, label);
        return w;
    }

    private void drawLine(Line l, float x, float top, float maxW) {
        switch (l.kind) {
            case Line.BADGE:
                badge(x, top, l.badge);
                break;
            case Line.BLANK:
                doc.dottedLine(x, top + l.height - 3f, x + maxW, MUTED, 0.6f);
                break;
            case Line.TEXT:
                doc.text(x, top + l.size * 1.02f, l.font, l.size, l.color, l.text);
                break;
            case Line.TAGS:
                float tx = x;
                for (int n : l.tags) {
                    drawTag(tx, top, n);
                    tx += tagWidth(n) + TAG_GAP;
                }
                break;
            default:
                break;
        }
    }

    private void newPage() {
        doc.newPage();
        float hy = 30f;
        String date = clean(insp.date);
        float dateW = REGULAR.width(date, 7.5f);
        String head = clean(insp.titleLabel().toUpperCase(Locale.FRANCE) + "  ·  " + insp.displayTitle());
        doc.text(left, hy, REGULAR, 7.5f, MUTED, ellipsize(head, REGULAR, 7.5f, width - dateW - 20));
        if (!date.isEmpty()) doc.text(right - dateW, hy, REGULAR, 7.5f, MUTED, date);
        doc.line(left, hy + 6, right, hy + 6, BORDER, 0.5f);
        y = TOP;
    }

    private void footers() {
        int n = doc.pageCount();
        for (int i = 0; i < n; i++) {
            doc.selectPage(i);
            float lineY = pageH - 46f;
            float base = pageH - 30f;
            doc.line(left, lineY, right, lineY, BORDER, 0.5f);
            String head = clean(insp.titleLabel() + "  ·  " + insp.displayTitle());
            doc.text(left, base, REGULAR, 7.5f, MUTED, ellipsize(head, REGULAR, 7.5f, width - 80f));
            rightText(right, base, REGULAR, 7.5f, MUTED, "Page " + (i + 1) + " / " + n);
        }
    }

    // ================================================================= Outils

    private String num(String photo) {
        Integer k = photoNumbers.get(photo);
        return k == null ? "?" : k.toString();
    }

    private static String plural(int n, String one, String many) {
        return n + " " + (n > 1 ? many : one);
    }

    /** Retire ou remplace les caractères que les polices PDF standard ne savent pas afficher. */
    static String clean(String s) {
        if (s == null || s.isEmpty()) return "";
        String n = Normalizer.normalize(s, Normalizer.Form.NFC);
        StringBuilder sb = new StringBuilder(n.length());
        for (int i = 0; i < n.length(); ) {
            int cp = n.codePointAt(i);
            i += Character.charCount(cp);
            String alt = replacement(cp);
            if (alt != null) {
                sb.append(alt);
            } else if (cp == '\n') {
                sb.append('\n');
            } else if (cp == '\r') {
                // ignoré
            } else if (PdfFont.encode(cp) != '?' || cp == '?') {
                sb.appendCodePoint(cp);
            } else if (Character.isSupplementaryCodePoint(cp) || cp == 0xFE0F || cp == 0x200D
                    || Character.getType(cp) == Character.NON_SPACING_MARK
                    || Character.getType(cp) == Character.FORMAT) {
                // émojis, sélecteurs de variante et accents isolés : ignorés
            } else {
                sb.append('?');
            }
        }
        return sb.toString();
    }

    private static String replacement(int cp) {
        switch (cp) {
            case 0x2248: return "~";   // ≈
            case 0x2264: return "<=";  // ≤
            case 0x2265: return ">=";  // ≥
            case 0x2260: return "<>";  // ≠
            case 0x2192: return "->";  // →
            case 0x2190: return "<-";  // ←
            case 0x21D2: return "=>";  // ⇒
            case 0x2713:               // ✓
            case 0x2714: return "v";   // ✔
            case 0x2717:               // ✗
            case 0x2718: return "x";   // ✘
            case 0x2116: return "N°";  // №
            case 0x2024: return ".";
            default: return null;
        }
    }

    static List<String> wrap(String text, PdfFont font, float size, float maxWidth) {
        List<String> lines = new ArrayList<>();
        if (text == null || text.trim().isEmpty()) return lines;
        // Pas de retour à la ligne au milieu d'un nombre comme « 12 345 ».
        text = text.replaceAll("(?<=\\d) (?=\\d)", "\u00A0");
        String[] paragraphs = text.split("\n", -1);
        for (String para : paragraphs) {
            String p = para.trim();
            if (p.isEmpty()) {
                lines.add("");
                continue;
            }
            StringBuilder line = new StringBuilder();
            for (String word : p.split(" +")) {
                if (word.isEmpty()) continue;
                String candidate = line.length() == 0 ? word : line + " " + word;
                if (font.width(candidate, size) <= maxWidth) {
                    line.setLength(0);
                    line.append(candidate);
                    continue;
                }
                if (line.length() > 0) {
                    lines.add(line.toString());
                    line.setLength(0);
                }
                String w = word;
                while (w.length() > 1 && font.width(w, size) > maxWidth) {
                    int cut = 1;
                    while (cut < w.length() - 1 && font.width(w.substring(0, cut + 1), size) <= maxWidth) cut++;
                    lines.add(w.substring(0, cut));
                    w = w.substring(cut);
                }
                line.append(w);
            }
            if (line.length() > 0) lines.add(line.toString());
        }
        while (!lines.isEmpty() && lines.get(lines.size() - 1).isEmpty()) lines.remove(lines.size() - 1);
        return lines;
    }

    static String ellipsize(String s, PdfFont font, float size, float maxWidth) {
        if (font.width(s, size) <= maxWidth) return s;
        String dots = "…";
        int end = s.length();
        while (end > 0 && font.width(s.substring(0, end).trim() + dots, size) > maxWidth) end--;
        return s.substring(0, end).trim() + dots;
    }

    /** Une ligne mise en forme dans une cellule ou un cadre. */
    private static final class Line {
        static final int TEXT = 0;
        static final int BADGE = 1;
        static final int GAP = 2;
        static final int BLANK = 3;
        static final int TAGS = 4;

        final int kind;
        final String text;
        final PdfFont font;
        final float size;
        final int color;
        final float height;
        final String badge;
        final List<Integer> tags;

        private Line(int kind, String text, PdfFont font, float size, int color, float height, String badge) {
            this(kind, text, font, size, color, height, badge, null);
        }

        private Line(int kind, String text, PdfFont font, float size, int color, float height, String badge,
                     List<Integer> tags) {
            this.kind = kind;
            this.text = text;
            this.font = font;
            this.size = size;
            this.color = color;
            this.height = height;
            this.badge = badge;
            this.tags = tags;
        }

        static Line text(String t, PdfFont f, float size, int color) {
            return new Line(TEXT, t, f, size, color, size * 1.32f, null);
        }

        static Line badge(String condition) {
            return new Line(BADGE, null, null, 0, 0, 15f, condition == null ? "" : condition);
        }

        static Line gap(float h) {
            return new Line(GAP, null, null, 0, 0, h, null);
        }

        static Line blank(float h) {
            return new Line(BLANK, null, null, 0, 0, h, null);
        }

        static Line tags(List<Integer> numbers) {
            return new Line(TAGS, null, null, 0, 0, 15f, null, new ArrayList<>(numbers));
        }
    }
}
