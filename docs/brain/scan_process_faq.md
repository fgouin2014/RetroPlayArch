# FAQ : Comment fonctionne le Scan ? 🕵️‍♂️

Voici la documentation technique simplifiée du processus de "Scan" (`syncDatabase`).

## 1. Les Types de Scan

### A. La Synchronisation Automatique
*   **Déclencheur** : Démarrage de l'app ou "Pull-to-Refresh" (si pas de changement forcé).
*   **Action** :
    1.  Calcule le "Hash" (empreinte digitale) de chaque fichier playlist (`.lpl`).
    2.  Compare avec la dernière valeur connue en base de données.
    3.  **Si le hash est identique** : ⏭️ **SKIP** (Ne fait rien, instantané).
    4.  **Si le hash a changé** : Lance le traitement uniquement pour cette playlist.

### B. Le Scan Complet (Force Refresh)
*   **Déclencheur** : Menu "Scan Complet" ou modification majeure (Master Reset).
*   **Action** : Ignore les hashs et **FORCE** la relecture de toutes les playlists.

## 2. Le Processus de Traitement (Étape par Étape)

Quand une playlist est traitée, voici ce qui se passe jeu par jeu :

### Étape 1 : Vérification de l'Existant
Le système regarde si le jeu est déjà dans la base de données interne (`GameDatabase`).
- **Si le jeu existe ET a été modifié par toi (`isUserModified = true`)** :
    - 🛡️ **PROTECTION** : On garde tes modifications (Titre, Description, etc.). On ne touche à rien.
- **Sinon** :
    - On recrée les métadonnées de zéro (voir Étape 2).

### Étape 2 : Recherche de Métadonnées (Le Cœur du Système)
C'est ici que la magie (et les fix récents) opère.

**Pour les Jeux Arcade (MAME / FBNeo)** :
1.  **ArcadeMapping** : On cherche d'abord dans notre fichier manuel `arcade_mapping.json` (Ultra précis pour les boutons/controles).
2.  **OpenVGDB (Fallback)** : Si pas trouvé, on cherche dans la base globale OpenVGDB.
3.  **Rien ?** : Marqués comme **"Unknown"**.

**Pour les Consoles (SNES, Genesis, etc.)** :
1.  **OpenVGDB (Mode Hybride)** :
    - On tente une recherche **STRICTE** (Nom exact ou CRC32). C'est rapide.
    - Si échec, on tente une recherche **FUZZY** (Approximative). C'est plus lent mais plus tolérant.
2.  **Rien ?** : Marqués comme **"Unknown"**.

### Étape 3 : Nettoyage & Mise à jour
1.  **Suppression** : Les jeux qui ne sont plus dans le fichier `.lpl` sont supprimés de la base.
2.  **Insertion** : Les nouveaux jeux (ou mis à jour) sont enregistrés.
3.  **Orphelins** : Si un fichier playlist entier a disparu (`.lpl` supprimé), tous ses jeux sont purgés.

### Étape 4 : Le Rapport
À la fin d'un **Scan Complet**, le système génère le rapport pour l'onglet "Unknown". Il liste tous les échecs de l'Étape 2.

---

## Résumé pour l'Utilisateur
*   **Rien n'a changé ?** -> Le scan ne fait rien (Rapide).
*   **Tu as ajouté une ROM ?** -> Le scan détecte le changement de fichier et ne traite que cette playlist.
*   **Tu veux réparer les métadonnées ?** -> "Scan Complet" (Force Refresh) est obligatoire pour forcer l'Étape 2.
