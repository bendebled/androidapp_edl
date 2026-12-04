package be.edl.etatdeslieux.pdf;

import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.Deflater;

/**
 * Petit générateur PDF autonome (Java pur, sans dépendance) :
 * pages A4, texte en polices standard, rectangles, traits, photos JPEG, liens internes et fichier joint.
 * Les coordonnées sont exprimées en points depuis le coin supérieur gauche de la page.
 *
 * <p>Pour la réimportation dans l'application, chaque photo peut porter son nom (clé {@code /EDLPhoto}
 * du dictionnaire de l'image) et un fichier de données peut être joint (clé {@code /EDLData}) :
 * voir {@link PdfReader}.</p>
 */
public final class PdfDoc {

    public static final float A4_WIDTH = 595.28f;
    public static final float A4_HEIGHT = 841.89f;

    /** Clé ajoutée au dictionnaire d'une image : nom de la photo dans l'application. */
    static final String PHOTO_KEY = "EDLPhoto";
    /** Clé ajoutée au flux du fichier joint : version du format des données. */
    static final String DATA_KEY = "EDLData";

    private static final class Image {
        final byte[] data;
        final int width;
        final int height;
        final int components;
        final String tag;

        Image(byte[] data, int width, int height, int components, String tag) {
            this.data = data;
            this.width = width;
            this.height = height;
            this.components = components;
            this.tag = tag;
        }
    }

    private static final class Attachment {
        final String fileName;
        final String mimeType;
        final String description;
        final byte[] data;
        final int format;

        Attachment(String fileName, String mimeType, String description, byte[] data, int format) {
            this.fileName = fileName;
            this.mimeType = mimeType;
            this.description = description;
            this.data = data;
            this.format = format;
        }
    }

    /** Lien interne résolu : zone cliquable et destination (coordonnées en points depuis le haut de la page). */
    public static final class Link {
        public final int page;
        public final float x;
        public final float y;
        public final float w;
        public final float h;
        public final int targetPage;
        public final float targetY;

        Link(int page, float x, float y, float w, float h, int targetPage, float targetY) {
            this.page = page;
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
            this.targetPage = targetPage;
            this.targetY = targetY;
        }
    }

    private static final class LinkSpec {
        final int page;
        final float x;
        final float y;
        final float w;
        final float h;
        final String anchor;

        LinkSpec(int page, float x, float y, float w, float h, String anchor) {
            this.page = page;
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
            this.anchor = anchor;
        }
    }

    private final float pageW;
    private final float pageH;
    private final List<StringBuilder> pages = new ArrayList<>();
    private final List<Image> images = new ArrayList<>();
    private final Map<String, float[]> anchors = new HashMap<>();
    private final List<LinkSpec> linkSpecs = new ArrayList<>();
    private StringBuilder cur;
    private int curIndex = -1;
    private String title = "";
    private String author = "";
    private String subject = "";
    private Attachment attachment;

    public PdfDoc() {
        this(A4_WIDTH, A4_HEIGHT);
    }

    public PdfDoc(float pageWidth, float pageHeight) {
        this.pageW = pageWidth;
        this.pageH = pageHeight;
    }

    public float width() {
        return pageW;
    }

    public float height() {
        return pageH;
    }

    public void setInfo(String title, String author, String subject) {
        this.title = title == null ? "" : title;
        this.author = author == null ? "" : author;
        this.subject = subject == null ? "" : subject;
    }

    public void newPage() {
        cur = new StringBuilder(8192);
        pages.add(cur);
        curIndex = pages.size() - 1;
    }

    public int pageCount() {
        return pages.size();
    }

    /** Revient sur une page déjà créée (pour ajouter les pieds de page « Page x / y »). */
    public void selectPage(int index) {
        cur = pages.get(index);
        curIndex = index;
    }

    public int currentPage() {
        return curIndex;
    }

    // ------------------------------------------------------------ Liens internes

    /** Point d'arrivée nommé sur la page courante ({@code y} : haut de la zone à afficher). */
    public void addAnchor(String name, float y) {
        if (!anchors.containsKey(name)) anchors.put(name, new float[]{curIndex, Math.max(0f, y)});
    }

