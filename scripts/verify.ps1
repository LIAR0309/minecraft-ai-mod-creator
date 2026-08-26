$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
Push-Location (Join-Path $root 'ai-server')
try {
    & .\.venv\Scripts\python.exe -m pytest
    & .\.venv\Scripts\python.exe -m ruff check .
    & .\.venv\Scripts\python.exe -m mypy src
    & .\.venv\Scripts\python.exe scripts\export_schemas.py
} finally { Pop-Location }
Push-Location (Join-Path $root 'minecraft-mod')
try { & .\gradlew.bat build } finally { Pop-Location }
