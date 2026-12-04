package be.edl.etatdeslieux.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Une pièce du bien (cuisine, chambre…), avec ses éléments. */
public class Room {

    public String id = MapUtil.newId();
    public String name = "";
    public String remarks = "";
    /** Photos d'ensemble de la pièce. */
    public List<String> photos = new ArrayList<>();
    public List<Element> elements = new ArrayList<>();

    public Room() {
    }

    public Room(String name) {
        this.name = name;
    }

    public Element findElement(String elementId) {
        if (elementId == null) return null;
        for (Element e : elements) {
            if (elementId.equals(e.id)) return e;
        }
        return null;
    }

    public int indexOfElement(String elementId) {
        for (int i = 0; i < elements.size(); i++) {
            if (elements.get(i).id.equals(elementId)) return i;
        }
        return -1;
    }

    public int evaluatedCount() {
        int n = 0;
        for (Element e : elements) {
            if (e.isEvaluated()) n++;
        }
        return n;
    }

    public int photoCount() {
        int n = photos.size();
        for (Element e : elements) n += e.photos.size();
        return n;
    }

    /** Toutes les photos de la pièce (vue d'ensemble puis éléments). */
    public List<String> allPhotos() {
        List<String> out = new ArrayList<>(photos);
        for (Element e : elements) out.addAll(e.photos);
        return out;
    }

    /** Copie de la pièce (nouveaux identifiants) sans les photos. */
    public Room copyWithoutPhotos(String newName) {
        Room r = Room.fromMap(toMap());
        r.id = MapUtil.newId();
        r.name = newName;
        r.photos.clear();
        for (Element e : r.elements) {
            e.id = MapUtil.newId();
            e.photos.clear();
        }
        return r;
    }

    public Map<String, Object> toMap() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", id);
        m.put("name", name);
        m.put("remarks", remarks);
        m.put("photos", new ArrayList<Object>(photos));
        List<Object> list = new ArrayList<>();
        for (Element e : elements) list.add(e.toMap());
        m.put("elements", list);
        return m;
    }

    public static Room fromMap(Map<String, Object> m) {
        Room r = new Room();
        r.id = MapUtil.id(m);
        r.name = MapUtil.str(m, "name");
        r.remarks = MapUtil.str(m, "remarks");
        r.photos = MapUtil.strings(m, "photos");
        for (Map<String, Object> em : MapUtil.maps(m, "elements")) {
            r.elements.add(Element.fromMap(em));
        }
        return r;
    }
}
