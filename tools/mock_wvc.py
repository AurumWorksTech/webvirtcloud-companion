#!/usr/bin/env python3
"""Tiny fake WebVirtCloud API for local UI testing (only the endpoints the app uses)."""
import datetime
import json
import re
import sys
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

TOKEN = "testtoken"
LOG = "/tmp/wvc-mock.log"


def now(offset_min=0):
    t = datetime.datetime.now(datetime.timezone.utc) - datetime.timedelta(minutes=offset_min)
    return t.isoformat()


JOBS = [
    {
        "id": "11111111-aaaa-bbbb-cccc-000000000001", "kind": "backup.create",
        "label": "Back up a VM", "username": "cameron", "resource": "instance:2",
        "resource_label": "win11", "state": "failed", "phase": "",
        "progress_done": None, "progress_total": None, "result": {},
        "error": "The target has no free space", "created_at": now(45),
        "started_at": now(44), "finished_at": now(40), "cancel_requested": False,
        "cancellable": False,
    },
    {
        "id": "22222222-aaaa-bbbb-cccc-000000000002", "kind": "instance.migrate",
        "label": "Migrate a VM", "username": "cameron", "resource": "instance:1",
        "resource_label": "debian-web", "state": "running", "phase": "Copying disks",
        "progress_done": 40, "progress_total": 100, "result": {}, "error": "",
        "created_at": now(2), "started_at": now(1), "finished_at": None,
        "cancel_requested": False, "cancellable": True,
    },
    {
        "id": "33333333-aaaa-bbbb-cccc-000000000003", "kind": "instance.create",
        "label": "Create a VM", "username": "cameron", "resource": "compute:1",
        "resource_label": "test-vm", "state": "succeeded", "phase": "",
        "progress_done": None, "progress_total": None, "result": {}, "error": "",
        "created_at": now(600), "started_at": now(599), "finished_at": now(590),
        "cancel_requested": False, "cancellable": False,
    },
]

BACKUPS = [
    {
        "uuid": "b0000001-aaaa-bbbb-cccc-000000000001", "target": "default", "instance": 2,
        "vm_uuid": "aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee", "vm_name": "win11",
        "compute_name": "kvm1", "created_at": now(50), "finished_at": None,
        "state": "failed", "consistency": "offline", "size": 0, "files": [],
        "operation": None, "verified_at": None,
        "damage": "The disk file is missing in the target.",
    },
    {
        "uuid": "b0000002-aaaa-bbbb-cccc-000000000002", "target": "backup", "instance": 1,
        "vm_uuid": "11111111-2222-3333-4444-555555555555", "vm_name": "debian-web",
        "compute_name": "kvm1", "created_at": now(300), "finished_at": now(295),
        "state": "ready", "consistency": "frozen", "size": 1073741824, "files": [],
        "operation": None, "verified_at": now(200), "damage": "",
    },
]

VMS = {
    1: {
        "id": 1, "compute": 1, "name": "debian-web", "uuid": "11111111-2222-3333-4444-555555555555",
        "status": 1, "vcpu": 2, "memory": 2048, "arch": "x86_64", "machine": "pc-q35-8.2",
        "title": "Debian web server", "description": "nginx + postgres", "autostart": 1,
        "bootmenu": False, "console_type": "vnc", "console_port": "5900", "guest_agent_ready": True,
        "is_template": False, "tags": ["prod", "web"], "state_reason": None,
        "disks": [{"dev": "vda", "bus": "virtio", "format": "qcow2", "size": 42949672960, "used": 12884901888, "readonly": False}],
        "networks": [{"mac": "52:54:00:aa:bb:cc", "model": "virtio", "nic": "default", "state": "up",
                      "ipv4": "10.22.4.55", "ipv6": None}],
    },
    2: {
        "id": 2, "compute": 1, "name": "win11", "uuid": "aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee",
        "status": 5, "vcpu": 4, "memory": 8192, "arch": "x86_64", "machine": "pc-q35-8.2",
        "title": "Windows 11", "description": "", "autostart": 1, "bootmenu": True,
        "console_type": "vnc", "guest_agent_ready": None, "is_template": False, "tags": ["windows"],
        "state_reason": None,
        "disks": [{"dev": "vda", "bus": "virtio", "format": "qcow2", "size": 107374182400, "used": 42949672960, "readonly": False}],
        "networks": [{"mac": "52:54:00:11:22:33", "model": "virtio", "nic": "default", "state": "down",
                      "ipv4": None, "ipv6": None}],
    },
    3: {
        "id": 3, "compute": 2, "name": "test-vm", "uuid": "99999999-8888-7777-6666-555555555555",
        "status": 3, "vcpu": 1, "memory": 1024, "arch": "x86_64", "machine": "pc-i440fx-8.2",
        "title": "", "description": "", "autostart": 0, "bootmenu": False,
        "console_type": "vnc", "guest_agent_ready": False, "is_template": True, "tags": [],
        "state_reason": {"state": 3, "reason": 1, "text": "Paused by a disk error"},
        "disks": [], "networks": [],
    },
}

