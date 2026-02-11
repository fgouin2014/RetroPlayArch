# Audit du Système de Configuration RetroPlayArch

## 1. Vue d'Ensemble

Le système de configuration de RetroPlayArch diffère de RetroArch standard par l'utilisation d'une architecture "Phoenix" qui injecte des configurations dynamiques au lancement.

### Fichiers Clés

| Fichier | Emplacement (Type) | Rôle |
| :--- | :--- | :--- |
| **`retroarch.cfg`** | `/dataset/data/.../retroarch.cfg` (Interne) | **Préférences Utilisateur & Base**. Stocke les chemins, drivers, et réglages globaux (Video, Audio). N'est **pas** chargé directement par RA en jeu. |
| **`retroarch-kiosk.cfg`** | `assets/retroarch-kiosk.cfg` -> `files/` | **Kiosk / Lockdown**. Contient les restrictions d'interface (cacher les menus, settings, etc.). Copié depuis les assets si absent. |
| **`retroarch-runtime.cfg`** | `files/retroarch-runtime.cfg` | **Runtime (Généré)**. Créé à chaque lancement par `ConfigFileHelper.generateRuntimeConfig`. Fusionne `retroarch-kiosk.cfg` + les chemins de `retroarch.cfg`. C'est le fichier passé à RA via `-c`. |

## 2. Hiérarchie des Overrides

L'architecture Phoenix applique les configurations dans cet ordre de priorité (du moins au plus prioritaire) :

1.  **Skeleton / Default**: Valeurs par défaut de RetroArch (si non définies ailleurs).
2.  **`retroarch.cfg` (Filtré)**: Seuls les chemins (`_directory`) et réglages vidéo critiques (`video_driver`, `aspect_ratio`) sont extraits et injectés dans le runtime.
3.  **`retroarch-kiosk.cfg`**: Appliqué par dessus la base pour verrouiller l'interface.
4.  **Overrides RetroArch (Standards)**:
    *   Le dossier de config est forcé vers `/storage/emulated/0/retroplayarch/config`.
    *   **Core Override**: `config/<CoreName>/<CoreName>.cfg` (Chargé par RA s'il existe).
    *   **Content Directory Override**: `config/<CoreName>/<DirName>.cfg`. Phoenix possède une logique pour y injecter le Kiosk (`applyKioskToOverride`) mais semble peu utilisée.
    *   **Game Override**: `config/<CoreName>/<GameName>.cfg`. C'est le **point central** de la configuration par jeu dans Phoenix.

## 3. Logique de Gestion Actuelle

### `ConfigFileHelper.kt`
*   **`generateRuntimeConfig`**: Construit le fichier monolithique pour le lancement.
*   **`updateGameOverride`**: Utilise `ConfigFile.writeSurgically` pour modifier des clés spécifiques (ex: `savestate_auto_load`) sans écraser le reste du fichier.
*   **Smart Overlays**: Injecte automatiquement des overlays (Gamepads) dans le Game Override si le jeu est identifié comme Arcade (via Database ou nom de fichier).

### `GameDetailsViewModel.kt`
*   Gère les toggles "Auto-Save" et "Auto-Load".
*   Écrit directement dans le fichier `.cfg` du jeu via `ConfigFileHelper`.

## 4. Points d'Attention pour l'Éditeur

*   **Édition "Runtime" Impossible**: Modifier `retroarch-runtime.cfg` ne sert à rien car il est régénéré.
*   **Édition "Globale"**: Doit se faire sur `retroarch.cfg` (pour les drivers/chemins) OU `retroarch-kiosk.cfg` (pour l'UI).
*   **Édition "Jeu" (Priorité)**: L'éditeur doit cibler `config/<CoreName>/<GameName>.cfg`.
*   **Parsing**: Le format RA utilise des escaping hexadécimaux (`\xHH`) pour les caractères spéciaux. Le parser actuel (`ConfigFileHelper.decodeConfigValue`) gère cela.

## 5. Recommandation d'Intégration

L'éditeur devra s'insérer dans la page **Game Details** (Menu "Paramètres") et cibler spécifiquement le fichier Override du jeu en cours.

**Flux Proposé** :
1.  **Lecture**: Charger `config/<CoreName>/<GameName>.cfg`.
2.  **Affichage**: Liste Clé/Valeur filtrable.
3.  **Écriture**: Utiliser `ConfigFile.writeSurgically` ou une réécriture complète (si l'éditeur est exhaustif) pour sauvegarder.
4.  Option "Reset": Supprimer le fichier `.cfg` pour revenir aux défauts (Core/Global).
