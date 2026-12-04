package be.edl.etatdeslieux.pdf;

import java.io.ByteArrayOutputStream;
import java.io.UnsupportedEncodingException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.DataFormatException;
import java.util.zip.Inflater;

/**
 * Lecture minimale d'un PDF créé par l'application : retrouve le fichier de données joint (clé {@code /EDLData})
 * et les photos JPEG portant leur nom (clé {@code /EDLPhoto}), sans interpréter les pages.
 *
 * <p>Les objets sont repérés directement dans le fichier (« N G obj »), ce qui fonctionne aussi après une
 * réécriture du PDF par un autre logiciel (renumérotation, flux d'objets, mises à jour incrémentales),
 * tant que ces données sont conservées.</p>
 */
public final class PdfReader {

    /** Ce qui a été trouvé dans le PDF. */
    public static final class Content {
        /** Données jointes (décompressées), ou null si le PDF n'en contient pas. */
        public byte[] data;
        /** Version du format des données jointes. */
        public int dataFormat;
        /** Photos JPEG, par nom de photo. */
        public final Map<String, byte[]> photos = new LinkedHashMap<>();
    }

    /** Taille maximale des données décompressées (protection contre les fichiers piégés). */
    private static final int MAX_DATA = 64 * 1024 * 1024;
    private static final int MAX_DEPTH = 64;

    private static final class Name {
        final String value;

        Name(String value) {
            this.value = value;
        }
    }

    private static final class Ref {
        final int num;

        Ref(int num) {
            this.num = num;
        }
    }

    private static final class Keyword {
        final String value;

        Keyword(String value) {
            this.value = value;
        }
    }

    private static final Object NULL = new Object();

    private final byte[] b;
    private final int n;
    private int pos;
    /** Numéro d'objet -> position juste après « obj » (la dernière définition l'emporte). */
    private final Map<Integer, Integer> objects = new HashMap<>();
    /** Positions de tous les objets, dans l'ordre du fichier. */
    private final List<Integer> order = new ArrayList<>();

    private PdfReader(byte[] pdf) {
        b = pdf;
        n = pdf.length;
    }

    /** Analyse le PDF ; ne lève pas d'exception pour un PDF abîmé (les objets illisibles sont ignorés). */
    public static Content read(byte[] pdf) {
        PdfReader r = new PdfReader(pdf);
        r.index();
        return r.collect();
    }

    // ------------------------------------------------------------------ Repérage

    private void index() {
        for (int i = 1; i + 3 <= n; i++) {
            if (b[i] != 'o' || b[i + 1] != 'b' || b[i + 2] != 'j') continue;
            int after = i + 3;
            if (after < n && !isWhite(b[after]) && !isDelim(b[after])) continue;
            int j = i - 1;
            if (!isWhite(b[j])) continue;
            while (j >= 0 && isWhite(b[j])) j--;
            int genEnd = j;
            while (j >= 0 && isDigit(b[j])) j--;
            if (j == genEnd || genEnd - j > 5 || j < 0 || !isWhite(b[j])) continue;
            while (j >= 0 && isWhite(b[j])) j--;
            int numEnd = j;
            while (j >= 0 && isDigit(b[j])) j--;
            if (j == numEnd || numEnd - j > 9) continue;
            if (j >= 0 && !isWhite(b[j]) && !isDelim(b[j])) continue;
            int num = 0;
            for (int k = j + 1; k <= numEnd; k++) num = num * 10 + (b[k] - '0');
            objects.put(num, after);
            order.add(after);
        }
    }

    private Content collect() {
        Content c = new Content();
        for (int start : order) {
            try {
                pos = start;
                Object v = parse(0);
                if (!(v instanceof Map)) continue;
                @SuppressWarnings("unchecked")
                Map<String, Object> dict = (Map<String, Object>) v;
                boolean isData = dict.containsKey(PdfDoc.DATA_KEY);
                Object tag = dict.get(PdfDoc.PHOTO_KEY);
                if (!isData && !(tag instanceof byte[])) continue;
                byte[] raw = streamData(dict);
                if (raw == null) continue;
                if (isData) {
                    byte[] decoded = decode(raw, dict.get("Filter"));
                    if (decoded != null) {
                        c.data = decoded;
                        Object f = dict.get(PdfDoc.DATA_KEY);
                        c.dataFormat = f instanceof Number ? ((Number) f).intValue() : 0;
                    }
                } else if (isFilter(dict.get("Filter"), "DCTDecode") && raw.length > 2
                        && (raw[0] & 0xFF) == 0xFF && (raw[1] & 0xFF) == 0xD8) {
                    c.photos.put(utf8((byte[]) tag), raw);
                }
            } catch (RuntimeException e) {
                // objet illisible : ignoré
            }
        }
        return c;
    }

    // ------------------------------------------------------------------ Flux

