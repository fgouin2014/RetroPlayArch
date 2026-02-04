import re
from collections import Counter

file_path = r'c:\androidProject\RetroPlayArch\pkg\android\phoenix\docs\controls.xml'

with open(file_path, 'r', encoding='utf-8') as f:
    content = f.read()

# 1. Unique numButtons values
num_buttons = sorted(list(set(re.findall(r'numButtons="(\d+)"', content))))
print(f"Unique numButtons values: {num_buttons}")
print(f"Total unique numButtons: {len(num_buttons)}")

# 2. Unique control names
control_names = sorted(list(set(re.findall(r'control name="([^"]+)"', content))))
print(f"\nUnique control names ({len(control_names)}):")
for name in control_names:
    print(f"  - {name}")

# 3. Unique constant values
constants = sorted(list(set(re.findall(r'constant name="([^"]+)"', content))))
print(f"\nUnique constants ({len(constants)}):")
for const in constants:
    print(f"  - {const}")

# 4. Combinations of control names for each player?
# This might be what "configurations" means if it's about layout.
