# EDL — application Android d'état des lieux

Application Android pour réaliser des états des lieux d'entrée et de sortie, pièce par pièce,
avec photos, puis générer le rapport PDF. Les signatures ne se font pas dans l'application :
le PDF est imprimé puis signé sur papier.

Un exemple de rapport généré par l'application se trouve dans le dossier `exemple/`
(les photos y sont des images d'exemple).

## Fonctionnalités

**États des lieux**
- Entrée ou sortie, date et heure, adresse du bien, type de bien (appartement, maison, studio, kot…), description.
- Bailleur et **autant de locataires que nécessaire** : nom, adresse, téléphone, e-mail.
  Champ « Établi par » (pré-rempli depuis les Réglages).
- **Verrouillage** (cadenas en haut de l'écran d'un état des lieux) : une fois signé, l'état des lieux passe en lecture
  seule, plus aucune modification n'est possible (ni suppression). Un cadenas l'indique dans la liste et sur chaque écran.
  Le PDF reste disponible ; les textes du PDF définis dans les Réglages sont figés au moment du verrouillage.
- Dupliquer un état des lieux, ou **créer l'état des lieux de sortie à partir de l'entrée** : mêmes pièces et éléments,
  l'état à l'entrée est rappelé et le PDF compare entrée et sortie (éléments dégradés surlignés + synthèse).

**Pièces**
- Ajouter une pièce (nom libre ou suggestions : hall d'entrée, séjour, cuisine, chambre, salle de bain…).
- Renommer, dupliquer, monter/descendre, supprimer. Photos d'ensemble et remarque par pièce.

**Éléments**
- À l'ajout, la liste proposée par défaut est : **sol, mur, plafond, porte, lit, garde-robe, bureau, chaise, table,
  évier, WC, douche, escalier** (on coche ceux à ajouter ; « Autre… » pour un élément personnalisé).
  Quand une pièce vient d'être créée, sol, mur, plafond et porte sont pré-cochés.
- Pour chaque élément : état (Neuf, Bon état, État d'usage, Mauvais état, Hors service), quantité, description
  (matériau, couleur…), observations avec puces rapides (rayures, taches, trous de chevilles…) et photos.
- Changement d'état rapide depuis la liste (appui sur la pastille) ; boutons Précédent / Suivant dans la fiche.
- La liste d'éléments proposés est modifiable dans **Réglages** (ajouter, retirer, réordonner, rétablir).

**Compteurs et clés**
- Compteurs : type, n° de compteur ou code EAN, index (texte libre, ex. « Jour 1234 / Nuit 567 »), photo de l'index.
- Clés, badges et télécommandes remis, avec leur nombre, des observations et **des photos**.
  Désignations proposées : clé porte d'entrée, **clé chambre**, clé boîte aux lettres, clé cave, clé garage, badge,
  télécommande. Observations rapides : **Neuf**, **Non plié**, **Fonctionnelle**.

**Photos**
- **Photo** : prise de vue rapide avec l'appareil photo du téléphone.
- **Grand angle** : ouvre l'appareil photo complet du téléphone, avec tous ses objectifs (dont le 0.6×).
  En revenant dans EDL, les photos prises sont ajoutées automatiquement (si l'accès aux photos est refusé,
  la galerie s'ouvre pour les choisir). Ces photos restent aussi dans la galerie du téléphone.
- **Galerie** : choisir une ou plusieurs photos existantes.
- Appui sur une vignette : la photo s'ouvre en plein écran et l'on **glisse le doigt vers la gauche ou la droite pour
  passer d'une photo à l'autre** (photos du même élément, de la même pièce, du même compteur ou des mêmes clés).
  Le titre indique « Photo 2 / 5 » ; Pivoter et Supprimer s'appliquent à la photo affichée.

**Rapport PDF**
- Généré sur le téléphone, sans connexion, au format A4 : informations, parties, compteurs, clés, chaque pièce avec
  le tableau de ses éléments et ses photos numérotées, remarques générales.
- **Résumé des pièces** au-dessus de la légende des états : nombre d'éléments, états constatés, nombre de photos et
  page de chaque pièce. Un clic sur une pièce ouvre directement sa page.
- Les photos sont signalées par des **étiquettes « Photo 1 », « Photo 2 »…** à côté de l'élément concerné. Un clic sur
  une étiquette mène à la photo ; un clic sur la photo ramène au texte d'origine.
- **Grands cadres de signature** à la fin, un par signataire, avec le lieu et la date, pour signer sur papier.
  Pas de cases de paraphe : chaque page porte seulement le titre, l'adresse et « Page x / y ».
- Dans les **Réglages** : un texte d'introduction imprimé avant « Le bien » (coordonnées d'agence, mention…) et le
  texte imprimé au-dessus des signatures (texte par défaut modifiable ou supprimable).
- Aperçu dans l'application : défilement des pages, **zoom en écartant deux doigts** (jusqu'à 5×) ou par
  **double appui** (double appui à nouveau pour revenir), la partie agrandie est redessinée en haute définition ;
  les étiquettes « Photo N » et le résumé des pièces sont aussi cliquables dans l'aperçu.
- Puis **Imprimer**, **Partager** (e-mail, WhatsApp…) ou **Enregistrer** (Téléchargements, Drive…).

**Réimporter un PDF**
- Chaque PDF contient, en pièce jointe (fichier `edl-donnees.json`, invisible à l'impression), toutes les données de
  l'état des lieux ; chaque photo du PDF porte aussi son nom. Le PDF peut donc être **réimporté** dans l'application,
  par exemple sur un autre téléphone : pièces, éléments, états, observations, compteurs, clés, parties, verrouillage
  et photos sont recréés.
- Sur l'écran d'accueil : bouton **Importer un PDF** (icône en haut à droite), puis choisir le fichier ;
  ou depuis une autre application (Gmail, WhatsApp, Fichiers…) : **Partager › Importer dans EDL**.
- Les photos réimportées sont celles du PDF (réduites à 1000 pixels), un peu moins détaillées que les originales.
- Si l'état des lieux est déjà sur le téléphone, l'application propose d'en importer une copie (l'existant n'est
  jamais modifié). Seuls les PDF générés par la version 1.3 ou plus récente contiennent ces données ; une impression
  « Enregistrer en PDF » ou un scan ne peuvent pas être importés.

Les données et les photos restent sur le téléphone. La seule autorisation demandée, facultative, est l'accès aux
photos : elle sert uniquement à récupérer automatiquement les photos « grand angle ».

## Obtenir l'APK

Le projet est un projet Android Studio standard (Java, sans bibliothèque externe).
Trois façons de produire le fichier `EDL.apk` :

### A. Avec Docker (rien d'autre à installer)

```bash
cd ~/Documents/EDL
bash build-apk.sh
```

Le script lance la compilation dans une image Docker contenant le SDK Android
(`ghcr.io/cirruslabs/android-sdk:34`) et dépose `EDL.apk` dans le dossier.
Le premier lancement télécharge l'image et Gradle (quelques minutes) ; les suivants sont rapides.
Pour utiliser une autre image : `EDL_DOCKER_IMAGE=mingc/android-build-box bash build-apk.sh`.

### B. Avec Android Studio

Ouvrir le dossier `EDL` dans Android Studio, attendre la synchronisation Gradle, puis
**Build › Build App Bundle(s) / APK(s) › Build APK(s)**. L'APK se trouve dans `app/build/outputs/apk/`.
On peut aussi brancher le téléphone en USB et appuyer sur ▶ (Run).

### C. Avec GitHub

Copier `ci/build-apk.yml` dans `.github/workflows/` (`mkdir -p .github/workflows && cp ci/build-apk.yml .github/workflows/`),
puis envoyer le dossier sur un dépôt GitHub : l'APK est compilé à chaque envoi et se télécharge dans l'onglet
**Actions** › dernière exécution › artefact **EDL-apk**.

## Installer sur le téléphone

1. Copier `EDL.apk` sur le téléphone (câble, e-mail, Drive…) et l'ouvrir.
2. Autoriser l'installation d'applications inconnues pour l'application qui ouvre le fichier, puis **Installer**.
3. Pour une nouvelle version : même procédure. Toutes les versions sont signées avec la même clé
   (`app/edl-signature.jks`), donc la mise à jour s'installe par-dessus en **conservant les données**.

Android 7.0 minimum.

## Utilisation en 5 étapes

1. **+** : nouvel état des lieux, puis remplir les informations (type, date, bien, bailleur, locataire).
2. **Ajouter une pièce**, puis cocher les éléments à décrire.
3. Pour chaque élément : choisir l'état, compléter la description et les observations, prendre des photos.
4. Ajouter les compteurs, les clés et les remarques générales.
5. **Générer le PDF** › Imprimer, Partager ou Enregistrer, puis faire signer les cadres de la dernière page.
6. Une fois signé, appuyer sur le **cadenas** pour verrouiller l'état des lieux.

Appui long (ou bouton ⋮) sur un état des lieux, une pièce ou un élément pour les actions : dupliquer, réordonner,
supprimer, créer la sortie…

## Organisation du code

```
app/src/main/java/be/edl/etatdeslieux/
  model/      Inspection, Room (pièce), Element, Meter (compteur), KeyItem (clés), Party, Condition (états),
              Defaults (listes par défaut : éléments, pièces, compteurs, clés…)
  store/      Repository (un fichier JSON par état des lieux + dossier de photos), Json,
              PdfExchange (données jointes au PDF et réimportation)
  pdf/        PdfDoc (générateur PDF autonome), PdfFont, ReportBuilder (mise en page du rapport),
              PdfReader (lecture des données et des photos d'un PDF généré par l'application)
  *.java      Écrans : MainActivity (liste), InspectionActivity, InfoActivity, RoomActivity, ElementActivity,
              MeterActivity, KeyActivity, PhotoActivity, PdfActivity (aperçu, impression, partage), SettingsActivity,
              ImportActivity (import d'un PDF)
              + PdfPageView (aperçu du PDF : zoom, défilement, liens), PhotoPagerView (photos à faire glisser)
              + Ui (styles), Photos (import, vignettes), ShareProvider (partage de fichiers), Prefs
```

- Modifier la liste d'éléments par défaut d'origine : `model/Defaults.java` (tableau `ELEMENTS`).
- Modifier la mise en page du PDF : `pdf/ReportBuilder.java`.
- Couleurs de l'application : `Ui.java` et `res/values/colors.xml`.

## Remarques

- La clé de signature et son mot de passe sont inclus dans le projet pour simplifier les mises à jour
  (usage personnel). Pour publier l'application sur le Play Store, créez votre propre clé.
- Versions utilisées : Android Gradle Plugin 8.7.3, Gradle 8.9, JDK 17 ou plus récent, compileSdk/targetSdk 34.
- Les icônes viennent de Material Design Icons (Google, licence Apache 2.0).
