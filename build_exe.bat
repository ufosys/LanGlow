@echo off
cd /d "%~dp0"
python -m PyInstaller --noconsole --onefile --name LanGlow --add-data "web;web" --hidden-import webview.platforms.edgechromium --hidden-import pystray._win32 --collect-data webview desktop.py
exit /b %errorlevel%