    /** Page (index à partir de 0) d'un point d'arrivée, ou -1 s'il n'existe pas. */
    public int anchorPage(String name) {
        float[] a = anchors.get(name);
        return a == null ? -1 : (int) a[0];
    }

    /** Zone cliquable de la page courante menant au point d'arrivée {@code anchor}. */
    public void addLink(float x, float y, float w, float h, String anchor) {
        linkSpecs.add(new LinkSpec(curIndex, x, y, w, h, anchor));
    }

    /** Liens dont la destination existe. */
    public List<Link> resolvedLinks() {
        List<Link> out = new ArrayList<>();
        for (LinkSpec l : linkSpecs) {
            float[] a = anchors.get(l.anchor);
            if (a != null) out.add(new Link(l.page, l.x, l.y, l.w, l.h, (int) a[0], a[1]));
        }
        return out;
    }

    // ------------------------------------------------------------------ Dessin

    public void fillRect(float x, float y, float w, float h, int rgb) {
        fillColor(rgb);
        cur.append(n(x)).append(' ').append(n(pageH - y - h)).append(' ')
                .append(n(w)).append(' ').append(n(h)).append(" re f\n");
    }

    public void strokeRect(float x, float y, float w, float h, int rgb, float lineWidth) {
        strokeColor(rgb);
        cur.append(n(lineWidth)).append(" w ");
        cur.append(n(x)).append(' ').append(n(pageH - y - h)).append(' ')
                .append(n(w)).append(' ').append(n(h)).append(" re S\n");
    }

    /**
     * Rectangle à coins arrondis.
     * @param fill   couleur de remplissage, ou -1 pour aucune
     * @param stroke couleur du contour, ou -1 pour aucun
     */
    public void roundRect(float x, float y, float w, float h, float r, int fill, int stroke, float lineWidth) {
        if (fill < 0 && stroke < 0) return;
        r = Math.max(0f, Math.min(r, Math.min(w, h) / 2f));
        float k = 0.5523f * r;
        float x0 = x, x1 = x + w;
        float y0 = pageH - y - h; // bas (repère PDF)
        float y1 = pageH - y;     // haut (repère PDF)
        if (fill >= 0) fillColor(fill);
        if (stroke >= 0) {
            strokeColor(stroke);
            cur.append(n(lineWidth)).append(" w ");
        }
        cur.append(n(x0 + r)).append(' ').append(n(y0)).append(" m ");
        cur.append(n(x1 - r)).append(' ').append(n(y0)).append(" l ");
        curve(x1 - r + k, y0, x1, y0 + r - k, x1, y0 + r);
        cur.append(n(x1)).append(' ').append(n(y1 - r)).append(" l ");
        curve(x1, y1 - r + k, x1 - r + k, y1, x1 - r, y1);
        cur.append(n(x0 + r)).append(' ').append(n(y1)).append(" l ");
        curve(x0 + r - k, y1, x0, y1 - r + k, x0, y1 - r);
        cur.append(n(x0)).append(' ').append(n(y0 + r)).append(" l ");
        curve(x0, y0 + r - k, x0 + r - k, y0, x0 + r, y0);
        if (fill >= 0 && stroke >= 0) {
            cur.append("h B\n");
        } else if (fill >= 0) {
            cur.append("h f\n");
        } else {
            cur.append("h S\n");
        }
    }

    private void curve(float ax, float ay, float bx, float by, float cx, float cy) {
        cur.append(n(ax)).append(' ').append(n(ay)).append(' ')
                .append(n(bx)).append(' ').append(n(by)).append(' ')
                .append(n(cx)).append(' ').append(n(cy)).append(" c ");
    }

    public void line(float x1, float y1, float x2, float y2, int rgb, float lineWidth) {
        strokeColor(rgb);
        cur.append(n(lineWidth)).append(" w ")
                .append(n(x1)).append(' ').append(n(pageH - y1)).append(" m ")
                .append(n(x2)).append(' ').append(n(pageH - y2)).append(" l S\n");
    }

    public void dottedLine(float x1, float y, float x2, int rgb, float lineWidth) {
        strokeColor(rgb);
        cur.append("[1 2] 0 d ").append(n(lineWidth)).append(" w ")
                .append(n(x1)).append(' ').append(n(pageH - y)).append(" m ")
                .append(n(x2)).append(' ').append(n(pageH - y)).append(" l S [] 0 d\n");
    }