SUMMARY_KEYS = ["id", "compute", "name", "uuid", "is_template", "protected", "created", "drbd", "tags"]
NEXT_STATE = {"poweron": 1, "poweroff": 5, "forceoff": 5, "powercycle": 1, "suspend": 3, "resume": 1}

COMPUTES = [
    {"id": 1, "name": "kvm1", "hostname": "10.22.4.3", "login": "cameron", "type": 2,
     "details": "x86_64 host", "migration_address": "10.22.4.3", "migration_tls": False, "tags": ["prod"]},
    {"id": 2, "name": "kvm2", "hostname": "10.22.4.4", "login": "cameron", "type": 2,
     "details": None, "migration_address": "", "migration_tls": True, "tags": []},
]

STORAGES = {
    1: [
        {"name": "default", "status": 1, "type": "dir", "size": 107374182400, "volumes": 2},
        {"name": "isos", "status": 0, "type": "dir", "size": 0, "volumes": None},
        {"name": "backup", "status": 1, "type": "nfs", "size": 2199023255552, "volumes": 12},
    ],
    2: [],
}

STORAGE_DETAILS = {
    "default": {"state": 1, "size": 107374182400, "free": 64424509440, "status": "Running",
                "path": "/var/lib/libvirt/images", "type": "dir", "autostart": True,
                "volumes": [
                    {"name": "debian-web.qcow2", "size": 42949672960, "allocation": 12884901888,
                     "type": "qcow2", "path": "/var/lib/libvirt/images/debian-web.qcow2"},
                    {"name": "win11.qcow2", "size": 107374182400, "allocation": 42949672960,
                     "type": "qcow2", "path": "/var/lib/libvirt/images/win11.qcow2"},
                ]},
    "isos": {"state": 0, "size": 0, "free": 0, "status": "Inactive", "path": "/var/lib/libvirt/iso",
             "type": "dir", "autostart": False, "volumes": None},
    "backup": {"state": 1, "size": 2199023255552, "free": 1319413953331, "status": "Running",
               "path": "nfs:/backup", "type": "nfs", "autostart": True, "volumes": []},
}

NETWORKS = {
    1: [{"name": "default", "status": "True", "device": "virbr0", "forward": "nat"},
        {"name": "lan", "status": "False", "device": "br0", "forward": None}],
    2: [],
}

INTERFACES = {
    1: [{"name": "lo", "type": "loopback", "state": "unknown", "mac": "00:00:00:00:00:00"},
        {"name": "eth0", "type": "ethernet", "state": "up", "mac": "aa:bb:cc:dd:ee:ff"}],
    2: [],
}

LOGIN_HTML = b"""<!doctype html><html><head><meta name="viewport" content="width=device-width, initial-scale=1">
<title>WebVirtCloud - Sign in</title><style>body{background:#1a1b26;color:#c0caf5;font-family:sans-serif;padding:24px}
input,button{font-size:16px;padding:10px;margin:6px 0;width:100%}form{max-width:360px;margin:8vh auto}</style></head>
<body><form method="post" action="/accounts/login/">
<h2>Mock WebVirtCloud sign in</h2>
<input type="hidden" name="next" value="{next}">
<input name="username" placeholder="username">
<input name="password" type="password" placeholder="password">
<button type="submit">Sign in</button></form></body></html>"""

