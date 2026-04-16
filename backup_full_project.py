import os
import shutil
import subprocess
import time
from datetime import datetime

# CONFIGURATION
SOURCE_DIR = r"C:\androidProject\RetroPlayArch"
DEST_ROOT = r"I:\4152025_retroarchplay"
LOG_FILE = os.path.join(SOURCE_DIR, "backup_log.txt")

def get_git_status():
    """Identifie les fichiers trackés vs ignorés/untracked pour le rapport."""
    untracked = []
    try:
        # --others: untracked, --ignored: ignored, --exclude-standard: standard git rules
        result = subprocess.run(
            ["git", "ls-files", "--others", "--ignored", "--exclude-standard"],
            cwd=SOURCE_DIR,
            capture_output=True,
            text=True,
            encoding='utf-8'
        )
        if result.returncode == 0:
            untracked = result.stdout.splitlines()
    except Exception as e:
        print(f"Erreur lors de l'analyse Git : {e}")
    return set(untracked)

def backup():
    print("--- Démarrage de la Sauvegarde Intégrale Phoenix ---")
    
    if not os.path.exists(SOURCE_DIR):
        print(f"ERREUR : Source introuvable : {SOURCE_DIR}")
        return

    # Création du dossier de destination s'il n'existe pas
    if not os.path.exists(DEST_ROOT):
        print(f"Création du dossier de destination : {DEST_ROOT}")
        os.makedirs(DEST_ROOT)

    untracked_set = get_git_status()
    
    start_time = time.time()
    files_copied = 0
    bytes_copied = 0
    untracked_copied = 0

    print(f"Analyse et copie en cours vers {DEST_ROOT}...")

    with open(LOG_FILE, "w", encoding="utf-8") as log:
        log.write(f"Rapport de Sauvegarde Phoenix - {datetime.now()}\n")
        log.write(f"Source: {SOURCE_DIR}\n")
        log.write(f"Destination: {DEST_ROOT}\n")
        log.write("-" * 50 + "\n\n")

        for root, dirs, files in os.walk(SOURCE_DIR):
            # Ignorer les dossiers de build lourds et temporaires pour la performance
            # (Mais garder les dossiers .git pour que le backup soit un dépôt fonctionnel)
            if '.gradle' in dirs: dirs.remove('.gradle')
            if 'build' in dirs: dirs.remove('build')

            # Calcul du chemin relatif pour recréer l'arborescence
            rel_path = os.path.relpath(root, SOURCE_DIR)
            dest_path = os.path.join(DEST_ROOT, rel_path)

            if not os.path.exists(dest_path):
                os.makedirs(dest_path)

            for file in files:
                src_file = os.path.join(root, file)
                dst_file = os.path.join(dest_path, file)
                
                # Identification de l'état Git
                rel_file_path = os.path.relpath(src_file, SOURCE_DIR).replace("\\", "/")
                is_untracked = rel_file_path in untracked_set

                try:
                    # Copie avec préservation des métadonnées
                    shutil.copy2(src_file, dst_file)
                    files_copied += 1
                    file_size = os.path.getsize(src_file)
                    bytes_copied += file_size
                    
                    status_str = "[UNTRACKED]" if is_untracked else "[TRACKED]"
                    if is_untracked:
                        untracked_copied += 1
                    
                    log.write(f"{status_str} {rel_file_path} ({file_size / 1024:.2f} KB)\n")
                    
                    if files_copied % 100 == 0:
                        print(f"Progression : {files_copied} fichiers copiés...")

                except Exception as e:
                    msg = f"ERREUR sur {rel_file_path} : {e}"
                    print(msg)
                    log.write(msg + "\n")

    duration = time.time() - start_time
    summary = (
        f"\n--- Sauvegarde Terminée ---\n"
        f"Durée : {duration:.2f} secondes\n"
        f"Fichiers totaux : {files_copied}\n"
        f"Fichiers non-trackés (vincitaux) : {untracked_copied}\n"
        f"Volume total : {bytes_copied / (1024*1024):.2f} MB\n"
        f"Journal complet disponible dans : {LOG_FILE}\n"
    )
    print(summary)

if __name__ == "__main__":
    # Petit check de sécurité avant de lancer
    confirm = input(f"Voulez-vous copier TOUT le projet de {SOURCE_DIR} vers {DEST_ROOT} ? (o/n) : ")
    if confirm.lower() == 'o':
        backup()
    else:
        print("Sauvegarde annulée.")