    /** Écrit du texte ; {@code baseline} est la ligne de base, mesurée depuis le haut de la page. */
    public void text(float x, float baseline, PdfFont font, float size, int rgb, String s) {
        if (s == null || s.isEmpty()) return;
        fillColor(rgb);
        cur.append("BT /").append(font.resourceName).append(' ').append(n(size)).append(" Tf ")
                .append(n(x)).append(' ').append(n(pageH - baseline)).append(" Td (");
        appendEscaped(cur, s);
        cur.append(") Tj ET\n");
    }

    /**
     * Ajoute une image JPEG au document (sans la recompresser).
     * @return l'identifiant de l'image, ou -1 si les données ne sont pas un JPEG exploitable
     */
    public int addJpeg(byte[] data) {
        return addJpeg(data, null);
    }

    /**
     * Ajoute une image JPEG au document (sans la recompresser), avec le nom de la photo dans l'application
     * ({@code tag}, facultatif) pour pouvoir la retrouver lors d'une réimportation du PDF.
     * @return l'identifiant de l'image, ou -1 si les données ne sont pas un JPEG exploitable
     */
    public int addJpeg(byte[] data, String tag) {
        int[] info = jpegInfo(data);
        if (info == null) return -1;
        int comps = info[2];
        if (comps != 1 && comps != 3 && comps != 4) return -1;
        images.add(new Image(data, info[0], info[1], comps, tag));
        return images.size() - 1;
    }

    /**
     * Joint un fichier au PDF (panneau « Pièces jointes » des lecteurs PDF ; rien n'apparaît à l'impression).
     * @param format version du format des données, enregistrée sous la clé {@code /EDLData}
     */
    public void attach(String fileName, String mimeType, String description, byte[] data, int format) {
        attachment = new Attachment(fileName, mimeType, description == null ? "" : description, data, format);
    }

    public int imageWidth(int id) {
        return images.get(id).width;
    }

    public int imageHeight(int id) {
        return images.get(id).height;
    }

    public void drawImage(int id, float x, float y, float w, float h) {
        cur.append("q ").append(n(w)).append(" 0 0 ").append(n(h)).append(' ')
                .append(n(x)).append(' ').append(n(pageH - y - h)).append(" cm /Im")
                .append(id + 1).append(" Do Q\n");
    }

    // ---------------------------------------------------------------- Écriture

