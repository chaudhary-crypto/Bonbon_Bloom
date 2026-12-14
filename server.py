import http.server
import socketserver
import os
import mimetypes

PORT = 3000
DIRECTORY = os.path.join(os.getcwd(), "public")

class CustomHTTPHandler(http.server.SimpleHTTPRequestHandler):
    protocol_version = "HTTP/1.1"

    def __init__(self, *args, **kwargs):
        super().__init__(*args, directory=DIRECTORY, **kwargs)

    def log_message(self, format, *args):
        try:
            super().log_message(format, *args)
        except OSError:
            pass

    def _send_download_headers(self, path):
        self.send_header("Access-Control-Allow-Origin", "*")
        self.send_header("Cache-Control", "no-cache, must-revalidate")
        self.send_header("Accept-Ranges", "bytes")
        if os.path.isfile(path):
            filename = os.path.basename(path)
            if filename.endswith(".apk"):
                self.send_header("Content-Type", "application/vnd.android.package-archive")
                self.send_header("Content-Disposition", f'attachment; filename="{filename}"')
            elif filename.endswith(".aab"):
                self.send_header("Content-Type", "application/octet-stream")
                self.send_header("Content-Disposition", f'attachment; filename="{filename}"')
            elif filename.endswith(".zip"):
                self.send_header("Content-Type", "application/zip")
                self.send_header("Content-Disposition", f'attachment; filename="{filename}"')
            elif filename.endswith(".png"):
                self.send_header("Content-Type", "image/png")
                self.send_header("Content-Disposition", f'inline; filename="{filename}"')
            elif filename.endswith(".jpg") or filename.endswith(".jpeg"):
                self.send_header("Content-Type", "image/jpeg")
                self.send_header("Content-Disposition", f'inline; filename="{filename}"')

    def end_headers(self):
        self.send_header("Access-Control-Allow-Origin", "*")
        self.send_header("Cache-Control", "no-cache, must-revalidate")
        self.send_header("Accept-Ranges", "bytes")
        path = self.translate_path(self.path)
        if os.path.isfile(path):
            filename = os.path.basename(path)
            if filename.endswith(".apk"):
                self.send_header("Content-Type", "application/vnd.android.package-archive")
                self.send_header("Content-Disposition", f'attachment; filename="{filename}"')
            elif filename.endswith(".aab"):
                self.send_header("Content-Type", "application/octet-stream")
                self.send_header("Content-Disposition", f'attachment; filename="{filename}"')
            elif filename.endswith(".zip"):
                self.send_header("Content-Type", "application/zip")
                self.send_header("Content-Disposition", f'attachment; filename="{filename}"')
            elif filename.endswith(".png"):
                self.send_header("Content-Type", "image/png")
                self.send_header("Content-Disposition", f'inline; filename="{filename}"')
            elif filename.endswith(".jpg") or filename.endswith(".jpeg"):
                self.send_header("Content-Type", "image/jpeg")
                self.send_header("Content-Disposition", f'inline; filename="{filename}"')
        super().end_headers()

    def _stream_file(self, send_body: bool):
        path = self.translate_path(self.path)
        if not os.path.isfile(path):
            return None
        file_size = os.path.getsize(path)
        range_header = self.headers.get("Range")
        if range_header and range_header.startswith("bytes="):
            try:
                spec = range_header.replace("bytes=", "", 1).split(",")[0].strip()
                start_str, end_str = spec.split("-", 1)
                if start_str == "":
                    suffix = int(end_str)
                    start = max(0, file_size - suffix)
                    end = file_size - 1
                else:
                    start = int(start_str)
                    end = int(end_str) if end_str else file_size - 1
                if start < 0 or start >= file_size or end < start:
                    self.send_error(416, "Requested Range Not Satisfiable")
                    return True
                end = min(end, file_size - 1)
                length = end - start + 1
                self.send_response(206)
                self._send_download_headers(path)
                self.send_header("Content-Range", f"bytes {start}-{end}/{file_size}")
                self.send_header("Content-Length", str(length))
                self.send_header("Connection", "close")
                http.server.SimpleHTTPRequestHandler.end_headers(self)
                if send_body:
                    with open(path, "rb") as f:
                        f.seek(start)
                        remaining = length
                        while remaining > 0:
                            chunk = f.read(min(1048576, remaining))
                            if not chunk:
                                break
                            self.wfile.write(chunk)
                            remaining -= len(chunk)
                return True
            except ValueError:
                pass
        return None

    def do_HEAD(self):
        if self._stream_file(send_body=False) is True:
            return
        super().do_HEAD()

    def do_GET(self):
        if self._stream_file(send_body=True) is True:
            return
        super().do_GET()

class ThreadingHTTPServer(socketserver.ThreadingMixIn, http.server.HTTPServer):
    daemon_threads = True
    allow_reuse_address = True

if __name__ == "__main__":
    os.chdir(os.path.dirname(os.path.abspath(__file__)))
    print(f"Serving {DIRECTORY} on port {PORT} with ThreadingHTTPServer...")
    with ThreadingHTTPServer(("", PORT), CustomHTTPHandler) as httpd:
        httpd.serve_forever()
