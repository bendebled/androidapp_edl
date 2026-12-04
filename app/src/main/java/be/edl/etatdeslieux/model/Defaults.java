package be.edl.etatdeslieux.model;

/** Listes proposées par défaut dans l'application. */
public final class Defaults {

    private Defaults() {
    }

    /** Éléments proposés par défaut lors de l'ajout d'éléments à une pièce. */
    public static final String[] ELEMENTS = {
            "Sol", "Mur", "Plafond", "Porte", "Lit", "Garde-robe", "Bureau",
            "Chaise", "Table", "Évier", "WC", "Douche", "Escalier"
    };

    /** Éléments pré-cochés quand on vient de créer une pièce. */
    public static final String[] PRECHECKED = {"Sol", "Mur", "Plafond", "Porte"};

    public static final String[] ROOM_SUGGESTIONS = {
            "Hall d'entrée", "Séjour", "Salon", "Salle à manger", "Cuisine", "Chambre",
            "Salle de bain", "Salle de douche", "WC", "Bureau", "Couloir", "Escalier",
            "Buanderie", "Cave", "Grenier", "Garage", "Terrasse", "Jardin", "Débarras"
    };

    public static final String[] PROPERTY_TYPES = {
            "Appartement", "Maison", "Studio", "Kot", "Duplex", "Bureau", "Commerce", "Garage", "Autre"
    };

    public static final String[] METER_TYPES = {
            "Électricité", "Gaz", "Eau", "Eau chaude", "Mazout", "Chauffage", "Autre"
    };

    public static final String[] KEY_SUGGESTIONS = {
            "Clé porte d'entrée", "Clé chambre", "Clé boîte aux lettres",
            "Clé cave", "Clé garage", "Badge", "Télécommande"
    };

    /** Observations rapides pour les clés. */
    public static final String[] KEY_REMARK_CHIPS = {"Neuf", "Non plié", "Fonctionnelle"};

    /** Observations fréquentes, ajoutées d'un geste aux remarques d'un élément. */
    public static final String[] REMARK_CHIPS = {
            "Propre", "À nettoyer", "Rayures", "Taches", "Traces", "Trous de chevilles",
            "Fissures", "Éclats", "Humidité", "Moisissures", "Décollé", "Cassé", "Manquant",
            "Fonctionne", "Ne fonctionne pas"
    };
}
