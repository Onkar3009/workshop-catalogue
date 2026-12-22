"""Private Compose receiver. Persist the receipt before replying to the sender."""
from http.server import BaseHTTPRequestHandler, HTTPServer
from pathlib import Path
import sqlite3

database = sqlite3.connect("/data/inbox.db")
database.execute("CREATE TABLE IF NOT EXISTS inbox (id INTEGER PRIMARY KEY, received TEXT DEFAULT CURRENT_TIMESTAMP)")
fault = Path("/tmp/lose-reply")

class Receiver(BaseHTTPRequestHandler):
    def do_POST(self):
        identifier = self.path.removeprefix("/confirm/")
        if not identifier.isdecimal():
            self.send_error(400)
            return
        with database:
            database.execute("INSERT OR IGNORE INTO inbox(id) VALUES (?)", (int(identifier),))
        if fault.exists():
            fault.unlink()
            self.close_connection = True
            return
        self.send_response(204)
        self.end_headers()

HTTPServer(("0.0.0.0", 9000), Receiver).serve_forever()
