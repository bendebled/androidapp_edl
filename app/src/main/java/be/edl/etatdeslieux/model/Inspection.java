package be.edl.etatdeslieux.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Un état des lieux complet. */
public class Inspection {

    public static final String ENTREE = "entree";
    public static final String SORTIE = "sortie";

    public String id = MapUtil.newId();
    public long createdAt;
    public long updatedAt;

    public String type = ENTREE;
    /** Date au format jj/mm/aaaa. */
    public String date = "";
    /** Heure au format hh:mm (facultatif). */
    public String time = "";

    // Le bien
    public String street = "";
    public String postalCode = "";
    public String city = "";
    public String propertyType = "";
    public String propertyDetails = "";

    // Les parties
    public Party landlord = new Party();
    /** Locataires (au moins un). */
    public List<Party> tenants = new ArrayList<>(Collections.singletonList(new Party()));
    /** Personne qui établit l'état des lieux (facultatif). */
    public String inspector = "";

    public List<Meter> meters = new ArrayList<>();
    public List<KeyItem> keys = new ArrayList<>();
    public List<Room> rooms = new ArrayList<>();
    public String generalRemarks = "";

    /** Si cette sortie a été créée à partir d'un état des lieux d'entrée. */
    public String sourceId = "";
    public String sourceDate = "";

    /** Verrouillé : plus aucune modification n'est possible dans l'application. */
    public boolean locked;
    public long lockedAt;
    /** Textes du PDF (introduction, texte de signature) figés au moment du verrouillage. */
    public String frozenIntro = "";
    public String frozenSignature = "";

    public boolean isExit() {
        return SORTIE.equals(type);
    }

    /** Vrai si les colonnes « entrée / sortie » doivent être comparées. */
    public boolean hasEntryComparison() {
        return isExit() && !sourceId.isEmpty();
    }

    public String typeLabel() {
        return isExit() ? "Sortie" : "Entrée";
    }

    public String titleLabel() {
        return isExit() ? "État des lieux de sortie" : "État des lieux d'entrée";
    }

    public String fullAddress() {
        StringBuilder sb = new StringBuilder();
        if (!street.trim().isEmpty()) sb.append(street.trim());
        String pc = (postalCode.trim() + " " + city.trim()).trim();
        if (!pc.isEmpty()) {
            if (sb.length() > 0) sb.append(", ");
            sb.append(pc);
        }
        return sb.toString();
    }

    /** Titre court pour les listes. */
    public String displayTitle() {
        String a = fullAddress();
        return a.isEmpty() ? "Adresse non renseignée" : a;
    }

    public Room findRoom(String roomId) {
        if (roomId == null) return null;
        for (Room r : rooms) {
            if (roomId.equals(r.id)) return r;
        }
        return null;
    }

    public int indexOfRoom(String roomId) {
        for (int i = 0; i < rooms.size(); i++) {
            if (rooms.get(i).id.equals(roomId)) return i;
        }
        return -1;
    }

    public KeyItem findKey(String keyId) {
        if (keyId == null) return null;
        for (KeyItem k : keys) {
            if (keyId.equals(k.id)) return k;
        }
        return null;
    }

    /** Noms des locataires renseignés, séparés par des virgules. */
    public String tenantNames() {
        StringBuilder sb = new StringBuilder();
        for (Party p : tenants) {
            String n = p.name.trim();
            if (n.isEmpty()) continue;
            if (sb.length() > 0) sb.append(", ");
            sb.append(n);
        }
        return sb.toString();
    }

    public Meter findMeter(String meterId) {
        if (meterId == null) return null;
        for (Meter m : meters) {
            if (meterId.equals(m.id)) return m;
        }
        return null;
    }

    public int elementCount() {
        int n = 0;
        for (Room r : rooms) n += r.elements.size();
        return n;
    }

    public int evaluatedCount() {
        int n = 0;
        for (Room r : rooms) n += r.evaluatedCount();
        return n;
    }

    public int photoCount() {
        int n = 0;
        for (Meter m : meters) n += m.photos.size();
        for (KeyItem k : keys) n += k.photos.size();
        for (Room r : rooms) n += r.photoCount();
        return n;
    }

    /** Toutes les photos référencées par cet état des lieux. */
    public List<String> allPhotos() {
        List<String> out = new ArrayList<>();
        for (Meter m : meters) out.addAll(m.photos);
        for (KeyItem k : keys) out.addAll(k.photos);
        for (Room r : rooms) out.addAll(r.allPhotos());
        return out;
    }

    /** Toutes les listes de photos (compteurs, clés, pièces, éléments), telles quelles (modifiables). */
    public List<List<String>> photoLists() {
        List<List<String>> out = new ArrayList<>();
        for (Meter m : meters) out.add(m.photos);
        for (KeyItem k : keys) out.add(k.photos);
        for (Room r : rooms) {
            out.add(r.photos);
            for (Element e : r.elements) out.add(e.photos);
        }
        return out;
    }

    /** Retire la photo de l'endroit où elle est référencée. Retourne false si elle n'a pas été trouvée. */
    public boolean removePhoto(String photoName) {
        for (Meter m : meters) {
            if (m.photos.remove(photoName)) return true;
        }
        for (KeyItem k : keys) {
            if (k.photos.remove(photoName)) return true;
        }
        for (Room r : rooms) {
            if (r.photos.remove(photoName)) return true;
            for (Element e : r.elements) {
                if (e.photos.remove(photoName)) return true;
            }
        }
        return false;
    }

