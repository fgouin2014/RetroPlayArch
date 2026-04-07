import sqlite3
import difflib

def analyze_fuzzy_parents():
    conn = sqlite3.connect('assets/database/libretrodb.sqlite')
    c = conn.cursor()
    
    # Platform 82 = NES
    # Get games WITH players
    c.execute("SELECT id, full_name, users FROM games WHERE platform_id = 82 AND users IS NOT NULL")
    parents = {row[1]: row[2] for row in c.fetchall()}
    
    # Get games WITHOUT players
    c.execute("SELECT id, full_name FROM games WHERE platform_id = 82 AND users IS NULL LIMIT 20")
    orphans = c.fetchall()
    
    print(f"Targeting {len(orphans)} orphans with {len(parents)} potential parents.")
    
    for orphan_id, orphan_name in orphans:
        # Simple heuristic: remove region/tags
        base_name = orphan_name.split('(')[0].strip()
        
        match = None
        # Try exact match on base name
        for p_name, p_users in parents.items():
            if base_name in p_name:
                match = (p_name, p_users)
                break
        
        if match:
            print(f"ORPHAN: {orphan_name} -> MATCHED: {match[0]} (Users: {match[1]})")
        else:
            print(f"ORPHAN: {orphan_name} -> NO MATCH FOUND")
            
    conn.close()

if __name__ == "__main__":
    analyze_fuzzy_parents()
