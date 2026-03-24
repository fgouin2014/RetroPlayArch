import xml.etree.ElementTree as ET
import os
import shutil

# Paths
LISTINFO_XML = r'c:\androidProject\RetroPlayArch\pkg\android\phoenix\docs\ListInfo.xml'
SOURCE_DIR = r'K:\roms_2026\retroplayarch\roms\FBNeo - Arcade Games'
QUARANTINE_DIR = os.path.join(SOURCE_DIR, '_Clones')

def parse_listinfo():
    print("Parsing ListInfo.xml...")
    clone_to_parent = {}
    
    try:
        context = ET.iterparse(LISTINFO_XML, events=('end',))
        for event, elem in context:
            if elem.tag == 'game':
                rom = elem.get('name')
                parent = elem.get('cloneof')
                if parent:
                    clone_to_parent[rom] = parent
                elem.clear()
    except Exception as e:
        print(f"Error: {e}")
    return clone_to_parent

def move_clones(dir_path, clone_map):
    if not os.path.exists(QUARANTINE_DIR):
        os.makedirs(QUARANTINE_DIR)
        print(f"Created quarantine directory: {QUARANTINE_DIR}")

    moved_count = 0
    # We walk the directory to find files
    for root, dirs, files in list(os.walk(dir_path)):
        # Skip the quarantine dir itself to avoid infinite recursion or moving moved files
        if QUARANTINE_DIR in root:
            continue
            
        for file in files:
            if file.endswith('.zip'):
                rom = file[:-4]
                if rom in clone_map:
                    src = os.path.join(root, file)
                    dest = os.path.join(QUARANTINE_DIR, file)
                    
                    # Ensure no collisions in quarantine (flat)
                    if os.path.exists(dest):
                        dest = os.path.join(QUARANTINE_DIR, f"{rom}_dup_{moved_count}.zip")
                    
                    try:
                        shutil.move(src, dest)
                        print(f"Moved: {file} (Clone of {clone_map[rom]}) -> _Clones/")
                        moved_count += 1
                    except Exception as e:
                        print(f"Error moving {file}: {e}")
                        
    return moved_count

def main():
    clone_map = parse_listinfo()
    moved = move_clones(SOURCE_DIR, clone_map)
    print(f"\nFinished! Moved {moved} clones to {QUARANTINE_DIR}")

if __name__ == "__main__":
    main()
