$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $MyInvocation.MyCommand.Path

Write-Host "Starting Vite dev server..." -ForegroundColor Cyan
$vite = Start-Process -FilePath "npm.cmd" `
    -ArgumentList "--prefix", (Join-Path $root "ui"), "run", "dev", "--", "--port", "5173", "--strictPort" `
    -PassThru -NoNewWindow

try {
    for ($i = 0; $i -lt 40; $i++) {
        try {
            $r = Invoke-WebRequest -Uri "http://localhost:5173/" -UseBasicParsing -TimeoutSec 2
            if ($r.StatusCode -ge 200) { break }
        } catch {
            Start-Sleep -Milliseconds 250
        }
    }

    $env:CHORUS_DEV_URL = "http://localhost:5173"
    $mpvSrc = Join-Path $root "target\debug\build\libmpv-2.dll"
    $mpvDst = Join-Path $root "target\debug\libmpv-2.dll"
    if ((Test-Path $mpvSrc) -and -not (Test-Path $mpvDst)) {
        Copy-Item $mpvSrc $mpvDst -Force
    }
    Write-Host "Launching chorus-desktop against $env:CHORUS_DEV_URL ..." -ForegroundColor Green
    cargo run -p chorus-desktop --manifest-path (Join-Path $root "Cargo.toml")
}
finally {
    if ($vite -and -not $vite.HasExited) {
        Write-Host "Stopping Vite dev server..." -ForegroundColor DarkGray
        Stop-Process -Id $vite.Id -Force -ErrorAction SilentlyContinue
    }
}
