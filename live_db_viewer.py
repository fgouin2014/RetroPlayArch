import tkinter as tk
from tkinter import ttk
import sqlite3
import subprocess
import os
import time
import threading

# CONFIGURATION
PACKAGE_NAME = "com.retroplayarch"
DB_NAME = "game_database"
LOCAL_DB = "live_debug.db"
ADB_CMD = f"adb exec-out run-as {PACKAGE_NAME} cat databases/{DB_NAME} > {LOCAL_DB}"

class LiveInspectorApp:
    def __init__(self, root):
        self.root = root
        self.root.title(f"Phoenix DB Live Inspector - {PACKAGE_NAME}")
        self.root.geometry("1400x800")
        
        # --- Toolbar ---
        toolbar = ttk.Frame(root)
        toolbar.pack(fill=tk.X, padx=5, pady=5)
        
        self.btn_refresh = ttk.Button(toolbar, text="Force Refresh Now", command=self.refresh_data)
        self.btn_refresh.pack(side=tk.LEFT)
        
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

        # --- Data Grid ---
        # Treeview for Games
        self.tree_frame = ttk.Frame(root)
        self.tree_frame.pack(fill=tk.BOTH, expand=True, padx=5, pady=5)
        
        columns = ("ID", "Title", "System", "Playlist", "Path", "Core", "Play Count", "Time")
        self.tree = ttk.Treeview(self.tree_frame, columns=columns, show="headings")
        
        # Define headings
        for col in columns:
            self.tree.heading(col, text=col, command=lambda c=col: self.sort_tree(c, False))
            self.tree.column(col, width=150)
        
        # Scrollbars
        vsb = ttk.Scrollbar(self.tree_frame, orient="vertical", command=self.tree.yview)
        hsb = ttk.Scrollbar(self.tree_frame, orient="horizontal", command=self.tree.xview)
        self.tree.configure(yscrollcommand=vsb.set, xscrollcommand=hsb.set)
        
        vsb.pack(side=tk.RIGHT, fill=tk.Y)
        hsb.pack(side=tk.BOTTOM, fill=tk.X)
        self.tree.pack(fill=tk.BOTH, expand=True)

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
            cursor = conn.cursor()
            
            # Stats
            cursor.execute("SELECT COUNT(*) FROM games")
            total_games = cursor.fetchone()[0]
            
            cursor.execute("SELECT COUNT(DISTINCT system) FROM games")
            total_systems = cursor.fetchone()[0]
            
            cursor.execute("SELECT COUNT(DISTINCT playlistName) FROM games")
            total_playlists = cursor.fetchone()[0]

            self.lbl_counts.config(text=f"Total Games: {total_games} | Systems: {total_systems} | Playlists: {total_playlists}")

            # Data
            # Note: Checking for new schema 'games' table
            cursor.execute("SELECT rowid, title, system, playlistName, path, coreName, playCount, runtimeTotalSeconds FROM games ORDER BY rowid DESC LIMIT 500")
            rows = cursor.fetchall()
            
            # Clear tree
            for item in self.tree.get_children():
                self.tree.delete(item)
                
            for row in rows:
                self.tree.insert("", tk.END, values=row)

            conn.close()
            self.lbl_status.config(text=f"Status: Updated at {time.strftime('%H:%M:%S')}")
            
        except Exception as e:
            self.lbl_status.config(text=f"Status: DB Error - {e}")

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
            l.sort(key=lambda t: float(t[0]), reverse=reverse)
        except ValueError:
            l.sort(reverse=reverse)

        for index, (val, k) in enumerate(l):
            self.tree.move(k, '', index)

        self.tree.heading(col, command=lambda: self.sort_tree(col, not reverse))

if __name__ == "__main__":
    root = tk.Tk()
    app = LiveInspectorApp(root)
    root.mainloop()
