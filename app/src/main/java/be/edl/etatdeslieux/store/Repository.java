package be.edl.etatdeslieux.store;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.Charset;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import be.edl.etatdeslieux.model.Element;
import be.edl.etatdeslieux.model.Inspection;
import be.edl.etatdeslieux.model.KeyItem;
import be.edl.etatdeslieux.model.MapUtil;
import be.edl.etatdeslieux.model.Meter;
import be.edl.etatdeslieux.model.Room;

/**
 * Stockage des états des lieux : un fichier JSON par état des lieux
 * (dossier « inspections ») et un dossier de photos par état des lieux (dossier « photos »).
 * Aucune dépendance Android : la classe reçoit simplement le dossier de l'application.
 */
public final class Repository {

    private static final Charset UTF8 = Charset.forName("UTF-8");
    private static Repository instance;

    public static synchronized Repository get(File filesDir) {
        if (instance == null) instance = new Repository(filesDir);
        return instance;
    }

    private final File inspectionsDir;
    private final File photosRoot;
    private final Map<String, Inspection> cache = new HashMap<>();
    private boolean allLoaded;

    public Repository(File filesDir) {
        inspectionsDir = new File(filesDir, "inspections");
        photosRoot = new File(filesDir, "photos");
        //noinspection ResultOfMethodCallIgnored
        inspectionsDir.mkdirs();
        //noinspection ResultOfMethodCallIgnored
        photosRoot.mkdirs();
    }

    /** Tous les états des lieux, du plus récemment modifié au plus ancien. */
    public synchronized List<Inspection> all() {
        if (!allLoaded) {
            File[] files = inspectionsDir.listFiles();
            if (files != null) {
                for (File f : files) {
                    String n = f.getName();
                    if (!n.endsWith(".json")) continue;
                    String id = n.substring(0, n.length() - 5);
                    if (cache.containsKey(id)) continue;
                    Inspection i = readFile(f);
                    if (i != null) {
                        i.id = id;
                        cache.put(id, i);
                    }
                }
            }
            allLoaded = true;
        }
        List<Inspection> list = new ArrayList<>(cache.values());
        Collections.sort(list, new Comparator<Inspection>() {
            @Override
            public int compare(Inspection a, Inspection b) {
                return Long.compare(b.updatedAt, a.updatedAt);
            }
        });
        return list;
    }

    public synchronized Inspection get(String id) {
        if (id == null) return null;
        Inspection i = cache.get(id);
        if (i == null) {
            File f = jsonFile(id);
            if (f.exists()) {
                i = readFile(f);
                if (i != null) {
                    i.id = id;
                    cache.put(id, i);
                }
            }
        }
        return i;
    }

    public synchronized Inspection create(String inspectorName) {
        Inspection i = new Inspection();
        i.createdAt = System.currentTimeMillis();
        i.date = today();
        i.inspector = inspectorName == null ? "" : inspectorName.trim();
        save(i);
        return i;
    }

