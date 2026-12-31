#!/usr/bin/env python3
"""Jarvis'i yerel olarak açar ve sayfaya sınırlı bilgisayar komutları sunar. Ek paket gerekmez."""
import ctypes, json, os, platform, secrets, shutil, subprocess, sys, threading, time, webbrowser
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

PORT = 8765
HOSTS = {f"localhost:{PORT}", f"127.0.0.1:{PORT}"}
TOKEN = secrets.token_urlsafe(32)
PAGE = Path(__file__).resolve().parent / "index.html"
OS = platform.system()

# Jarvis yalnızca bu listedeki uygulamaları açabilir. Kendi uygulamalarını buraya ekle.
APPS = {
    "Windows": {"Not Defteri": "notepad.exe", "Hesap Makinesi": "calc.exe", "Paint": "mspaint.exe", "Dosya Gezgini": "explorer.exe",
                "Görev Yöneticisi": "taskmgr.exe", "Ayarlar": "ms-settings:", "Chrome": "chrome.exe", "Edge": "msedge.exe", "Word": "winword.exe",
                "Excel": "excel.exe", "PowerPoint": "powerpnt.exe", "Spotify": "spotify:", "VS Code": "vscode:"},
    "Darwin": {"Notlar": "Notes", "Hesap Makinesi": "Calculator", "Finder": "Finder", "Safari": "Safari", "Chrome": "Google Chrome",
               "Müzik": "Music", "Spotify": "Spotify", "Takvim": "Calendar", "Terminal": "Terminal", "Ayarlar": "System Settings", "VS Code": "Visual Studio Code"},
    "Linux": {"Dosyalar": "nautilus", "Hesap Makinesi": "gnome-calculator", "Metin Düzenleyici": "gnome-text-editor", "Firefox": "firefox",
              "Chrome": "google-chrome", "Spotify": "spotify", "Terminal": "gnome-terminal", "VS Code": "code"},
}.get(OS, {})