    /** Données brutes du flux qui suit le dictionnaire tout juste lu, ou null s'il n'y en a pas. */
    private byte[] streamData(Map<String, Object> dict) {
        skipSpace();
        if (!matches(pos, "stream")) return null;
        int p = pos + 6;
        if (p < n && b[p] == '\r') p++;
        if (p < n && b[p] == '\n') p++;
        int start = p;
        int len = length(dict.get("Length"));
        if (len >= 0 && start + len <= n && endstreamAt(start + len)) return copy(start, start + len);
        int end = indexOf("endstream", start);
        if (end < 0) return null;
        int e = end;
        if (e > start && b[e - 1] == '\n') e--;
        if (e > start && b[e - 1] == '\r') e--;
        return copy(start, e);
    }

    private int length(Object v) {
        if (v instanceof Ref) {
            Integer at = objects.get(((Ref) v).num);
            if (at == null) return -1;
            int saved = pos;
            try {
                pos = at;
                v = parse(0);
            } catch (RuntimeException e) {
                v = null;
            } finally {
                pos = saved;
            }
        }
        if (v instanceof Long) {
            long l = (Long) v;
            return l >= 0 && l <= Integer.MAX_VALUE ? (int) l : -1;
        }
        return -1;
    }

    private boolean endstreamAt(int p) {
        while (p < n && isWhite(b[p])) p++;
        return matches(p, "endstream");
    }

    private static boolean isFilter(Object filter, String name) {
        if (filter instanceof Name) return name.equals(((Name) filter).value);
        if (filter instanceof List && ((List<?>) filter).size() == 1) return isFilter(((List<?>) filter).get(0), name);
        return false;
    }

    /** Décode un flux sans filtre ou compressé (FlateDecode) ; null pour les autres filtres. */
    private static byte[] decode(byte[] raw, Object filter) {
        if (filter == null) return raw;
        if (!isFilter(filter, "FlateDecode")) return null;
        Inflater inf = new Inflater();
        try {
            inf.setInput(raw);
            ByteArrayOutputStream out = new ByteArrayOutputStream(Math.max(256, raw.length * 4));
            byte[] buf = new byte[16384];
            while (!inf.finished()) {
                int k = inf.inflate(buf);
                if (k == 0) {
                    if (inf.needsInput() || inf.needsDictionary()) break;
                }
                out.write(buf, 0, k);
                if (out.size() > MAX_DATA) return null;
            }
            return out.toByteArray();
        } catch (DataFormatException e) {
            return null;
        } finally {
            inf.end();
        }
    }

    // ------------------------------------------------------------- Syntaxe PDF

    private Object parse(int depth) {
        if (depth > MAX_DEPTH) throw new IllegalStateException("trop imbriqué");
        skipSpace();
        if (pos >= n) throw new IllegalStateException("fin du fichier");
        int c = b[pos] & 0xFF;
        if (c == '<') {
            if (pos + 1 < n && b[pos + 1] == '<') {
                pos += 2;
                return dictionary(depth);
            }
            pos++;
            return hexString();
        }
        if (c == '[') {
            pos++;
            return array(depth);
        }
        if (c == '(') {
            pos++;
            return literalString();
        }
        if (c == '/') {
            pos++;
            return new Name(name());
        }
        if (c == '+' || c == '-' || c == '.' || (c >= '0' && c <= '9')) return numberOrRef();
        String word = regular();
        if (word.isEmpty()) throw new IllegalStateException("caractère inattendu");
        if ("true".equals(word)) return Boolean.TRUE;
        if ("false".equals(word)) return Boolean.FALSE;
        if ("null".equals(word)) return NULL;
        return new Keyword(word);
    }

    private Map<String, Object> dictionary(int depth) {
        Map<String, Object> m = new HashMap<>();
        while (true) {
            skipSpace();
            if (pos + 1 < n && b[pos] == '>' && b[pos + 1] == '>') {
                pos += 2;
                return m;
            }
            if (pos >= n || b[pos] != '/') throw new IllegalStateException("clé attendue");
            pos++;
            String key = name();
            Object value = parse(depth + 1);
            if (value instanceof Keyword) throw new IllegalStateException("valeur attendue");
            m.put(key, value);
        }
    }

    private List<Object> array(int depth) {
        List<Object> list = new ArrayList<>();
        while (true) {
            skipSpace();
            if (pos < n && b[pos] == ']') {
                pos++;
                return list;
            }
            Object value = parse(depth + 1);
            if (value instanceof Keyword) throw new IllegalStateException("valeur attendue");
            list.add(value);
        }
    }

    private Object numberOrRef() {
        int start = pos;
        boolean real = false;
        while (pos < n) {
            int c = b[pos];
            if (c == '.') {
                real = true;
            } else if (!(c == '+' || c == '-' || (c >= '0' && c <= '9'))) {
                break;
            }
            pos++;
        }
        String token = ascii(start, pos);
        if (real || token.length() > 18) return Double.parseDouble(token);
        long value = Long.parseLong(token.startsWith("+") ? token.substring(1) : token);
        // Référence « N G R » ?
        int saved = pos;
        skipSpace();
        int g = pos;
        while (pos < n && isDigit(b[pos])) pos++;
        if (pos > g && pos - g <= 5) {
            skipSpace();
            if (pos < n && b[pos] == 'R' && (pos + 1 >= n || isWhite(b[pos + 1]) || isDelim(b[pos + 1]))
                    && value >= 0 && value <= Integer.MAX_VALUE) {
                pos++;
                return new Ref((int) value);
            }
        }
        pos = saved;
        return value;
    }