    public void write(OutputStream os) throws IOException {
        if (pages.isEmpty()) newPage();
        Counter out = new Counter(new BufferedOutputStream(os, 65536));

        final int catalog = 1;
        final int pagesObj = 2;
        final int resources = 3;
        final int info = 4;
        final int firstImage = 5;
        final int firstPage = firstImage + images.size();
        final List<Link> links = resolvedLinks();
        final int firstAnnot = firstPage + pages.size() * 2;
        final int fileObj = firstAnnot + links.size();
        final int specObj = fileObj + 1;
        final int objectCount = attachment == null ? fileObj - 1 : specObj;
        long[] offsets = new long[objectCount + 1];

        out.ascii("%PDF-1.7\n");
        out.raw(new byte[]{'%', (byte) 0xE2, (byte) 0xE3, (byte) 0xCF, (byte) 0xD3, '\n'});

        offsets[catalog] = out.count;
        String names = attachment == null ? ""
                : " /Names << /EmbeddedFiles << /Names [" + asciiString(attachment.fileName) + " " + specObj
                + " 0 R] >> >>";
        out.ascii(catalog + " 0 obj\n<< /Type /Catalog /Pages " + pagesObj + " 0 R" + names + " >>\nendobj\n");

        offsets[pagesObj] = out.count;
        StringBuilder kids = new StringBuilder();
        for (int i = 0; i < pages.size(); i++) {
            kids.append(firstPage + i * 2).append(" 0 R ");
        }
        out.ascii(pagesObj + " 0 obj\n<< /Type /Pages /Kids [" + kids + "] /Count " + pages.size() + " >>\nendobj\n");

        offsets[resources] = out.count;
        StringBuilder res = new StringBuilder();
        res.append(resources).append(" 0 obj\n<< /ProcSet [/PDF /Text /ImageB /ImageC] /Font <<");
        for (PdfFont f : PdfFont.values()) {
            res.append(" /").append(f.resourceName).append(" << /Type /Font /Subtype /Type1 /BaseFont /")
                    .append(f.baseFont).append(" /Encoding /WinAnsiEncoding >>");
        }
        res.append(" >>");
        if (!images.isEmpty()) {
            res.append(" /XObject <<");
            for (int i = 0; i < images.size(); i++) {
                res.append(" /Im").append(i + 1).append(' ').append(firstImage + i).append(" 0 R");
            }
            res.append(" >>");
        }
        res.append(" >>\nendobj\n");
        out.ascii(res.toString());

        offsets[info] = out.count;
        out.ascii(info + " 0 obj\n<< /Title " + pdfString(title) + " /Author " + pdfString(author)
                + " /Subject " + pdfString(subject) + " /Creator (EDL - Etat des lieux) /Producer (EDL)"
                + " /CreationDate (" + pdfDate() + ") >>\nendobj\n");

        for (int i = 0; i < images.size(); i++) {
            Image img = images.get(i);
            offsets[firstImage + i] = out.count;
            String cs = img.components == 1 ? "/DeviceGray" : img.components == 4 ? "/DeviceCMYK" : "/DeviceRGB";
            String decode = img.components == 4 ? " /Decode [1 0 1 0 1 0 1 0]" : "";
            String tag = img.tag == null ? "" : " /" + PHOTO_KEY + " " + hexString(utf8(img.tag));
            out.ascii((firstImage + i) + " 0 obj\n<< /Type /XObject /Subtype /Image /Width " + img.width
                    + " /Height " + img.height + " /ColorSpace " + cs + decode
                    + " /BitsPerComponent 8 /Filter /DCTDecode" + tag + " /Length " + img.data.length
                    + " >>\nstream\n");
            out.raw(img.data);
            out.ascii("\nendstream\nendobj\n");
        }

        for (int i = 0; i < pages.size(); i++) {
            int pageObj = firstPage + i * 2;
            int contentObj = pageObj + 1;
            StringBuilder annots = new StringBuilder();
            for (int j = 0; j < links.size(); j++) {
                if (links.get(j).page == i) annots.append(firstAnnot + j).append(" 0 R ");
            }
            offsets[pageObj] = out.count;
            out.ascii(pageObj + " 0 obj\n<< /Type /Page /Parent " + pagesObj + " 0 R /MediaBox [0 0 "
                    + n(pageW) + " " + n(pageH) + "] /Resources " + resources + " 0 R /Contents "
                    + contentObj + " 0 R"
                    + (annots.length() > 0 ? " /Annots [" + annots.toString().trim() + "]" : "")
                    + " >>\nendobj\n");
            byte[] content = deflate(latin1(pages.get(i)));
            offsets[contentObj] = out.count;
            out.ascii(contentObj + " 0 obj\n<< /Length " + content.length + " /Filter /FlateDecode >>\nstream\n");
            out.raw(content);
            out.ascii("\nendstream\nendobj\n");
        }

        for (int j = 0; j < links.size(); j++) {
            Link l = links.get(j);
            offsets[firstAnnot + j] = out.count;
            int target = firstPage + l.targetPage * 2;
            out.ascii((firstAnnot + j) + " 0 obj\n<< /Type /Annot /Subtype /Link /Rect [" + n(l.x) + " "
                    + n(pageH - l.y - l.h) + " " + n(l.x + l.w) + " " + n(pageH - l.y) + "] /Border [0 0 0] /Dest ["
                    + target + " 0 R /XYZ null " + n(pageH - l.targetY) + " null] >>\nendobj\n");
        }

        if (attachment != null) {
            byte[] packed = deflate(attachment.data);
            offsets[fileObj] = out.count;
            out.ascii(fileObj + " 0 obj\n<< /Type /EmbeddedFile /Subtype /" + nameEscape(attachment.mimeType)
                    + " /" + DATA_KEY + " " + attachment.format + " /Params << /Size " + attachment.data.length
                    + " /ModDate (" + pdfDate() + ") >> /Filter /FlateDecode /Length " + packed.length
                    + " >>\nstream\n");
            out.raw(packed);
            out.ascii("\nendstream\nendobj\n");
            offsets[specObj] = out.count;
            out.ascii(specObj + " 0 obj\n<< /Type /Filespec /F " + asciiString(attachment.fileName) + " /UF "
                    + pdfString(attachment.fileName) + " /Desc " + pdfString(attachment.description) + " /EF << /F "
                    + fileObj + " 0 R /UF " + fileObj + " 0 R >> >>\nendobj\n");
        }

        long xref = out.count;
        StringBuilder x = new StringBuilder();
        x.append("xref\n0 ").append(objectCount + 1).append('\n');
        x.append("0000000000 65535 f \n");
        for (int i = 1; i <= objectCount; i++) {
            x.append(pad10(offsets[i])).append(" 00000 n \n");
        }
        x.append("trailer\n<< /Size ").append(objectCount + 1).append(" /Root ").append(catalog)
                .append(" 0 R /Info ").append(info).append(" 0 R >>\nstartxref\n").append(xref).append("\n%%EOF\n");
        out.ascii(x.toString());
        out.flush();
    }

