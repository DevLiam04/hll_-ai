$ErrorActionPreference = "Stop"

$NginxRoot = "D:\spring-ai-nginx\spring-ai-nginx"
$NginxExe = Join-Path $NginxRoot "nginx.exe"

if (-not (Test-Path -LiteralPath $NginxExe)) {
    throw "Nginx executable not found: $NginxExe"
}

Push-Location $NginxRoot
try {
    & $NginxExe -s stop
    Write-Host "Frontend stop signal sent."
} finally {
    Pop-Location
}
