# PlantShare

Application Android de partage de photos de plantes sur deux sites : le **campus Triolet** de l'Université de Montpellier et le **Jardin des plantes**.
Les utilisateurs publient des photos géolocalisées, identifient les espèces avec **Pl@ntNet**, consultent des informations **GBIF**, interagissent (likes, commentaires, signalements) et suivent des auteurs ou des lieux pour être notifiés des nouvelles publications.

Projet réalisé dans le cadre du module de programmation mobile **HAI926I_M2**, Université de Montpellier (2026-2027).

---

## Fonctionnalités

**Visiteur anonyme** (session anonyme Firebase créée automatiquement)
- Flux aléatoire des photos, en liste ou en grille
- Carte OpenStreetMap avec une épingle par photo (zone d'environ 100 m pour les positions approximatives)
- Filtres combinables : site, lieu, période de prise de vue, auteur, rayon autour de sa position
- Détail d'une photo : image, lieu, position exacte ou approximative, dates, auteur, description, « comment y aller », mini-carte, espèce, note vocale
- Like / retrait du like, signalement (une fois par photo), lecture des commentaires

**Utilisateur inscrit** (e-mail et mot de passe)
- Publication d'une photo (appareil photo ou galerie) avec position GPS, adresse proposée, date, textes
- Identification de l'espèce avec Pl@ntNet (3 propositions avec score), facultative
- Note vocale facultative (60 s maximum)
- Commentaires
- Suivi d'un auteur ou d'un lieu, notifications locales des nouvelles photos et historique des notifications des 7 derniers jours

**Administrateur**
- Export des observations au format RDF Turtle, avec les ontologies **SOSA** (W3C) et **GeoSPARQL** (OGC), enregistré sur l'appareil ou partagé

**Modération**
- Une photo signalée pour contenu inapproprié ou spam est masquée pour la personne qui l'a signalée, et pour tous à partir de 10 signalements de ce type.

---

## Technologies

| Domaine | Choix |
|---|---|
| Langage | Java, layouts XML, Material Design 3 |
| SDK | minSdk 26 (Android 8.0), targetSdk 37 |
| Authentification | Firebase Authentication (e-mail / mot de passe et anonyme) |
| Base de données | Cloud Firestore (plan gratuit Spark) ; images et notes vocales stockées en Base64 dans la collection `media` |
| Carte | osmdroid avec les tuiles OpenStreetMap France |
| Localisation | Google Play Services Location (FusedLocationProvider), Android Geocoder |
| API externes | Pl@ntNet (identification), GBIF (informations sur l'espèce), via Retrofit |
| Notifications | WorkManager (vérification toutes les 15 minutes et à l'ouverture), notifications locales |
| Images | Glide, ImageDecoder |
| Web sémantique | Export Turtle : SOSA, GeoSPARQL, Dublin Core |

Tous les services utilisés sont gratuits. Aucun serveur backend n'est nécessaire.

---

## Architecture

```
app/src/main/java/com/example/plantshare/
├── api/            Clients Retrofit (Pl@ntNet, GBIF) et objets JSON
├── data/           Repositories : accès à Firebase et aux API
├── model/          Classes de données (Photo, Media, Comment, Follow, ...)
├── notification/   WorkManager : vérification des nouvelles photos, notifications
├── ui/             Écrans : discover, map, detail, publish, auth, profile, notifications
└── util/           Images, carte, dates, localisation, lecture audio, export Turtle
```

Les écrans n'accèdent jamais directement à Firestore : ils passent par les repositories de `data/`.

### Collections Firestore

| Collection | Contenu |
|---|---|
| `users/{uid}` | Profil (nom, e-mail) |
| `users/{uid}/follows/{type}_{targetId}` | Auteurs et lieux suivis |
| `users/{uid}/notifications/{photoId}` | Historique des notifications (7 jours) |
| `photos/{id}` | Publication : miniature, lieu, coordonnées, espèce, compteurs |
| `photos/{id}/likes/{uid}` | Un like par personne |
| `photos/{id}/comments/{id}` | Commentaires |
| `media/{id}` | Image complète ou note vocale en Base64 |
| `reports/{photoId}_{uid}` | Un signalement par personne et par photo |
| `admins/{uid}` | Comptes administrateurs (créés depuis la console) |

Les règles de sécurité sont dans [`firestore.rules`](firestore.rules). Les diagrammes UML sont dans [`docs/diagrammes`](docs/diagrammes).

---

## Installation et lancement

### Installer l'APK
Télécharger `PlantShare-v1.0.apk` depuis la page **Releases** du dépôt, puis l'installer sur un appareil Android 8.0 ou plus récent (autoriser l'installation d'applications inconnues).

### Compiler le projet
1. Cloner le dépôt et l'ouvrir avec Android Studio.
2. **Firebase** : le fichier `app/google-services.json` du projet est fourni. Pour utiliser votre propre projet Firebase :
   - créer un projet Firebase et une application Android avec le package `com.example.plantshare` ;
   - remplacer `app/google-services.json` ;
   - activer **Authentication** avec les fournisseurs *E-mail/Mot de passe* et *Anonyme* ;
   - créer une base **Cloud Firestore** et publier le contenu de `firestore.rules` dans l'onglet Règles.
3. **Clé Pl@ntNet** : créer un compte gratuit sur [my.plantnet.org](https://my.plantnet.org), générer une clé API (sans cocher « Expose my API key »), puis l'ajouter dans `local.properties` à la racine du projet :
   ```
   PLANTNET_API_KEY=votre_cle
   ```
   Ce fichier n'est pas versionné. Sans clé, l'application fonctionne, mais l'identification est désactivée.
4. Synchroniser Gradle, puis lancer la configuration **app** sur un émulateur ou un appareil.

### Désigner un administrateur
Dans la console Firebase, créer la collection `admins` à la racine de Firestore, avec un document dont l'**ID est l'UID** du compte (visible dans Authentication > Users) et un champ quelconque, par exemple `role = "admin"`. La section Administration apparaît alors dans l'onglet Profil de ce compte.

### Conseils pour l'émulateur
- Position : Extended Controls > Location.
- Micro : Extended Controls > Microphone > « Virtual microphone uses host audio input ».
- Photos de test : glisser un fichier image sur la fenêtre de l'émulateur, puis l'ouvrir une fois dans l'application Fichiers.

---

## Limites connues

- Les médias sont stockés en Base64 dans Firestore (documents limités à 1 Mo) : les images sont réduites à 1024 px et les notes vocales à 60 s.
- Les filtres n'envoient qu'un critère à Firestore (pas d'index composite) ; les autres sont appliqués dans l'application, sur les 300 photos les plus récentes.
- Les notifications sont locales (WorkManager) : elles dépendent de l'appareil et peuvent arriver avec jusqu'à 15 minutes de délai.
- La clé Pl@ntNet est intégrée à l'APK ; en production, l'appel passerait par un serveur.
- L'espace de noms RDF `http://example.org/plantshare/` est un espace d'exemple.

---

## Crédits

- Identification des plantes : [Pl@ntNet API](https://my.plantnet.org)
- Données sur les espèces : [GBIF](https://www.gbif.org)
- Fond de carte :  [OpenStreetMap France](https://www.openstreetmap.fr) |  contributeurs OpenStreetMap
- Icônes : [Lucide](https://lucide.dev) (licence ISC)
