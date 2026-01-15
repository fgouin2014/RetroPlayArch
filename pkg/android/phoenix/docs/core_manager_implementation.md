# Architecture : Core Manager (v2 - 2026)

Ce document détaille l'implémentation technique du gestionnaire de cœurs ("Core Manager") dans RetroPlayArch.

## 1. Vue d'ensemble

Le nouveau Core Manager remplace la liste simple par une interface à **onglets catégorisés**, permettant de naviguer efficacement parmi les centaines de cœurs Libretro disponibles sur le buildbot.

### Objectifs
- **Clarté** : Séparer les émulateurs "stables" recommandés des cœurs de développement ou exotiques.
- **Organisation** : Trier par "Nature" (Émulateur vs Moteur de Jeu) via les onglets.
- **Précision** : Utiliser les métadonnées officielles (`.info`) pour le nommage et le regroupement.

## 2. Architecture UI

L'interface est orchestrée par **`CoreManagerActivity`** qui héberge un `TabLayout` et un `ViewPager2`.

### Onglets (Tabs)
L'adaptateur `FragmentStateAdapter` instancie 4 instances de **`CoreListFragment`** avec des filtres différents :

1.  **Recommended** (`loadMode = CURATED`)
    -   Affiche une liste statique de ~18 cœurs validés pour leur stabilité.
    -   *Source* : `CoreDownloader.getCuratedCores()`
2.  **Emulators** (`loadMode = ADVANCED`, `filter = "Emulator"`)
    -   Affiche tous les cœurs du buildbot catégorisés comme émulateurs.
3.  **Game Engines** (`loadMode = ADVANCED`, `filter = "Game engine"`)
    -   Affiche les moteurs de jeu (Doom, Quake, ScummVM, etc.).
4.  **Utilities** (`loadMode = ADVANCED`, `filter = "Utility"`)
    -   Outils de test et autres (ex: 2048, TestAudio).

### Composants
-   **`CoreListFragment`** : Gère le cycle de vie, le téléchargement asynchrone (Coroutines), et la barre de recherche.
-   **`CoreListAdapter`** : `RecyclerView` avec support de **Section Headers** (ex: "Nintendo - SNES").
-   **`item_core.xml`** : Carte affichant le nom, la description, et des **badges** (Installed, Legacy, Category).

## 3. Flux de Données (Data Layer)

La récupération des données complexes repose sur **`CoreDownloader`**.

### Processus de Récupération (Mode Advanced)
1.  **Index** : Téléchargement de `.index-extended` depuis le buildbot Libretro (`/latest/arm64-v8a/`).
2.  **Métadonnées** : Téléchargement/Extraction de `info.zip` (fichiers `.info`).
3.  **Parsing** : Pour chaque entrée de l'index :
    -   Extraction du `core_name` (ex: `snes9x_libretro_android.so`).
    -   Lecture du fichier `.info` correspondant via `CoreInfoHelper`.
    -   **Strict Mapping** (voir `retroarch_cores.md`) :
        -   `display_name` -> Nom affiché.
        -   `manufacturer` + `systemname` -> Groupement.
        -   `categories` -> Filtrage des onglets.

### Gestion du "Legacy"
Les cœurs obsolètes (ex: "Snes9x 2010") sont détectés par Regex (`\d{4}`) sur le nom.
-   **Par défaut** : Masqués (`isLegacy = true`).
-   **Toggle** : "Show Legacy Cores" dans le menu permet de les afficher.

## 4. Classes Clés

| Classe | Rôle |
| :--- | :--- |
| `CoreManagerActivity` | Hôte UI, configuration du TabLayout. |
| `CoreListFragment` | Logique de liste, filtrage, gestion des clics (Install/Update). |
| `CoreDownloader` | Singleton. Gestion réseau, parsing `.info`, extraction ZIP. |
| `CoreInfo` | Modèle de données. Ajout de `isLegacy`, `category`, `manufacturer`. |
| `CoreInfoHelper` | Parsing des fichiers `.info` (clé=valeur). |

## 5. Spécifications

Pour les règles métier strictes concernant la catégorisation, se référer impérativement à :
`pkg/android/phoenix/docs/retroarch_cores.md`
