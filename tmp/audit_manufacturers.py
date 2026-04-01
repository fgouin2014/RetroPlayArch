import json
import collections
import os

def analyze_manufacturers():
    json_path = r'c:\androidProject\RetroPlayArch\pkg\android\phoenix\assets\database\arcade_mapping.json'
    if not os.path.exists(json_path):
        print(f"File not found: {json_path}")
        return

    with open(json_path, 'r', encoding='utf-8') as f:
        try:
            data = json.load(f)
        except Exception as e:
            print(f"Error loading JSON: {e}")
            return

    manufacturers = []
    for key, value in data.items():
        if isinstance(value, dict) and 'manufacturer' in value:
            manufacturers.append(value['manufacturer'])

    counts = collections.Counter(manufacturers)
    
    # Sort by name to find variations easily
    sorted_items = sorted(counts.items())
    
    with open('manufacturer_audit.txt', 'w', encoding='utf-8') as out:
        for man, count in sorted_items:
            out.write(f"{count:5d} | {man}\n")
    
    print(f"Extracted {len(sorted_items)} unique manufacturers to manufacturer_audit.txt")

if __name__ == "__main__":
    analyze_manufacturers()
