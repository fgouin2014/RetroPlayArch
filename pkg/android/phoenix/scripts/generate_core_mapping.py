import requests
import re
import json
import os

# Configuration
REPO_URL = "https://api.github.com/repos/libretro/libretro-core-info/contents"
RAW_URL_BASE = "https://raw.githubusercontent.com/libretro/libretro-core-info/master"
OUTPUT_FILE = "core_mapping.json"

# Sanitization logic from libretro-common/file/file_path.c
def sanitize_path_part(path_part):
    if not path_part:
        return None
    
    # Special characters to remove: < > : " / \ | ? *
    special_chars = '<>:"/\\|?*'
    sanitized = "".join(c for c in path_part if c not in special_chars)
    return sanitized

def fetch_info_files():
    print(f"Fetching file list from {REPO_URL}...")
    try:
        response = requests.get(REPO_URL)
        response.raise_for_status()
        files = response.json()
        info_files = [f['name'] for f in files if f['name'].endswith('.info')]
        return info_files
    except Exception as e:
        print(f"Error fetching file list: {e}")
        return []

def parse_info_file(filename):
    url = f"{RAW_URL_BASE}/{filename}"
    try:
        response = requests.get(url)
        response.raise_for_status()
        content = response.text
        
        # Extract corename
        match = re.search(r'corename\s*=\s*"(.*?)"', content)
        if match:
            return match.group(1)
        return None
    except Exception as e:
        print(f"Error fetching/parsing {filename}: {e}")
        return None

def main():
    info_files = fetch_info_files()
    mapping = {}
    
    print(f"Found {len(info_files)} .info files. Processing...")
    
    for filename in info_files:
        corename = parse_info_file(filename)
        if corename:
            # --- Apply User Rules ---
            clean_name = corename

            # 1. Truncate Suffixes
            suffixes_to_remove = [
                " Accuracy", 
                " Balanced", 
                " Performance", 
                " Profile"
            ]
            for suffix in suffixes_to_remove:
                if clean_name.endswith(suffix):
                    clean_name = clean_name[:-len(suffix)]
            
            # Remove parenthetical versions e.g. " (v1.2)" or " (0.78)"
            # Check for space + parenthesis at end
            clean_name = re.sub(r' \([^\)]*\)$', '', clean_name)

            # 2. Beetle Rule
            # "Beetle Supafaust" -> "Supafaust"
            # "Beetle PSX" -> "PSX" (This seems to be the logical implication of "loses the prefix")
            if clean_name.startswith("Beetle "):
                clean_name = clean_name[7:] # Remove "Beetle "

            # 3. Final Sanitization
            sanitized_name = sanitize_path_part(clean_name)
            
            # The .so name typically matches the info filename without .info
            # ex: snes9x_libretro.info -> snes9x_libretro.so
            base_name = filename.replace('.info', '')
            
            # Construct entry
            mapping[base_name] = sanitized_name
            print(f"Mapped {base_name} -> {sanitized_name} (was: {corename})")
            
    with open(OUTPUT_FILE, 'w') as f:
        json.dump(mapping, f, indent=4, sort_keys=True)
        
    print(f"Successfully generated {OUTPUT_FILE} with {len(mapping)} entries.")

if __name__ == "__main__":
    main()
