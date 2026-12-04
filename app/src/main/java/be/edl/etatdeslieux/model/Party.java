package be.edl.etatdeslieux.model;

import java.util.LinkedHashMap;
import java.util.Map;

/** Une partie au bail (bailleur ou locataire). */
public class Party {

    public String name = "";
    public String address = "";
    public String phone = "";
    public String email = "";

    public boolean isEmpty() {
        return name.trim().isEmpty() && address.trim().isEmpty()
                && phone.trim().isEmpty() && email.trim().isEmpty();
    }

    public Map<String, Object> toMap() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("name", name);
        m.put("address", address);
        m.put("phone", phone);
        m.put("email", email);
        return m;
    }

    public static Party fromMap(Map<String, Object> m) {
        Party p = new Party();
        p.name = MapUtil.str(m, "name");
        p.address = MapUtil.str(m, "address");
        p.phone = MapUtil.str(m, "phone");
        p.email = MapUtil.str(m, "email");
        return p;
    }
}
