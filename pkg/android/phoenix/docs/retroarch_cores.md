# Spécifications Techniques : Catégorisation des Cores RetroArch (2026)

Ce document sert de base factuelle pour la gestion des métadonnées des cœurs Libretro au sein de l'environnement Antigravity.

## Description Générale
La classification des cœurs repose sur l'analyse des fichiers statiques `.info` situés dans le répertoire `/info/` de RetroArch. Ces fichiers dictent l'organisation logique de l'interface et du moteur de scan.

## Points de Catégorisation Factuels (Extraits des fichiers .info)

### 1. Classification par Identité Système (Champs System/Manufacturer)
L'organisation primaire doit strictement suivre les descripteurs d'origine matérielle définis dans le fichier `.info` :
*   **Contrainte :** Utiliser les clés `display_name` (ex: "Nintendo - Game Boy") et `manufacturer` (ex: "Nintendo").
*   **Objectif :** Permettre le regroupement par fabricant et par génération de console dans l'arborescence.

### 2. Classification par Nature Logicielle (Champ Categories)
La distinction entre émulation pure et moteur de jeu doit être extraite des métadonnées fonctionnelles :
*   **Contrainte :** Analyser le champ `categories`. Un cœur est classé comme **Émulateur** (ex: `categories = "Emulator"`), **Moteur de jeu** (ex: `categories = "Game engine"` pour Doom/Quake), ou **Utilitaire** (ex: `categories = "Utility"`).
*   **Objectif :** Définir le comportement du scanner de contenu (Playlist vs Exécution directe).

### 3. Classification par Optimisation Temporelle (Champ Corename)
La gestion des versions pour le matériel à ressources limitées (Legacy/Performance) repose sur le nommage technique :
*   **Contrainte :** Identifier les suffixes de date dans `corename` (ex: "Snes9x 2010" vs "Snes9x").
*   **Objectif :** Prioriser les versions sans date (Current) pour les systèmes modernes et masquer les versions datées (Legacy) sauf configuration explicite.

---
*Note pour Antigravity : Ne pas présumer de la technologie de rendu (HW/SW) via ces fichiers ; ces informations dépendent des Core Options (.opt) dynamiques.*
