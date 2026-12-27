@echo off
rem Starts DrugSafe-Link on this computer only. The first run installs what it needs inside this folder.
cd /d "%~dp0"
where node >nul 2>nul || (echo Please install Node 26 from https://nodejs.org and run this again. & pause & exit /b 1)
if not exist .venv\Scripts\python.exe (
  echo First run: setting up Python...
  where py >nul 2>nul && (py -3 -m venv .venv) || (python -m venv .venv)
)
if not exist .venv\Scripts\python.exe (echo Please install Python 3.14 from https://python.org and run this again. & pause & exit /b 1)
.venv\Scripts\python -c "import fastapi, sqlalchemy, alembic, nacl, uvicorn, psycopg" 2>nul || .venv\Scripts\python -m pip install -q --disable-pip-version-check -r server\requirements.txt || (echo Python packages could not be installed. Check the internet connection. & pause & exit /b 1)
if not exist web\dist\index.html (
  echo First run: building the app...
  pushd web
  call npm ci --no-fund --no-audit --loglevel=error || (popd & echo The app packages could not be installed. Check the internet connection. & pause & exit /b 1)
  call npm run build || (popd & echo The app could not be built. & pause & exit /b 1)
  popd
)
if not "%1"=="--no-browser" start "" /b cmd /c "ping -n 5 127.0.0.1 >nul & start http://localhost:8000"
echo.
echo App:   http://localhost:8000
echo Board: http://localhost:8000/board   (keys for the made-up shops: .keys\demo_keys.txt)
echo Close this window to stop.
.venv\Scripts\python -m server --demo
pause
