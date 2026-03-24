import xml.etree.ElementTree as ET
import os
import csv

# Paths
LISTINFO_XML = r'c:\androidProject\RetroPlayArch\pkg\android\phoenix\docs\ListInfo.xml'
SOURCE_A = r'K:\roms_2026\retroplayarch\roms\mame'
SOURCE_B = r'K:\RetroArchPlay\roms\mame'
REPORT_CSV = r'K:\mame_1g1r_audit.csv'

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

def audit_directory(dir_path, clone_map):
    print(f"Auditing {dir_path}...")
    results = []
    
    if not os.path.exists(dir_path):
        print(f"Warning: {dir_path} does not exist.")
        return results

    for root, dirs, files in os.walk(dir_path):
        for file in files:
            if file.endswith('.zip'):
                rom = file[:-4]
                status = "PARENT"
                parent = ""
                
                if rom in clone_map:
                    status = "CLONE"
                    parent = clone_map[rom]
                
                results.append({
                    'File': file,
                    'ROM': rom,
                    'Status': status,
                    'Parent': parent,
                    'Path': os.path.relpath(os.path.join(root, file), dir_path)
                })
    return results

def main():
    clone_map = parse_listinfo()
    
    # Audit Source A (roms_2026)
    audit_a = audit_directory(SOURCE_A, clone_map)
    
    # Audit Source B (RetroArchPlay)
    audit_b = audit_directory(SOURCE_B, clone_map)
    
    # Write report
    with open(REPORT_CSV, 'w', newline='', encoding='utf-8') as f:
        writer = csv.DictWriter(f, fieldnames=['Source', 'File', 'ROM', 'Status', 'Parent', 'Path'])
        writer.writeheader()
        for r in audit_a:
            r['Source'] = 'roms_2026'
            writer.writerow(r)
        for r in audit_b:
            r['Source'] = 'RetroArchPlay'
            writer.writerow(r)
            
    print(f"Audit complete. Report saved to {REPORT_CSV}")
    
    # Summary for roms_2026
    parents_a = [r for r in audit_a if r['Status'] == 'PARENT']
    clones_a = [r for r in audit_a if r['Status'] == 'CLONE']
    
    print(f"\nSummary for K:\\roms_2026\\mame:")
    print(f"- Total ZIPs: {len(audit_a)}")
    print(f"- Parents: {len(parents_a)}")
    print(f"- Clones: {len(clones_a)}")

if __name__ == "__main__":
    main()