    /** Enregistre l'état des lieux sur disque. Retourne false en cas d'échec (disque plein…). */
    public synchronized boolean save(Inspection i) {
        i.updatedAt = System.currentTimeMillis();
        if (i.createdAt == 0) i.createdAt = i.updatedAt;
        cache.put(i.id, i);
        File target = jsonFile(i.id);
        File tmp = new File(inspectionsDir, i.id + ".json.tmp");
        try {
            writeBytes(tmp, Json.stringify(i.toMap()).getBytes(UTF8));
            if (!tmp.renameTo(target)) {
                //noinspection ResultOfMethodCallIgnored
                target.delete();
                if (!tmp.renameTo(target)) return false;
            }
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    public synchronized void delete(String id) {
        cache.remove(id);
        //noinspection ResultOfMethodCallIgnored
        jsonFile(id).delete();
        deleteRecursive(new File(photosRoot, id));
    }

    /** Copie complète (photos comprises). */
    public synchronized Inspection duplicate(Inspection src) {
        Inspection c = deepCopy(src);
        renewIds(c);
        unlock(c);
        c.createdAt = System.currentTimeMillis();
        copyPhotos(src.id, c.id, c.allPhotos());
        save(c);
        return c;
    }

    /**
     * Enregistre un état des lieux importé d'un PDF, avec ses photos.
     * @param asCopy nouvel identifiant (l'état des lieux existe déjà sur ce téléphone)
     * @return false si l'enregistrement a échoué (mémoire pleine…)
     */
    public synchronized boolean addImported(Inspection insp, Map<String, byte[]> photos, boolean asCopy) {
        if (asCopy || get(insp.id) != null) renewIds(insp);
        File dir = photoDir(insp.id);
        try {
            for (Map.Entry<String, byte[]> e : photos.entrySet()) writeBytes(new File(dir, e.getKey()), e.getValue());
        } catch (IOException e) {
            deleteRecursive(dir);
            return false;
        }
        if (save(insp)) return true;
        cache.remove(insp.id);
        deleteRecursive(dir);
        return false;
    }

    /**
     * Crée l'état des lieux de sortie à partir d'un état des lieux d'entrée :
     * mêmes pièces et éléments, état d'entrée mémorisé pour la comparaison, sans les photos.
     */
    public synchronized Inspection createExitFrom(Inspection entry) {
        Inspection c = deepCopy(entry);
        renewIds(c);
        unlock(c);
        c.createdAt = System.currentTimeMillis();
        c.type = Inspection.SORTIE;
        c.date = today();
        c.time = "";
        c.sourceId = entry.id;
        c.sourceDate = entry.date;
        c.generalRemarks = "";
        for (Meter m : c.meters) {
            m.entryReading = m.reading;
            m.reading = "";
            m.remarks = "";
            m.photos.clear();
        }
        for (Room r : c.rooms) {
            r.photos.clear();
            r.remarks = "";
            for (Element e : r.elements) {
                e.entryCondition = e.condition;
                e.entryRemarks = e.remarks;
                e.remarks = "";
                e.photos.clear();
            }
        }
        for (KeyItem k : c.keys) {
            k.remarks = "";
            k.photos.clear();
        }
        save(c);
        return c;
    }

    // ---------------------------------------------------------------- Photos

    public File photoDir(String inspectionId) {
        File d = new File(photosRoot, inspectionId);
        //noinspection ResultOfMethodCallIgnored
        d.mkdirs();
        return d;
    }

    public File photoFile(String inspectionId, String photoName) {
        return new File(photoDir(inspectionId), photoName);
    }

    public static String newPhotoName() {
        return "IMG_" + MapUtil.newId().replace("-", "") + ".jpg";
    }

    public void deletePhotos(String inspectionId, Collection<String> names) {
        File dir = photoDir(inspectionId);
        for (String n : names) {
            //noinspection ResultOfMethodCallIgnored
            new File(dir, n).delete();
        }
    }

    /** Supprime les fichiers photo qui ne sont plus utilisés par l'état des lieux. */
    public synchronized int cleanOrphanPhotos(Inspection i) {
        Set<String> used = new HashSet<>(i.allPhotos());
        File[] files = photoDir(i.id).listFiles();
        int n = 0;
        if (files != null) {
            for (File f : files) {
                if (!used.contains(f.getName()) && f.delete()) n++;
            }
        }
        return n;
    }

    // ---------------------------------------------------------------- Outils

    public static String today() {
        return new SimpleDateFormat("dd/MM/yyyy", Locale.FRANCE).format(new Date());
    }

    private File jsonFile(String id) {
        return new File(inspectionsDir, id + ".json");
    }

    private static Inspection readFile(File f) {
        try {
            String text = new String(readBytes(f), UTF8);
            return Inspection.fromMap(Json.parseObject(text));
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    private static Inspection deepCopy(Inspection src) {
        return Inspection.fromMap(Json.parseObject(Json.stringify(src.toMap())));
    }

    /** Une copie n'est jamais verrouillée. */
    private static void unlock(Inspection c) {
        c.locked = false;
        c.lockedAt = 0;
        c.frozenIntro = "";
        c.frozenSignature = "";
    }

    private static void renewIds(Inspection c) {
        c.id = MapUtil.newId();
        for (Meter m : c.meters) m.id = MapUtil.newId();
        for (KeyItem k : c.keys) k.id = MapUtil.newId();
        for (Room r : c.rooms) {
            r.id = MapUtil.newId();
            for (Element e : r.elements) e.id = MapUtil.newId();
        }
    }

    private void copyPhotos(String fromId, String toId, List<String> names) {
        File from = photoDir(fromId);
        File to = photoDir(toId);
        for (String n : names) {
            File src = new File(from, n);
            if (!src.exists()) continue;
            try {
                writeBytes(new File(to, n), readBytes(src));
            } catch (IOException ignored) {
                // photo non copiée : elle apparaîtra comme manquante
            }
        }
    }

    public static byte[] readBytes(File f) throws IOException {
        InputStream in = new FileInputStream(f);
        try {
            ByteArrayOutputStream bos = new ByteArrayOutputStream((int) Math.max(1024, f.length()));
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
            return bos.toByteArray();
        } finally {
            in.close();
        }
    }

    public static void writeBytes(File f, byte[] data) throws IOException {
        OutputStream out = new FileOutputStream(f);
        try {
            out.write(data);
            out.flush();
        } finally {
            out.close();
        }
    }

    private static void deleteRecursive(File f) {
        if (f.isDirectory()) {
            File[] children = f.listFiles();
            if (children != null) {
                for (File c : children) deleteRecursive(c);
            }
        }
        //noinspection ResultOfMethodCallIgnored
        f.delete();
    }
}
