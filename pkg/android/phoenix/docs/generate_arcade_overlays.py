import os

# Base directory for the new overlays
BASE_DIR = r"pkg/android/phoenix/assets/overlays/gamepads/arcade-auto"

# Data structure for buttons
# Each entry is (main_string, extra_dict)
COMMON_LANDSCAPE = [
    ("left,0.04375,0.80208333333,radial,0.0525,0.0875", {}),
    ("right,0.19375,0.80208333333,radial,0.0525,0.0875", {}),
    ("up,0.11845,0.67708333333,radial,0.0525,0.0875", {}),
    ("down,0.11845,0.92708333333,radial,0.0525,0.0875", {}),
    ("left|down,0.04375,0.9270833333333,radial,0.03125,0.0520833333333", {}),
    ("right|up,0.19375,0.67708333333,radial,0.03125,0.0520833333333", {}),
    ("up|left,0.04375,0.67708333333,radial,0.03125,0.0520833333333", {}),
    ("down|right,0.19375,0.9270833333333,radial,0.03125,0.0520833333333", {}),
    ("analog_left,0.11845,0.8021,radial,0.09,0.14", {"overlay": "img/analog-stick.png", "pct": "0.75", "movable": "true"}),
    ("nul,0.11845,0.8021,radial,0.127575,0.212625", {"overlay": "img/analog-background.png"}),
    ("start,0.9125,0.1,radial,0.0425,0.07", {"overlay": "img/start.png"}),
    ("select,0.06,0.1,radial,0.025,0.04166666666", {"overlay": "img/coin.png"}),
    ("menu_toggle,0.50125,0.1,radial,0.025,0.04166666666", {"overlay": "img/rgui.png"}),
]

ACTION_LANDSCAPE = [
    ("a,0.875,0.858333333333,radial,0.0425,0.07", {"overlay": "img/button-white.png"}),
    ("b,0.795,0.911,radial,0.0425,0.07", {"overlay": "img/button-red.png"}),
    ("x,0.8395,0.72916666667,radial,0.0425,0.07", {"overlay": "img/button-white.png"}),
    ("y,0.76,0.77916666667,radial,0.0425,0.07", {"overlay": "img/button-red.png"}),
    ("l,0.92,0.679166666667,radial,0.0425,0.07", {"overlay": "img/button-blue.png"}),
    ("r,0.955,0.8083333333333,radial,0.0425,0.07", {"overlay": "img/button-blue.png"}),
]

COMMON_PORTRAIT = [
    ("left,0.09375,0.86875,radial,0.0875,0.0525", {}),
    ("right,0.34375,0.86875,radial,0.0875,0.0525", {}),
    ("up,0.21875,0.79375,radial,0.0875,0.0525", {}),
    ("down,0.21875,0.94375,radial,0.0875,0.0525", {}),
    ("left|down,0.09375,0.94375,radial,0.0521,0.03125", {}),
    ("right|up,0.34375,0.79375,radial,0.0521,0.03125", {}),
    ("up|left,0.09375,0.79375,radial,0.0521,0.03125", {}),
    ("down|right,0.34375,0.94375,radial,0.0521,0.03125", {}),
    ("analog_left,0.21875,0.86875,radial,0.14,0.09", {"overlay": "img/analog-stick.png", "pct": "0.75", "movable": "true"}),
    ("nul,0.21875,0.87275,rect,0.21,0.13", {"overlay": "img/analog-background.png"}),
    ("start,0.5,0.69625,radial,0.07,0.0425", {"overlay": "img/start.png"}),
    ("select,0.1,0.5771,radial,0.0417,0.025", {"overlay": "img/coin.png"}),
    ("menu_toggle,0.5,0.5771,radial,0.0417,0.025", {"overlay": "img/rgui.png"}),
]

ACTION_PORTRAIT = [
    ("a,0.93,0.9,radial,0.07,0.0425", {"overlay": "img/button-blue.png"}),
    ("b,0.77916666667,0.92,radial,0.07,0.0425", {"overlay": "img/button-white.png"}),
    ("x,0.733333333,0.8325,radial,0.07,0.0425", {"overlay": "img/button-white.png"}),
    ("y,0.6270833333333,0.94375,radial,0.07,0.0425", {"overlay": "img/button-red.png"}),
    ("l,0.5895833333333,0.855,radial,0.07,0.0425", {"overlay": "img/button-red.png"}),
    ("r,0.8875,0.81,radial,0.07,0.0425", {"overlay": "img/button-blue.png"}),
]

def generate(orientation, count):
    filename = f"{orientation.lower()}-{count}b.cfg"
    filepath = os.path.join(BASE_DIR, filename)
    
    descs = COMMON_LANDSCAPE if orientation == "Landscape" else COMMON_PORTRAIT
    action_descs = ACTION_LANDSCAPE[:count] if orientation == "Landscape" else ACTION_PORTRAIT[:count]
    all_items = descs + action_descs
    
    with open(filepath, 'w') as f:
        f.write("overlays = 1\n\n")
        f.write("overlay0_full_screen = true\n")
        f.write("overlay0_normalized = true\n")
        f.write(f"overlay0_name = \"{orientation.lower()}-{count}b\"\n")
        f.write("overlay0_range_mod = 1.5\n")
        f.write("overlay0_alpha_mod = 2.0\n\n")
        f.write(f"overlay0_descs = {len(all_items)}\n")
        
        for idx, (main, extras) in enumerate(all_items):
            f.write(f"overlay0_desc{idx} = \"{main}\"\n")
            for k, v in extras.items():
                f.write(f"overlay0_desc{idx}_{k} = {v}\n")

if __name__ == "__main__":
    if not os.path.exists(BASE_DIR):
        os.makedirs(BASE_DIR)
    for c in range(1, 7):
        generate("Landscape", c)
        generate("Portrait", c)
    print("Sucessfully generated 12 structured configs.")
