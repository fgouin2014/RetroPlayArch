
import os

def list_files(base_path, ignore_dirs=None):
    if ignore_dirs is None:
        ignore_dirs = set()
    file_set = set()
    base_path_len = len(base_path)
    for root, dirs, files in os.walk(base_path):
        # Filter hidden/ignore dirs in place
        dirs[:] = [d for d in dirs if d not in ignore_dirs and not d.startswith('.')]
        
        for name in files:
            if name.startswith('.'): continue
            full_path = os.path.join(root, name)
            rel_path = full_path[base_path_len:].lstrip(os.sep)
            file_set.add(rel_path)
    return file_set

ref_path = r"C:\androidProject\gitproject\RetroArch_Ref"
work_path = r"C:\androidProject\RetroPlayArch"

ignore = {'build', '.git', '.gradle', 'node_modules', '_BACKUP'}

print("Scanning Reference...")
ref_files = list_files(ref_path, ignore)
print(f"Ref files: {len(ref_files)}")

print("Scanning Work...")
work_files = list_files(work_path, ignore)
print(f"Work files: {len(work_files)}")

unique_files = work_files - ref_files
print(f"Unique files: {len(unique_files)}")

with open("unique_files_final.txt", "w", encoding="utf-8") as f:
    for path in sorted(unique_files):
        f.write(path + "\n")

print("Done. Wrote unique_files_final.txt")