    private String name() {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        while (pos < n && !isWhite(b[pos]) && !isDelim(b[pos])) {
            int c = b[pos] & 0xFF;
            if (c == '#' && pos + 2 < n && hex(b[pos + 1]) >= 0 && hex(b[pos + 2]) >= 0) {
                out.write(hex(b[pos + 1]) * 16 + hex(b[pos + 2]));
                pos += 3;
            } else {
                out.write(c);
                pos++;
            }
        }
        return utf8(out.toByteArray());
    }

    private byte[] hexString() {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        int high = -1;
        while (pos < n && b[pos] != '>') {
            int h = hex(b[pos]);
            pos++;
            if (h < 0) {
                if (isWhite(b[pos - 1])) continue;
                throw new IllegalStateException("chaîne hexadécimale invalide");
            }
            if (high < 0) {
                high = h;
            } else {
                out.write(high * 16 + h);
                high = -1;
            }
        }
        if (pos >= n) throw new IllegalStateException("chaîne non terminée");
        pos++;
        if (high >= 0) out.write(high * 16);
        return out.toByteArray();
    }

    private byte[] literalString() {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        int level = 1;
        while (pos < n) {
            int c = b[pos++] & 0xFF;
            if (c == '\\') {
                if (pos >= n) break;
                int e = b[pos++] & 0xFF;
                switch (e) {
                    case 'n': out.write('\n'); break;
                    case 'r': out.write('\r'); break;
                    case 't': out.write('\t'); break;
                    case 'b': out.write('\b'); break;
                    case 'f': out.write('\f'); break;
                    case '\r':
                        if (pos < n && b[pos] == '\n') pos++;
                        break;
                    case '\n':
                        break;
                    default:
                        if (e >= '0' && e <= '7') {
                            int v = e - '0';
                            for (int k = 0; k < 2 && pos < n && b[pos] >= '0' && b[pos] <= '7'; k++) {
                                v = v * 8 + (b[pos++] - '0');
                            }
                            out.write(v & 0xFF);
                        } else {
                            out.write(e);
                        }
                        break;
                }
            } else if (c == '(') {
                level++;
                out.write(c);
            } else if (c == ')') {
                if (--level == 0) return out.toByteArray();
                out.write(c);
            } else if (c == '\r') {
                if (pos < n && b[pos] == '\n') pos++;
                out.write('\n');
            } else {
                out.write(c);
            }
        }
        throw new IllegalStateException("chaîne non terminée");
    }

    private String regular() {
        int start = pos;
        while (pos < n && !isWhite(b[pos]) && !isDelim(b[pos])) pos++;
        return ascii(start, pos);
    }

    private void skipSpace() {
        while (pos < n) {
            if (isWhite(b[pos])) {
                pos++;
            } else if (b[pos] == '%') {
                while (pos < n && b[pos] != '\n' && b[pos] != '\r') pos++;
            } else {
                return;
            }
        }
    }

    // ------------------------------------------------------------------ Outils

    private boolean matches(int p, String word) {
        if (p < 0 || p + word.length() > n) return false;
        for (int k = 0; k < word.length(); k++) {
            if (b[p + k] != word.charAt(k)) return false;
        }
        return true;
    }

    private int indexOf(String word, int from) {
        for (int p = Math.max(0, from); p + word.length() <= n; p++) {
            if (b[p] == word.charAt(0) && matches(p, word)) return p;
        }
        return -1;
    }

    private byte[] copy(int from, int to) {
        byte[] out = new byte[to - from];
        System.arraycopy(b, from, out, 0, out.length);
        return out;
    }

    private String ascii(int from, int to) {
        StringBuilder sb = new StringBuilder(to - from);
        for (int k = from; k < to; k++) sb.append((char) (b[k] & 0xFF));
        return sb.toString();
    }

    private static String utf8(byte[] bytes) {
        try {
            return new String(bytes, "UTF-8");
        } catch (UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }

    private static boolean isWhite(byte c) {
        return c == 0 || c == 9 || c == 10 || c == 12 || c == 13 || c == 32;
    }

    private static boolean isDelim(byte c) {
        return c == '(' || c == ')' || c == '<' || c == '>' || c == '[' || c == ']' || c == '{' || c == '}'
                || c == '/' || c == '%';
    }

    private static boolean isDigit(byte c) {
        return c >= '0' && c <= '9';
    }

    private static int hex(byte c) {
        if (c >= '0' && c <= '9') return c - '0';
        if (c >= 'a' && c <= 'f') return c - 'a' + 10;
        if (c >= 'A' && c <= 'F') return c - 'A' + 10;
        return -1;
    }
}
