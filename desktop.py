import ctypes
from ctypes import wintypes
import socket
import threading
import time
from concurrent.futures import ThreadPoolExecutor
from functools import partial

import pystray
import uvicorn
import webview
from PIL import Image, ImageDraw

import server
from bulb_controller import BulbError, toggle


def tray_image():
    image = Image.new("RGBA", (64, 64))
    draw = ImageDraw.Draw(image)
    draw.rounded_rectangle((0, 0, 63, 63), radius=16, fill="#211b36")
    draw.ellipse((13, 5, 51, 43), fill="#c6afff")
    draw.rounded_rectangle((22, 34, 42, 46), radius=3, fill="#c6afff")
    draw.line((23, 51, 41, 51), fill="white", width=4)
    draw.line((28, 57, 36, 57), fill="white", width=3)
    return image


def alert(message):
    ctypes.windll.user32.MessageBoxW(None, message, "LanGlow", 0x10)


def main():
    # Creating the named object is atomic even for simultaneous launches.
    kernel = ctypes.WinDLL("kernel32", use_last_error=True)
    kernel.CreateMutexW.argtypes = (ctypes.c_void_p, wintypes.BOOL, wintypes.LPCWSTR)
    kernel.CreateMutexW.restype = wintypes.HANDLE
    kernel.CloseHandle.argtypes = (wintypes.HANDLE,)
    kernel.CloseHandle.restype = wintypes.BOOL
    ctypes.set_last_error(0)
    handle = kernel.CreateMutexW(None, False, r"Local\LanGlow-8765")
    if not handle:
        alert("Could not check for another running copy of LanGlow.")
        return
    try:
        if ctypes.get_last_error() == 183:  # ERROR_ALREADY_EXISTS
            alert("LanGlow is already running. Open it from the system tray.")
            return
        run_desktop()
    finally:
        kernel.CloseHandle(handle)


def run_desktop():
    config = uvicorn.Config(server.app, host="0.0.0.0", port=8765,
                            log_config=None, access_log=False, loop="asyncio",
                            http="h11", ws="none", lifespan="on")
    service = uvicorn.Server(config)
    worker = threading.Thread(target=service.run, daemon=True)
    worker.start()
    for _ in range(100):
        if not worker.is_alive():
            break
        if service.started:
            try:
                with socket.create_connection(("127.0.0.1", 8765), timeout=.2):
                    break
            except OSError:
                pass
        time.sleep(.05)
    if not service.started or not worker.is_alive():
        service.should_exit = True
        alert("Could not start LanGlow. Check whether port 8765 is already in use.")
        return

    window = webview.create_window("LanGlow", "http://127.0.0.1:8765",
                                   width=420, height=740, min_size=(320, 480),
                                   resizable=True, background_color="#0b0d12")
    quitting = threading.Event()
    commands = ThreadPoolExecutor(max_workers=1)

    def run(action):
        try:
            action()
        except BulbError as exc:
            icon.notify(str(exc), "LanGlow")

    def submit(action):
        def click(icon, item):
            commands.submit(run, action)
        return click

    def menu_items():
        try:
            return [pystray.MenuItem(p["name"], submit(partial(server.apply_mood, p)))
                    for p in server.presets()]
        except BulbError:
            return [pystray.MenuItem("Check presets.json", None, enabled=False)]

    def closing():
        if not quitting.is_set():
            window.hide()
            return False

    def quit_app(icon, item):
        quitting.set()
        service.should_exit = True
        window.destroy()

    icon = pystray.Icon("LanGlow", tray_image(), "LanGlow", pystray.Menu(
        pystray.MenuItem("Open", lambda: window.show(), default=True),
        pystray.MenuItem("Toggle Light", submit(toggle)),
        pystray.MenuItem("Presets", pystray.Menu(menu_items)),
        pystray.Menu.SEPARATOR,
        pystray.MenuItem("Quit", quit_app)))
    window.events.closing += closing
    server.on_presets_changed = icon.update_menu
    try:
        webview.start(icon.run, private_mode=False)
    finally:
        service.should_exit = True
        icon.stop()
        commands.shutdown(wait=True, cancel_futures=True)
        worker.join(timeout=5)


if __name__ == "__main__":
    main()
