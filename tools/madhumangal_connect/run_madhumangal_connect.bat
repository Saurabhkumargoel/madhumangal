@echo off
setlocal
set "SCRIPT_DIR=%~dp0"
set "TOOLS_DIR=%SCRIPT_DIR%.."
set "REPO_ROOT=%TOOLS_DIR%\.."
set "PYTHONPATH=%TOOLS_DIR%"

if exist "%REPO_ROOT%\.venv\Scripts\python.exe" (
    "%REPO_ROOT%\.venv\Scripts\python.exe" -m madhumangal_connect %*
    goto :done
)

where py >nul 2>nul
if %ERRORLEVEL%==0 (
    py -3 -m madhumangal_connect %*
    goto :done
)

where python >nul 2>nul
if %ERRORLEVEL%==0 (
    python -m madhumangal_connect %*
    goto :done
)

echo Python 3 was not found. Install Python 3.10+ and try again.
pause
exit /b 1

:done
if %ERRORLEVEL% neq 0 pause
exit /b %ERRORLEVEL%