    /** Liste (pièce, élément, compteur ou clés) qui contient la photo ; liste vide si elle est introuvable. */
    public List<String> photoGroup(String photoName) {
        for (Meter m : meters) {
            if (m.photos.contains(photoName)) return m.photos;
        }
        for (KeyItem k : keys) {
            if (k.photos.contains(photoName)) return k.photos;
        }
        for (Room r : rooms) {
            if (r.photos.contains(photoName)) return r.photos;
            for (Element e : r.elements) {
                if (e.photos.contains(photoName)) return e.photos;
            }
        }
        return new ArrayList<>();
    }

    /** Libellé décrivant où se trouve la photo (ex. « Cuisine · Évier »). */
    public String photoLocation(String photoName) {
        for (Meter m : meters) {
            if (m.photos.contains(photoName)) return "Compteur " + m.type;
        }
        for (KeyItem k : keys) {
            if (k.photos.contains(photoName)) return "Clés · " + k.description;
        }
        for (Room r : rooms) {
            if (r.photos.contains(photoName)) return r.name + " · vue d'ensemble";
            for (Element e : r.elements) {
                if (e.photos.contains(photoName)) return r.name + " · " + e.name;
            }
        }
        return "";
    }

    /** Nom de pièce unique : « Chambre », puis « Chambre 2 », « Chambre 3 »… */
    public String uniqueRoomName(String base) {
        String b = base.trim();
        if (!roomNameExists(b)) return b;
        for (int i = 2; i < 100; i++) {
            String candidate = b + " " + i;
            if (!roomNameExists(candidate)) return candidate;
        }
        return b;
    }

    private boolean roomNameExists(String name) {
        for (Room r : rooms) {
            if (r.name.trim().equalsIgnoreCase(name)) return true;
        }
        return false;
    }

    public Map<String, Object> toMap() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("format", 2);
        m.put("id", id);
        m.put("createdAt", createdAt);
        m.put("updatedAt", updatedAt);
        m.put("type", type);
        m.put("date", date);
        m.put("time", time);
        m.put("street", street);
        m.put("postalCode", postalCode);
        m.put("city", city);
        m.put("propertyType", propertyType);
        m.put("propertyDetails", propertyDetails);
        m.put("landlord", landlord.toMap());
        List<Object> ts = new ArrayList<>();
        for (Party p : tenants) ts.add(p.toMap());
        m.put("tenants", ts);
        m.put("inspector", inspector);
        List<Object> ms = new ArrayList<>();
        for (Meter x : meters) ms.add(x.toMap());
        m.put("meters", ms);
        List<Object> ks = new ArrayList<>();
        for (KeyItem k : keys) ks.add(k.toMap());
        m.put("keys", ks);
        List<Object> rs = new ArrayList<>();
        for (Room r : rooms) rs.add(r.toMap());
        m.put("rooms", rs);
        m.put("generalRemarks", generalRemarks);
        m.put("sourceId", sourceId);
        m.put("sourceDate", sourceDate);
        m.put("locked", locked);
        m.put("lockedAt", lockedAt);
        m.put("frozenIntro", frozenIntro);
        m.put("frozenSignature", frozenSignature);
        return m;
    }

    public static Inspection fromMap(Map<String, Object> m) {
        Inspection i = new Inspection();
        i.id = MapUtil.id(m);
        i.createdAt = MapUtil.lng(m, "createdAt", 0);
        i.updatedAt = MapUtil.lng(m, "updatedAt", 0);
        i.type = SORTIE.equals(MapUtil.str(m, "type")) ? SORTIE : ENTREE;
        i.date = MapUtil.str(m, "date");
        i.time = MapUtil.str(m, "time");
        i.street = MapUtil.str(m, "street");
        i.postalCode = MapUtil.str(m, "postalCode");
        i.city = MapUtil.str(m, "city");
        i.propertyType = MapUtil.str(m, "propertyType");
        i.propertyDetails = MapUtil.str(m, "propertyDetails");
        i.landlord = Party.fromMap(MapUtil.map(m, "landlord"));
        i.tenants = new ArrayList<>();
        for (Map<String, Object> x : MapUtil.maps(m, "tenants")) i.tenants.add(Party.fromMap(x));
        if (i.tenants.isEmpty()) {
            // Fichiers de la version 1 : un seul locataire (« tenant »).
            i.tenants.add(Party.fromMap(MapUtil.map(m, "tenant")));
        }
        i.inspector = MapUtil.str(m, "inspector");
        for (Map<String, Object> x : MapUtil.maps(m, "meters")) i.meters.add(Meter.fromMap(x));
        for (Map<String, Object> x : MapUtil.maps(m, "keys")) i.keys.add(KeyItem.fromMap(x));
        for (Map<String, Object> x : MapUtil.maps(m, "rooms")) i.rooms.add(Room.fromMap(x));
        i.generalRemarks = MapUtil.str(m, "generalRemarks");
        i.sourceId = MapUtil.str(m, "sourceId");
        i.sourceDate = MapUtil.str(m, "sourceDate");
        i.locked = Boolean.TRUE.equals(m.get("locked"));
        i.lockedAt = MapUtil.lng(m, "lockedAt", 0);
        i.frozenIntro = MapUtil.str(m, "frozenIntro");
        i.frozenSignature = MapUtil.str(m, "frozenSignature");
        return i;
    }
}
