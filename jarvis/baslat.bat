@echo off
chcp 65001 >nul
title Jarvis
cd /d "%~dp0"
py -3 --version >nul 2>&1
if not errorlevel 1 (
  py -3 jarvis.py
  pause
  exit /b
)
python --version >nul 2>&1
if not errorlevel 1 (
  python jarvis.py
  pause
  exit /b
)
echo Python bulunamadi. Jarvis bilgisayar komutlari olmadan aciliyor.
start "" "%~dp0index.html"
pause