CONSOLE_HTML = b"""<!doctype html><html><head><meta name="viewport" content="width=device-width, initial-scale=1">
<title>Mock console</title><style>
body{margin:0;background:#000;color:#9ece6a;font-family:monospace;display:flex;align-items:center;justify-content:center;height:100vh}
pre{font-size:14px;line-height:1.35}</style></head><body>
<pre id="c">booting mock guest...
mock webvirtcloud console page
loaded inside the app WebView</pre>
<script>setTimeout(()=>{document.getElementById('c').textContent+="\\n\\n[connected] mock VNC session OK";},600);</script>
</body></html>"""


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
        if self.path.startswith("/accounts/login"):
            from urllib.parse import urlparse, parse_qs
            q = parse_qs(urlparse(self.path).query)
            nxt = (q.get("next") or [""])[0]
            body = LOGIN_HTML.replace(b"{next}", nxt.encode())
            self.send_response(200)
            self.send_header("Content-Type", "text/html; charset=utf-8")
            self.send_header("Content-Length", str(len(body)))
            self.end_headers()
            self.wfile.write(body)
            return
        if self.path.startswith("/console/"):
            if "sessionid=ok" not in (self.headers.get("Cookie") or ""):
                from urllib.parse import urlparse
                self.send_response(302)
                self.send_header("Location", "/accounts/login/?next=" + urlparse(self.path).path)
                self.end_headers()
                return
            self.send_response(200)
            self.send_header("Content-Type", "text/html; charset=utf-8")
            self.send_header("Content-Length", str(len(CONSOLE_HTML)))
            self.end_headers()
            self.wfile.write(CONSOLE_HTML)
            return
        if not self.authed():
            return self.reply(401, {"detail": "Authentication credentials were not provided."})
        if self.path.startswith("/api/v1/computes/"):
            seg = [s for s in self.path.split("?")[0].split("/") if s]
            # /api/v1/computes/
            if seg == ["api", "v1", "computes"]:
                return self.reply(200, COMPUTES)
            # /api/v1/computes/<id>/<sub>/...
            if len(seg) >= 5:
                cid = int(seg[3])
                sub = seg[4]
                if len(seg) == 5:
                    if sub == "storages":
                        return self.reply(200, STORAGES.get(cid, []))
                    if sub == "networks":
                        return self.reply(200, NETWORKS.get(cid, []))
                    if sub == "interfaces":
                        return self.reply(200, INTERFACES.get(cid, []))
                if len(seg) == 6 and sub == "storages":
                    pool = seg[5]
                    if pool in STORAGE_DETAILS:
                        return self.reply(200, STORAGE_DETAILS[pool])
                    return self.reply(404, {"detail": "Not found."})
            return self.reply(404, {"detail": "Not found."})
        if self.path.startswith("/api/v1/instances/"):
            return self.reply(200, [
                {**{k: v[k] for k in SUMMARY_KEYS if k in v}, "protected": False,
                 "created": "2026-01-01T00:00:00Z", "drbd": "None"}
                for v in VMS.values()
            ])
        if self.path.startswith("/api/v1/operations/"):
            return self.reply(200, {"count": len(JOBS), "next": None, "previous": None, "results": JOBS})
        if self.path.startswith("/api/v1/backups/"):
            return self.reply(200, BACKUPS)
        m = re.match(r"^/api/v1/computes/(\d+)/instances/(\d+)/$", self.path)
        if m:
            vm = VMS.get(int(m.group(2)))
            if vm and vm["compute"] == int(m.group(1)):
                return self.reply(200, vm)
            return self.reply(404, {"detail": "Not found."})
        return self.reply(404, {"detail": "Not found."})

    def do_POST(self):
        length = int(self.headers.get("Content-Length") or 0)
        raw = self.rfile.read(length)
        log(f"POST {self.path} auth={self.headers.get('Authorization')}")
        if self.path.startswith("/accounts/login"):
            from urllib.parse import parse_qs
            form = parse_qs(raw.decode(errors="replace"))
            nxt = (form.get("next") or ["/"])[0] or "/"
            self.send_response(302)
            self.send_header("Set-Cookie", "sessionid=ok; Path=/; SameSite=Lax")
            self.send_header("Location", nxt)
            self.end_headers()
            return
        if not self.authed():
            return self.reply(401, {"detail": "Authentication credentials were not provided."})
        m = re.match(r"^/api/v1/operations/([0-9a-f-]+)/cancel/$", self.path)
        if m:
            job = next((j for j in JOBS if j["id"] == m.group(1)), None)
            if job is None:
                return self.reply(404, {"detail": "Not found."})
            job["state"] = "cancelling"
            job["cancellable"] = False
            return self.reply(200, job)
        m = re.match(r"^/api/v1/computes/(\d+)/instances/(\d+)/([a-z]+)/$", self.path)
        if not m:
            return self.reply(404, {"detail": "Not found."})
        action, vm = m.group(3), VMS.get(int(m.group(2)))
        if not vm or vm["compute"] != int(m.group(1)):
            return self.reply(404, {"detail": "Not found."})
        if action not in NEXT_STATE:
            return self.reply(404, {"detail": "Not found."})
        vm["status"] = NEXT_STATE[action]
        vm["state_reason"] = None
        return self.reply(200, {"status": f"{action} command send", "messages": []})


if __name__ == "__main__":
    port = int(sys.argv[1]) if len(sys.argv) > 1 else 8787
    ThreadingHTTPServer(("127.0.0.1", port), Handler).serve_forever()