    // ------------------------------------------------------------------ Outils

    private void fillColor(int rgb) {
        cur.append(c((rgb >> 16) & 0xFF)).append(' ').append(c((rgb >> 8) & 0xFF)).append(' ')
                .append(c(rgb & 0xFF)).append(" rg ");
    }

    private void strokeColor(int rgb) {
        cur.append(c((rgb >> 16) & 0xFF)).append(' ').append(c((rgb >> 8) & 0xFF)).append(' ')
                .append(c(rgb & 0xFF)).append(" RG ");
    }

    private static String c(int v) {
        return n(v / 255f);
    }

    /** Nombre au format PDF (point décimal, 2 décimales max), indépendant de la langue du téléphone. */
    static String n(float v) {
        if (Float.isNaN(v) || Float.isInfinite(v)) return "0";
        long scaled = Math.round(v * 100.0);
        boolean neg = scaled < 0;
        if (neg) scaled = -scaled;
        long ip = scaled / 100;
        long fp = scaled % 100;
        StringBuilder sb = new StringBuilder(12);
        if (neg && scaled != 0) sb.append('-');
        sb.append(ip);
        if (fp != 0) {
            sb.append('.');
            if (fp % 10 == 0) {
                sb.append(fp / 10);
            } else {
                if (fp < 10) sb.append('0');
                sb.append(fp);
            }
        }
        return sb.toString();
    }

    private static String pad10(long v) {
        String s = Long.toString(v);
        StringBuilder sb = new StringBuilder(10);
        for (int i = s.length(); i < 10; i++) sb.append('0');
        return sb.append(s).toString();
    }

    static void appendEscaped(StringBuilder sb, String s) {
        for (int i = 0; i < s.length(); ) {
            int cp = s.codePointAt(i);
            i += Character.charCount(cp);
            int code = PdfFont.encode(cp);
            if (code == '(' || code == ')' || code == '\\') {
                sb.append('\\').append((char) code);
            } else if (code < 32 || code > 126) {
                sb.append('\\')
                        .append((char) ('0' + ((code >> 6) & 7)))
                        .append((char) ('0' + ((code >> 3) & 7)))
                        .append((char) ('0' + (code & 7)));
            } else {
                sb.append((char) code);
            }
        }
    }

    private static byte[] utf8(String s) {
        try {
            return s.getBytes("UTF-8");
        } catch (java.io.UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Chaîne PDF littérale ({@code (...)}) ; les caractères non ASCII sont remplacés par « _ ». */
    private static String asciiString(String s) {
        StringBuilder sb = new StringBuilder(s.length() + 2).append('(');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '(' || c == ')' || c == '\\') {
                sb.append('\\').append(c);
            } else {
                sb.append(c >= 32 && c < 127 ? c : '_');
            }
        }
        return sb.append(')').toString();
    }

    /** Chaîne PDF hexadécimale ({@code <...>}) contenant ces octets. */
    private static String hexString(byte[] bytes) {
        final String hex = "0123456789ABCDEF";
        StringBuilder sb = new StringBuilder(bytes.length * 2 + 2).append('<');
        for (byte v : bytes) sb.append(hex.charAt((v >> 4) & 0xF)).append(hex.charAt(v & 0xF));
        return sb.append('>').toString();
    }

