$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
Push-Location (Join-Path $root 'ai-server')
try {
    $python = '.\.venv\Scripts\python.exe'
    if (-not (Test-Path $python)) {
        throw 'Create ai-server/.venv before building the sidecar.'
    }
    & $python -m pip --version *> $null
    if ($LASTEXITCODE -ne 0) {
        & $python -m ensurepip --upgrade
        if ($LASTEXITCODE -ne 0) { throw 'Could not bootstrap pip in ai-server/.venv.' }
    }
    & $python -m pip install -e '.[bundle]'
    if ($LASTEXITCODE -ne 0) { throw 'Could not install sidecar bundle dependencies.' }
    & $python -m PyInstaller --noconfirm --clean --onefile --name ai-server `
        --paths src `
        --collect-all uvicorn --collect-all pydantic --collect-all openai `
        scripts\sidecar_entry.py
    if ($LASTEXITCODE -ne 0) { throw 'PyInstaller sidecar build failed.' }
} finally { Pop-Location }
