package be.edl.etatdeslieux.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Clés, badges, télécommandes remis. */
public class KeyItem {

    public String id = MapUtil.newId();
    public String description = "";
    public int quantity = 1;
    public String remarks = "";
    public List<String> photos = new ArrayList<>();

    public Map<String, Object> toMap() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", id);
        m.put("description", description);
        m.put("quantity", quantity);
        m.put("remarks", remarks);
        m.put("photos", new ArrayList<Object>(photos));
        return m;
    }

    public static KeyItem fromMap(Map<String, Object> m) {
        KeyItem k = new KeyItem();
        k.id = MapUtil.id(m);
        k.description = MapUtil.str(m, "description");
        k.quantity = Math.max(0, MapUtil.integer(m, "quantity", 1));
        k.remarks = MapUtil.str(m, "remarks");
        k.photos = MapUtil.strings(m, "photos");
        return k;
    }
}
