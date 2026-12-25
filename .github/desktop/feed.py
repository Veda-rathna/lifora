"""Plays GitHub for the test of the update: offers the file $1 under the name $2 as version 99.0.0, on http://127.0.0.1:$3."""
import hashlib
import json
import os
import socketserver
import sys
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

path, name, port = sys.argv[1], sys.argv[2], int(sys.argv[3])
home = f"http://127.0.0.1:{port}"
with open(path, "rb") as f:
    data = f.read()
answers = {
    "/git/matching-refs/tags/computer-": [{"ref": "refs/tags/computer-99.0.0"}],
    "/releases/tags/computer-99.0.0": {
        "html_url": home,
        "assets": [{"name": name, "size": len(data), "digest": "sha256:" + hashlib.sha256(data).hexdigest(), "browser_download_url": home + "/file"}],
    },
}


class Feed(BaseHTTPRequestHandler):
    def do_GET(self):
        body = data if self.path == "/file" else json.dumps(answers[self.path]).encode() if self.path in answers else None
        print("asked for", self.path, os.path.basename(path) if body is data else "", flush=True)
        self.send_response(200 if body else 404)
        self.send_header("Content-Length", str(len(body or b"")))
        self.end_headers()
        self.wfile.write(body or b"")

    def log_message(self, *args):
        pass


class Server(ThreadingHTTPServer):
    def server_bind(self):
        # without Python's own search for the computer's name, which can take half a minute on a Mac and answers nobody meanwhile
        socketserver.TCPServer.server_bind(self)
        self.server_name, self.server_port = "127.0.0.1", port


Server(("127.0.0.1", port), Feed).serve_forever()