    /** Nom PDF : les caractères hors lettres, chiffres, « - » et « . » sont écrits en #xx (ex. « / » -> #2F). */
    private static String nameEscape(String s) {
        final String hex = "0123456789ABCDEF";
        StringBuilder sb = new StringBuilder();
        for (byte v : utf8(s)) {
            int c = v & 0xFF;
            if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9') || c == '-' || c == '.') {
                sb.append((char) c);
            } else {
                sb.append('#').append(hex.charAt(c >> 4)).append(hex.charAt(c & 0xF));
            }
        }
        return sb.toString();
    }

    /** Chaîne de texte PDF en UTF-16BE (pour les métadonnées). */
    private static String pdfString(String s) {
        StringBuilder sb = new StringBuilder("<FEFF");
        final String hex = "0123456789ABCDEF";
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            sb.append(hex.charAt((ch >> 12) & 0xF)).append(hex.charAt((ch >> 8) & 0xF))
                    .append(hex.charAt((ch >> 4) & 0xF)).append(hex.charAt(ch & 0xF));
        }
        return sb.append('>').toString();
    }

    private static String pdfDate() {
        Calendar cal = Calendar.getInstance();
        return "D:" + cal.get(Calendar.YEAR) + two(cal.get(Calendar.MONTH) + 1) + two(cal.get(Calendar.DAY_OF_MONTH))
                + two(cal.get(Calendar.HOUR_OF_DAY)) + two(cal.get(Calendar.MINUTE)) + two(cal.get(Calendar.SECOND));
    }

    private static String two(int v) {
        return v < 10 ? "0" + v : Integer.toString(v);
    }

    private static byte[] latin1(CharSequence s) {
        byte[] b = new byte[s.length()];
        for (int i = 0; i < b.length; i++) b[i] = (byte) s.charAt(i);
        return b;
    }

    private static byte[] deflate(byte[] input) {
        Deflater d = new Deflater(Deflater.BEST_COMPRESSION);
        try {
            d.setInput(input);
            d.finish();
            ByteArrayOutputStream bos = new ByteArrayOutputStream(Math.max(64, input.length / 3));
            byte[] buf = new byte[16384];
            while (!d.finished()) {
                int len = d.deflate(buf);
                bos.write(buf, 0, len);
            }
            return bos.toByteArray();
        } finally {
            d.end();
        }
    }

    /** Lit largeur, hauteur et nombre de composantes d'un JPEG (marqueur SOFn). */
    static int[] jpegInfo(byte[] d) {
        if (d == null || d.length < 4 || (d[0] & 0xFF) != 0xFF || (d[1] & 0xFF) != 0xD8) return null;
        int i = 2;
        while (i + 3 < d.length) {
            if ((d[i] & 0xFF) != 0xFF) {
                i++;
                continue;
            }
            int marker = d[i + 1] & 0xFF;
            if (marker == 0xFF) {
                i++;
                continue;
            }
            i += 2;
            if (marker == 0xD8 || marker == 0x01 || (marker >= 0xD0 && marker <= 0xD7)) continue;
            if (marker == 0xD9 || marker == 0xDA) return null;
            if (i + 1 >= d.length) return null;
            int len = ((d[i] & 0xFF) << 8) | (d[i + 1] & 0xFF);
            if (len < 2) return null;
            boolean sof = marker >= 0xC0 && marker <= 0xCF && marker != 0xC4 && marker != 0xC8 && marker != 0xCC;
            if (sof) {
                if (i + 7 >= d.length) return null;
                int precision = d[i + 2] & 0xFF;
                int h = ((d[i + 3] & 0xFF) << 8) | (d[i + 4] & 0xFF);
                int w = ((d[i + 5] & 0xFF) << 8) | (d[i + 6] & 0xFF);
                int comps = d[i + 7] & 0xFF;
                if (precision != 8 || w <= 0 || h <= 0) return null;
                return new int[]{w, h, comps};
            }
            i += len;
        }
        return null;
    }

    private static final class Counter {
        private final OutputStream out;
        long count;

        Counter(OutputStream out) {
            this.out = out;
        }

        void ascii(String s) throws IOException {
            raw(latin1(s));
        }

        void raw(byte[] b) throws IOException {
            out.write(b);
            count += b.length;
        }

        void flush() throws IOException {
            out.flush();
        }
    }
}
