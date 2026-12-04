package be.edl.etatdeslieux.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Un compteur (électricité, gaz, eau…) et son relevé. */
public class Meter {

    public String id = MapUtil.newId();
    public String type = "Électricité";
    /** Numéro de compteur ou code EAN. */
    public String number = "";
    /** Index relevé (texte libre : « 12345,6 kWh », « Jour 1234 / Nuit 567 »…). */
    public String reading = "";
    public String remarks = "";
    public List<String> photos = new ArrayList<>();
    /** Pour une sortie créée depuis l'entrée : index relevé à l'entrée. */
    public String entryReading = "";

    public Map<String, Object> toMap() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", id);
        m.put("type", type);
        m.put("number", number);
        m.put("reading", reading);
        m.put("remarks", remarks);
        m.put("photos", new ArrayList<Object>(photos));
        m.put("entryReading", entryReading);
        return m;
    }

    public static Meter fromMap(Map<String, Object> m) {
        Meter x = new Meter();
        x.id = MapUtil.id(m);
        x.type = MapUtil.str(m, "type");
        x.number = MapUtil.str(m, "number");
        x.reading = MapUtil.str(m, "reading");
        x.remarks = MapUtil.str(m, "remarks");
        x.photos = MapUtil.strings(m, "photos");
        x.entryReading = MapUtil.str(m, "entryReading");
        return x;
    }
}
