# RetroPlayArch - Manuel Utilisateur 📘

Ce document centralise toutes les connaissances nécessaires pour maîtriser l'interface Phoenix et les fonctionnalités avancées de RetroPlayArch.

---

## 📚 Table des Matières

1.  [🔍 Métadonnées & Scan](#1-métadonnées--scan)
2.  [🕹️ Gestion des Cores](#2-gestion-des-cores)
3.  [💾 Sauvegardes & États](#3-sauvegardes--états)
4.  [🕹️ Arcade (MAME/FBNeo)](#4-arcade-mamefbneo)
5.  [⚡ Raccourcis & Navigation](#5-raccourcis--navigation)

---

## 1. 🔍 Métadonnées & Scan

### Comment fonctionne le Scan ?
Le système utilise un scan intelligent pour limiter les temps de chargement.
*   **Auto-Scan (Démarrage)** : Ne vérifie que les playlists modifiées (comparaison de hash). Rapide.
*   **Scan Complet (Menu)** : Force la relecture de toutes les playlists. Nécessaire pour réparer des métadonnées.

### Pourquoi j'ai des jeux "Unknown" ?
Un jeu est marqué "Unknown" si aucune métadonnée n'a été trouvée dans les bases de données.
*   **Cause** : Nom de fichier trop éloigné du titre officiel, ou jeu Arcade très rare.
*   **Solution** :
    1.  Ouvre le jeu.
    2.  Va dans l'onglet **"Edit Metadata"**.
    3.  Clique sur l'icône **"Scrap"** (🔄).
    4.  Si ça échoue, remplis les infos manuellement et sauvegarde.

### Le Mode "Unknown" (Onglet)
L'onglet "Unknown" dans l'explorateur de base de données (`DbInspector`) liste ces fichiers.
*   C'est le meilleur endroit pour identifier les fichiers à renommer ou scrapper manuellement.

---

## 2. 🕹️ Gestion des Cores

### Qu'est-ce qu'un Core ?
C'est le moteur d'émulation (ex: `snes9x` pour SNES). RetroPlayArch gère les cores de façon stricte.

### Télécharger un Core
*   Aller dans **Settings -> Manage Cores**.
*   Les cores sont téléchargés depuis le buildbot Libretro officiel.
*   *Note : Si le téléchargement échoue, vérifiez votre connexion (Cloudflare bloque parfois).*

### Assigner un Core
*   **Par Playlist** : Chaque console a un core par défaut (défini dans le fichier `.lpl`).
*   **Par Jeu** :
    1.  Ouvre la fiche du jeu.
    2.  Va dans **"Edit Metadata"**.
    3.  Change le **"Core"** dans le menu déroulant.
    4.  Sauvegarde. Ce choix écrasera le défaut de la playlist pour ce jeu uniquement.

---

## 3. 💾 Sauvegardes & États

### Le Système "Strict Save"
RetroPlayArch empêche les erreurs humaines (écrasement accidentel).
*   **Sauvegarde (SRAM)** : Automatique en quittant.
*   **Save States (Instantanés)** :
    *   **Auto-Save** : À la fermeture du jeu (Slot -1).
    *   **Quick Save** : Slot 0 à 9.
    *   **Important** : On ne peut pas écraser un slot existant sans confirmation explicite (ou suppression préalable).

### Thumbnails de Sauvegarde
Chaque Save State capture une capture d'écran.
*   Visible dans le menu "Quick Load" de la fiche jeu.
*   Permet de voir exactement où vous en étiez.

---

## 4. 🕹️ Arcade (MAME/FBNeo)

### Pourquoi certains jeux n'ont pas de boutons affichés ?
Le système utilise `arcade_mapping.json` pour afficher les boutons corrects (ex: "Low Punch" au lieu de "Button 1").
*   Si le jeu n'est pas dans ce fichier, on affiche des boutons génériques (Button 1, Button 2...).
*   **Contrôles** : Les contrôles restent fonctionnels, c'est juste l'affichage (labels) qui est générique.

### MAME vs FBNeo
*   **FBNeo** : Recommandé pour l'Arcade classique (NeoGeo, CPS1/2/3). Plus rapide.
*   **MAME** : Pour les jeux 3D ou très anciens/spécifiques.

---

## 5. ⚡ Raccourcis & Navigation

### Clavier / Manette
*   **D-Pad / Flèches** : Navigation.
*   **A / Entrée** : Valider / Lancer.
*   **B / Esc** : Retour.
*   **X / Y** : (Dépend du contexte) Souvent utilisé pour les Favoris ou la Recherche.
*   **L1/R1** : Changement de Système (Console précédente/suivante).
*   **L2/R2** : Saut de page (Page Up/Down).

### Raccourcis Spéciaux
*   **Recherche Globale** : Appuyez sur l'icône "Loupe" ou commencez à taper (si clavier).
*   **Menu Rapide (En Jeu)** : Combinaison `L3 + R3` (par défaut) ou touche `HotKey` + `Start`.
