
def count_braces(file_path):
    with open(file_path, 'r', encoding='utf-8') as f:
        content = f.read()
    
    balance = 0
    lines = content.split('\n')
    in_function = False
    for i, line in enumerate(lines):
        line_num = i + 1
        for char in line:
            if char == '{':
                balance += 1
                if balance == 1:
                    print(f"Brace opened at line {line_num}")
            elif char == '}':
                balance -= 1
                if balance == 0:
                    print(f"Brace closed at line {line_num} (Function/Class end?)")
        
        if balance < 0:
            print(f"Negative balance at line {line_num}: {line}")
            balance = 0 
    
    print(f"Final balance: {balance}")

count_braces(r'c:\androidProject\RetroPlayArch\pkg\android\phoenix\src\com\retroplayarch\browser\retroplay\ui\screen\GameDetailsScreen.kt')
