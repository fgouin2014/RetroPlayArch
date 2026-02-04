import re
import xml.etree.ElementTree as ET

file_path = r'c:\androidProject\RetroPlayArch\pkg\android\phoenix\docs\controls.xml'

# The file is large and XML parsing might be slow or fail if it's not perfect XML.
# But let's try a regex approach to extract player blocks.

with open(file_path, 'r', encoding='utf-8') as f:
    content = f.read()

# Each player is inside a <game> and starts with <player ...> and ends with </player>
player_blocks = re.findall(r'<player.*?>.*?</player>', content, re.DOTALL)

configurations = set()

for block in player_blocks:
    # Extract constants in this player block
    constants = tuple(sorted(list(set(re.findall(r'<constant name="([^"]+)"', block)))))
    if constants:
        configurations.add(constants)

print(f"Total unique player configurations (sets of constants): {len(configurations)}")
for config in sorted(list(configurations)):
    print(f"  - {', '.join(config)}")
