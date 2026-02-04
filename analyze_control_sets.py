import re

file_path = r'c:\androidProject\RetroPlayArch\pkg\android\phoenix\docs\controls.xml'

with open(file_path, 'r', encoding='utf-8') as f:
    content = f.read()

# Each player block
player_blocks = re.findall(r'<player.*?>.*?</player>', content, re.DOTALL)

control_sets = set()

for block in player_blocks:
    # Extract control names in this player block
    names = tuple(sorted(list(set(re.findall(r'<control name="([^"]+)"', block)))))
    if names:
        control_sets.add(names)

print(f"Total unique control sets: {len(control_sets)}")
