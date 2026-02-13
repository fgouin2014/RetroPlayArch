import tkinter as tk
from tkinter import ttk, messagebox
import sqlite3
import subprocess
import os
import time
import threading

# CONFIGURATION
PACKAGE_NAME = "com.retroplayarch"
# Room database name in app storage (v15 follows the recent migration)
DB_NAME = "game_database_v15" 
LOCAL_DB = "live_debug.db"
ADB_CMD = f"adb exec-out run-as {PACKAGE_NAME} cat databases/{DB_NAME} > {LOCAL_DB}"

class LiveInspectorApp:
    def __init__(self, root):
        self.root = root
        self.root.title(f"Phoenix DB Live Inspector - {PACKAGE_NAME}")
        self.root.geometry("1600x900")
        
        self.search_var = tk.StringVar()
        self.search_var.trace_add("write", lambda *args: self.filter_data())

        # --- Toolbar ---
        toolbar = ttk.Frame(root)
        toolbar.pack(fill=tk.X, padx=5, pady=5)
        
        self.btn_refresh = ttk.Button(toolbar, text="Force Refresh Now", command=self.refresh_data)
        self.btn_refresh.pack(side=tk.LEFT)
        
        ttk.Label(toolbar, text="Search:").pack(side=tk.LEFT, padx=(20, 5))
        self.ent_search = ttk.Entry(toolbar, textvariable=self.search_var, width=40)
        self.ent_search.pack(side=tk.LEFT)

        self.lbl_status = ttk.Label(toolbar, text="Status: Ready")
        self.lbl_status.pack(side=tk.LEFT, padx=10)
        
        self.chk_auto_var = tk.BooleanVar(value=False)
        self.chk_auto = ttk.Checkbutton(toolbar, text="Auto-Refresh (5s)", variable=self.chk_auto_var, command=self.toggle_auto)
        self.chk_auto.pack(side=tk.RIGHT)

        # --- Statistics ---
        stats_frame = ttk.LabelFrame(root, text="Library Statistics")
        stats_frame.pack(fill=tk.X, padx=5, pady=5)
        
        self.lbl_counts = ttk.Label(stats_frame, text="Loading...")
        self.lbl_counts.pack(padx=10, pady=5)

        # --- Main Layout (PanedWindow) ---
        self.paned = ttk.PanedWindow(root, orient=tk.VERTICAL)
        self.paned.pack(fill=tk.BOTH, expand=True, padx=5, pady=5)

        # --- Data Grid Frame ---
        self.tree_frame = ttk.Frame(self.paned)
        self.paned.add(self.tree_frame, weight=3)
        
        # Expanded columns for v15 schema
        self.columns = (
            "ID", "Title", "System", "Genre", "Dev", "Pub", "Rel", "Players", 
            "Scan", "Path", "Core", "PlayCount", "Time", "Label"
        )
        self.tree = ttk.Treeview(self.tree_frame, columns=self.columns, show="headings")
        
        # Define headings and column widths
        widths = {
            "ID": 50, "Title": 250, "System": 120, "Genre": 100, "Dev": 100, 
            "Pub": 100, "Rel": 80, "Players": 60, "Scan": 80, "Path": 300, 
            "Core": 120, "PlayCount": 80, "Time": 80, "Label": 150
        }
        
        for col in self.columns:
            self.tree.heading(col, text=col, command=lambda c=col: self.sort_tree(c, False))
            self.tree.column(col, width=widths.get(col, 100), anchor=tk.W)
        
        # Scrollbars
        vsb = ttk.Scrollbar(self.tree_frame, orient="vertical", command=self.tree.yview)
        hsb = ttk.Scrollbar(self.tree_frame, orient="horizontal", command=self.tree.xview)
        self.tree.configure(yscrollcommand=vsb.set, xscrollcommand=hsb.set)
        
        vsb.pack(side=tk.RIGHT, fill=tk.Y)
        hsb.pack(side=tk.BOTTOM, fill=tk.X)
        self.tree.pack(fill=tk.BOTH, expand=True)

        # --- Detail Pane ---
        self.detail_frame = ttk.LabelFrame(self.paned, text="Selection Details")
        self.paned.add(self.detail_frame, weight=1)
        
        self.detail_text = tk.Text(self.detail_frame, wrap=tk.WORD, height=8, background="#f0f0f0")
        self.detail_text.pack(fill=tk.BOTH, expand=True, padx=5, pady=5)
        
        self.tree.bind("<<TreeviewSelect>>", self.on_select)

        # Internal data storage for filtering
        self.all_data = []

        # Start
        self.refresh_data()

    def pull_database(self):
        try:
            # Run ADB command
            result = subprocess.run(ADB_CMD, shell=True, capture_output=True)
            if result.returncode != 0:
                return f"ADB Error: {result.stderr.decode('utf-8')}"
            return None
        except Exception as e:
            return str(e)

    def refresh_data(self):
        self.lbl_status.config(text="Status: Pulling DB...")
        self.root.update_idletasks()
        
        err = self.pull_database()
        if err:
            self.lbl_status.config(text=f"Status: Failed - {err}")
            return

        self.lbl_status.config(text="Status: Reading DB...")
        
        try:
            conn = sqlite3.connect(LOCAL_DB)
            conn.row_factory = sqlite3.Row  # Allow access by column name
            cursor = conn.cursor()
            
            # Stats
            cursor.execute("SELECT COUNT(*) FROM games")
            total_games = cursor.fetchone()[0]
            
            cursor.execute("SELECT COUNT(DISTINCT system) FROM games")
            total_systems = cursor.fetchone()[0]
            
            cursor.execute("SELECT COUNT(DISTINCT playlistName) FROM games")
            total_playlists = cursor.fetchone()[0]

            self.lbl_counts.config(text=f"Total Games: {total_games} | Systems: {total_systems} | Playlists: {total_playlists}")

            # Fetch all columns including description for the detail pane
            cursor.execute("""
                SELECT rowid, title, system, systemCategory, genre, developer, publisher, released, players, 
                       scanStatus, discoveredAt, path, coreName, playCount, runtimeTotalSeconds, label, description
                FROM games 
                ORDER BY rowid DESC
            """)
            self.all_data = [dict(row) for row in cursor.fetchall()]
            
            conn.close()
            self.filter_data() # Update the grid
            
            self.lbl_status.config(text=f"Status: Updated at {time.strftime('%H:%M:%S')}")
            
        except sqlite3.OperationalError as e:
            if "no such table: games" in str(e):
                self.lbl_status.config(text=f"Status: DB v15 found but 'games' table missing. Resetting...")
            else:
                self.lbl_status.config(text=f"Status: DB Error - {e}")
        except Exception as e:
            self.lbl_status.config(text=f"Status: Error - {e}")

    def filter_data(self):
        query = self.search_var.get().lower()
        
        # Clear tree
        for item in self.tree.get_children():
            self.tree.delete(item)
            
        for item in self.all_data:
            # Match against multiple fields
            match_fields = [
                str(item['title']), str(item['system']), str(item['path']), 
                str(item['genre']), str(item['developer']), str(item['label'])
            ]
            if not query or any(query in f.lower() for f in match_fields):
                # Prepare display values (mapping back to tree columns)
                display_values = (
                    item['rowid'], item['title'], item['system'], item['genre'], 
                    item['developer'], item['publisher'], item['released'], item['players'],
                    item['scanStatus'], item['path'], item['coreName'], 
                    item['playCount'], item['runtimeTotalSeconds'], item['label']
                )
                self.tree.insert("", tk.END, values=display_values, iid=str(item['rowid']))

    def on_select(self, event):
        selected = self.tree.selection()
        if not selected:
            return
            
        row_id = int(selected[0])
        # Find item in all_data
        item = next((i for i in self.all_data if i['rowid'] == row_id), None)
        
        if item:
            self.detail_text.config(state=tk.NORMAL)
            self.detail_text.delete("1.0", tk.END)
            
            details = [
                f"TITLE: {item['title']}",
                f"SYSTEM: {item['system']} ({item['systemCategory']})",
                f"PATH: {item['path']}",
                f"SCAN STATUS: {item['scanStatus']} (Discovered: {time.ctime(item['discoveredAt']/1000) if item['discoveredAt'] > 0 else 'N/A'})",
                "-" * 40,
                f"METADATA:",
                f"  Genre: {item['genre']}",
                f"  Developer: {item['developer']} / Publisher: {item['publisher']}",
                f"  Released: {item['released']} / Players: {item['players']}",
                f"  Label: {item['label']}",
                "-" * 40,
                f"DESCRIPTION:",
                item['description'] if item['description'] else "No description available."
            ]
            self.detail_text.insert(tk.END, "\n".join(details))
            self.detail_text.config(state=tk.DISABLED)

    def toggle_auto(self):
        if self.chk_auto_var.get():
            self.auto_refresh_loop()

    def auto_refresh_loop(self):
        if self.chk_auto_var.get():
            self.refresh_data()
            self.root.after(5000, self.auto_refresh_loop)

    def sort_tree(self, col, reverse):
        l = [(self.tree.set(k, col), k) for k in self.tree.get_children('')]
        try:
            # Try numeric sort for ID, PlayCount, Time, etc.
            l.sort(key=lambda t: float(t[0]), reverse=reverse)
        except ValueError:
            l.sort(key=lambda t: t[0].lower(), reverse=reverse)

        for index, (val, k) in enumerate(l):
            self.tree.move(k, '', index)

        self.tree.heading(col, command=lambda: self.sort_tree(col, not reverse))

if __name__ == "__main__":
    root = tk.Tk()
    app = LiveInspectorApp(root)
    root.mainloop()
