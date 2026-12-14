@echo off
setlocal
cd /d "%~dp0"
where pyinstaller >nul 2>&1
if errorlevel 1 (
    echo PyInstaller not found. Install it with: pip install pyinstaller
    exit /b 1
)
if not exist "..\..\applications" mkdir "..\..\applications"
pyinstaller --noconfirm --distpath "..\..\applications" --workpath "..\build_win" caster_pc_remote.spec
echo Built ..\..\applications\CasterPcRemote.exe
