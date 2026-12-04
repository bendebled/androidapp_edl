package be.edl.etatdeslieux.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Un élément d'une pièce (sol, mur, porte, lit…). */
public class Element {

    public String id = MapUtil.newId();
    public String name = "";
    public int quantity = 1;
    /** Voir {@link Condition}. */
    public String condition = Condition.NONE;
    /** Nature, matériau, couleur… (ex. « Parquet chêne »). */
    public String description = "";
    /** Observations, défauts constatés. */
    public String remarks = "";
    /** Noms des fichiers photo (dans le dossier photo de l'état des lieux). */
    public List<String> photos = new ArrayList<>();

    /** Pour un état des lieux de sortie créé à partir de l'entrée : état et remarques à l'entrée. */
    public String entryCondition = Condition.NONE;
    public String entryRemarks = "";

    public Element() {
    }

    public Element(String name) {
        this.name = name;
    }

    public boolean isEvaluated() {
        return Condition.isSet(condition);
    }

    /** Copie de l'élément (nouvel identifiant) sans les photos. */
    public Element copyWithoutPhotos() {
        Element e = Element.fromMap(toMap());
        e.id = MapUtil.newId();
        e.photos.clear();
        return e;
    }

    public Map<String, Object> toMap() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", id);
        m.put("name", name);
        m.put("quantity", quantity);
        m.put("condition", condition);
        m.put("description", description);
        m.put("remarks", remarks);
        m.put("photos", new ArrayList<Object>(photos));
        m.put("entryCondition", entryCondition);
        m.put("entryRemarks", entryRemarks);
        return m;
    }

    public static Element fromMap(Map<String, Object> m) {
        Element e = new Element();
        e.id = MapUtil.id(m);
        e.name = MapUtil.str(m, "name");
        e.quantity = Math.max(1, MapUtil.integer(m, "quantity", 1));
        e.condition = MapUtil.str(m, "condition");
        e.description = MapUtil.str(m, "description");
        e.remarks = MapUtil.str(m, "remarks");
        e.photos = MapUtil.strings(m, "photos");
        e.entryCondition = MapUtil.str(m, "entryCondition");
        e.entryRemarks = MapUtil.str(m, "entryRemarks");
        return e;
    }
}
