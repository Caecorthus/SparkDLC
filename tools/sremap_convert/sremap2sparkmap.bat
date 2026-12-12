@echo off
rem sremap2sparkmap drag-and-drop entry point.
rem Drop one or more .sremap files (or a folder containing them) onto this file,
rem or run it from a terminal:  sremap2sparkmap.bat file1.sremap [folder ...]
rem Outputs are written next to each input file; existing outputs are never overwritten.
setlocal
set "SCRIPT_DIR=%~dp0"
where py >nul 2>nul
if %errorlevel%==0 (
    set "PY=py -3"
) else (
    set "PY=python"
)
if "%~1"=="" (
    echo Usage: drag .sremap files or a folder onto this script.
    echo        sremap2sparkmap.bat input.sremap [more ...]
    pause
    exit /b 2
)
%PY% "%SCRIPT_DIR%sremap2sparkmap.py" convert %*
set "RC=%errorlevel%"
echo.
if not "%RC%"=="0" echo Some inputs failed - scroll up for the exact reasons.
pause
exit /b %RC%
