#!/usr/bin/env python3
"""Tiny fake WebVirtCloud API for local UI testing (only the endpoints the app uses)."""
import json
import re
import sys
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

TOKEN = "testtoken"
LOG = "/tmp/wvc-mock.log"

VMS = {
    1: {
        "id": 1, "compute": 1, "name": "debian-web", "uuid": "11111111-2222-3333-4444-555555555555",
        "status": 1, "vcpu": 2, "memory": 2048, "arch": "x86_64", "machine": "pc-q35-8.2",
        "title": "Debian web server", "description": "nginx + postgres", "autostart": 1,
        "bootmenu": False, "console_type": "vnc", "console_port": "5900", "guest_agent_ready": True,
        "is_template": False, "tags": ["prod", "web"],
        "disks": [{"dev": "vda", "bus": "virtio", "format": "qcow2", "size": 42949672960, "used": 12884901888, "readonly": False}],
        "networks": [{"mac": "52:54:00:aa:bb:cc", "model": "virtio", "nic": "default", "state": "up",
                      "ipv4": "10.22.4.55", "ipv6": None}],
    },
    2: {
        "id": 2, "compute": 1, "name": "win11", "uuid": "aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee",
        "status": 5, "vcpu": 4, "memory": 8192, "arch": "x86_64", "machine": "pc-q35-8.2",
        "title": "Windows 11", "description": "", "autostart": 1, "bootmenu": True,
        "console_type": "vnc", "guest_agent_ready": None, "is_template": False, "tags": ["windows"],
        "disks": [{"dev": "vda", "bus": "virtio", "format": "qcow2", "size": 107374182400, "used": 42949672960, "readonly": False}],
        "networks": [{"mac": "52:54:00:11:22:33", "model": "virtio", "nic": "default", "state": "down",
                      "ipv4": None, "ipv6": None}],
    },
    3: {
        "id": 3, "compute": 2, "name": "test-vm", "uuid": "99999999-8888-7777-6666-555555555555",
        "status": 3, "vcpu": 1, "memory": 1024, "arch": "x86_64", "machine": "pc-i440fx-8.2",
        "title": "", "description": "", "autostart": 0, "bootmenu": False,
        "console_type": "vnc", "guest_agent_ready": False, "is_template": True, "tags": [],
        "disks": [], "networks": [],
    },
}

SUMMARY_KEYS = ["id", "compute", "name", "uuid", "is_template", "protected", "created", "drbd", "tags"]
NEXT_STATE = {"poweron": 1, "poweroff": 5, "forceoff": 5, "powercycle": 1, "suspend": 3, "resume": 1}


def log(line):
    with open(LOG, "a") as fh:
        fh.write(line + "\n")


class Handler(BaseHTTPRequestHandler):
    def log_message(self, fmt, *args):
        pass

    def reply(self, code, payload):
        body = json.dumps(payload).encode()
        self.send_response(code)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def authed(self):
        return self.headers.get("Authorization") == f"Token {TOKEN}"

    def do_GET(self):
        log(f"GET {self.path} auth={self.headers.get('Authorization')}")
        if not self.authed():
            return self.reply(401, {"detail": "Authentication credentials were not provided."})
        if self.path.startswith("/api/v1/instances/"):
            return self.reply(200, [
                {**{k: v[k] for k in SUMMARY_KEYS if k in v}, "protected": False,
                 "created": "2026-01-01T00:00:00Z", "drbd": "None"}
                for v in VMS.values()
            ])
        m = re.match(r"^/api/v1/computes/(\d+)/instances/(\d+)/$", self.path)
        if m:
            vm = VMS.get(int(m.group(2)))
            if vm and vm["compute"] == int(m.group(1)):
                return self.reply(200, vm)
            return self.reply(404, {"detail": "Not found."})
        return self.reply(404, {"detail": "Not found."})

    def do_POST(self):
        length = int(self.headers.get("Content-Length") or 0)
        self.rfile.read(length)
        log(f"POST {self.path} auth={self.headers.get('Authorization')}")
        if not self.authed():
            return self.reply(401, {"detail": "Authentication credentials were not provided."})
        m = re.match(r"^/api/v1/computes/(\d+)/instances/(\d+)/([a-z]+)/$", self.path)
        if not m:
            return self.reply(404, {"detail": "Not found."})
        action, vm = m.group(3), VMS.get(int(m.group(2)))
        if not vm or vm["compute"] != int(m.group(1)):
            return self.reply(404, {"detail": "Not found."})
        if action not in NEXT_STATE:
            return self.reply(404, {"detail": "Not found."})
        vm["status"] = NEXT_STATE[action]
        return self.reply(200, {"status": f"{action} command send", "messages": []})


if __name__ == "__main__":
    port = int(sys.argv[1]) if len(sys.argv) > 1 else 8787
    ThreadingHTTPServer(("127.0.0.1", port), Handler).serve_forever()