def run(*cmd):
    try:
        subprocess.run(cmd, check=True, timeout=8, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    except FileNotFoundError:
        raise RuntimeError(f"Bu bilgisayarda {cmd[0]} yok.")
    except subprocess.SubprocessError:
        raise RuntimeError("Komut çalışmadı.")


def open_app(name):
    if name not in APPS:
        raise RuntimeError("Bu uygulama izin listesinde yok.")
    target = APPS[name]
    try:
        if OS == "Windows":
            os.startfile(target)
        elif OS == "Darwin":
            run("open", "-a", target)
        else:
            subprocess.Popen([target], start_new_session=True, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    except OSError:
        raise RuntimeError(f"{name} bu bilgisayarda bulunamadı.")
    return {"acildi": name}


def key(code):
    ctypes.windll.user32.keybd_event(code, 0, 1, 0)
    ctypes.windll.user32.keybd_event(code, 0, 3, 0)


def osa(script):
    return lambda: run("osascript", "-e", script)


def control(cmd):
    if OS == "Windows":
        table = {"ses_ac": lambda: [key(0xAF) for _ in range(5)], "ses_kis": lambda: [key(0xAE) for _ in range(5)], "sessiz": lambda: key(0xAD),
                 "oynat_duraklat": lambda: key(0xB3), "sonraki": lambda: key(0xB0), "onceki": lambda: key(0xB1),
                 "kilitle": lambda: ctypes.windll.user32.LockWorkStation()}
    elif OS == "Darwin":
        vol = "set volume output volume ((output volume of (get volume settings)) %s 10)"
        table = {"ses_ac": osa(vol % "+"), "ses_kis": osa(vol % "-"), "sessiz": osa("set volume output muted not (output muted of (get volume settings))"),
                 "oynat_duraklat": osa('tell application "Music" to playpause'), "sonraki": osa('tell application "Music" to next track'),
                 "onceki": osa('tell application "Music" to previous track'), "kilitle": lambda: run("pmset", "displaysleepnow")}
    else:
        sink = "@DEFAULT_SINK@"
        table = {"ses_ac": lambda: run("pactl", "set-sink-volume", sink, "+10%"), "ses_kis": lambda: run("pactl", "set-sink-volume", sink, "-10%"),
                 "sessiz": lambda: run("pactl", "set-sink-mute", sink, "toggle"), "oynat_duraklat": lambda: run("playerctl", "play-pause"),
                 "sonraki": lambda: run("playerctl", "next"), "onceki": lambda: run("playerctl", "previous"), "kilitle": lambda: run("loginctl", "lock-session")}
    if cmd not in table:
        raise RuntimeError("Bilinmeyen komut.")
    table[cmd]()
    return {"ok": True}


def cpu_times():
    """(boşta, toplam)"""
    if OS == "Windows":
        idle, kernel, user = (ctypes.c_ulonglong() for _ in range(3))
        ctypes.windll.kernel32.GetSystemTimes(ctypes.byref(idle), ctypes.byref(kernel), ctypes.byref(user))
        return idle.value, kernel.value + user.value
    v = [int(x) for x in Path("/proc/stat").read_text().split("\n", 1)[0].split()[1:9]]
    return v[3] + v[4], sum(v)


class MemStatus(ctypes.Structure):
    _fields_ = [("length", ctypes.c_uint32), ("load", ctypes.c_uint32)] + [(f"f{i}", ctypes.c_uint64) for i in range(7)]


class PowerStatus(ctypes.Structure):
    _fields_ = [("ac", ctypes.c_ubyte), ("flag", ctypes.c_ubyte), ("percent", ctypes.c_ubyte), ("saver", ctypes.c_ubyte), ("life", ctypes.c_uint32), ("full", ctypes.c_uint32)]


def stats():
    out = {"cpu": None, "ram": None, "battery": None}
    disk = shutil.disk_usage(Path.home())
    out["disk"] = round(disk.used / disk.total * 100)
    try:
        if OS == "Darwin":
            out["cpu"] = min(100, round(os.getloadavg()[0] / (os.cpu_count() or 1) * 100))
        else:
            idle0, total0 = cpu_times()
            time.sleep(0.2)
            idle1, total1 = cpu_times()
            out["cpu"] = round(100 * (1 - (idle1 - idle0) / max(1, total1 - total0)))
        if OS == "Windows":
            mem = MemStatus(length=ctypes.sizeof(MemStatus))
            ctypes.windll.kernel32.GlobalMemoryStatusEx(ctypes.byref(mem))
            out["ram"] = mem.load
            power = PowerStatus()
            ctypes.windll.kernel32.GetSystemPowerStatus(ctypes.byref(power))
            if power.percent <= 100:
                out["battery"] = power.percent
        elif OS == "Linux":
            info = {l.split(":")[0]: int(l.split()[1]) for l in Path("/proc/meminfo").read_text().splitlines()}
            out["ram"] = round(100 * (1 - info["MemAvailable"] / info["MemTotal"]))
            for cap in Path("/sys/class/power_supply").glob("BAT*/capacity"):
                out["battery"] = int(cap.read_text())
                break
    except (OSError, KeyError, ValueError):
        pass
    return out


class Handler(BaseHTTPRequestHandler):
    def reply(self, code, body, kind):
        self.send_response(code)
        self.send_header("Content-Type", kind)
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Cache-Control", "no-store")
        self.send_header("X-Frame-Options", "DENY")
        self.end_headers()
        self.wfile.write(body)

    def json(self, code, data):
        self.reply(code, json.dumps(data, ensure_ascii=False).encode(), "application/json; charset=utf-8")

    def do_GET(self):
        if self.headers.get("Host") not in HOSTS:
            return self.json(403, {"error": "İzin yok."})
        if self.path.split("?")[0] not in ("/", "/index.html"):
            return self.json(404, {"error": "Bulunamadı."})
        html = PAGE.read_text(encoding="utf-8").replace('name="jarvis-bridge" content=""', f'name="jarvis-bridge" content="{TOKEN}"', 1)
        self.reply(200, html.encode(), "text/html; charset=utf-8")

    def do_POST(self):
        origin = self.headers.get("Origin", "")
        if self.headers.get("Host") not in HOSTS or origin.removeprefix("http://") not in HOSTS \
                or not secrets.compare_digest(self.headers.get("X-Jarvis-Token", ""), TOKEN):
            return self.json(403, {"error": "İzin yok."})
        try:
            size = int(self.headers.get("Content-Length", 0))
            if size > 10000:
                raise ValueError
            body = json.loads(self.rfile.read(size) or b"{}")
            actions = {"/bridge/info": lambda: {"os": OS, "apps": list(APPS)}, "/bridge/stats": stats,
                       "/bridge/open": lambda: open_app(body.get("app")), "/bridge/control": lambda: control(body.get("cmd"))}
            if self.path not in actions:
                return self.json(404, {"error": "Bulunamadı."})
            self.json(200, actions[self.path]())
        except RuntimeError as e:
            self.json(422, {"error": str(e)})
        except (ValueError, AttributeError):
            self.json(400, {"error": "Geçersiz istek."})

    def log_message(self, *args):
        pass


if __name__ == "__main__":
    url = f"http://localhost:{PORT}"
    try:
        server = ThreadingHTTPServer(("127.0.0.1", PORT), Handler)
    except OSError:
        sys.exit(f"{PORT} numaralı kapı kullanımda. Jarvis zaten açık olabilir: {url}")
    print(f"Jarvis çalışıyor: {url}\nKapatmak için bu pencerede Ctrl+C'ye bas.")
    if "--no-browser" not in sys.argv:
        threading.Timer(0.6, webbrowser.open, [url]).start()
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        pass
