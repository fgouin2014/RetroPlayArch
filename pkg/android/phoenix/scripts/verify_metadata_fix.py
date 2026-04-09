import sqlite3

db_path = r'C:\androidProject\RetroPlayArch\pkg\android\phoenix\assets\database\libretrodb.sqlite'
conn = sqlite3.connect(db_path)
c = conn.cursor()

def test_identification(md5):
    print(f"\nIdentifying MD5: {md5}")
    query = """
        SELECT g.*, 
               r.name as rom_name, r.md5 as rom_md5,
               p.name as platform_name,
               d.name as developer_name,
               pub.name as publisher_name,
               reg.name as region_name,
               gen.name as genre_name
        FROM roms r
        INNER JOIN games g ON r.id = g.id
        LEFT JOIN platforms p ON g.platform_id = p.id
        LEFT JOIN developers d ON g.developer_id = d.id
        LEFT JOIN publishers pub ON g.publisher_id = pub.id
        LEFT JOIN regions reg ON g.region_id = reg.id
        LEFT JOIN genres gen ON g.genre_id = gen.id
        WHERE r.md5 = ? OR r.md5 = ?
        LIMIT 1
    """
    c.execute(query, (md5.upper(), md5.lower()))
    row = c.fetchone()
    if row:
        print("MATCH FOUND:")
        cols = [description[0] for description in c.description]
        res = dict(zip(cols, row))
        print(f"  Title: {res.get('full_name')}")
        print(f"  Year:  {res.get('release_year')}")
        print(f"  Users: {res.get('users')}")
        print(f"  Genre: {res.get('genre_name')}")
    else:
        print("NO MATCH FOUND.")

# Test with a known MD5 from the database
c.execute("SELECT md5 FROM roms WHERE md5 != '' LIMIT 1")
sample_md5 = c.fetchone()[0]
test_identification(sample_md5)

conn.close()
