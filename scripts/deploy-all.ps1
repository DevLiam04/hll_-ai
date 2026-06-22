$ErrorActionPreference = "Stop"

$AppRoot = "D:\temp\HLL-ai"
$PowerShellExe = "$env:SystemRoot\System32\WindowsPowerShell\v1.0\powershell.exe"

function Invoke-ManagedScript {
    param([string]$RelativePath)

    $scriptPath = Join-Path $AppRoot $RelativePath
    & $PowerShellExe -NoProfile -ExecutionPolicy Bypass -File $scriptPath
    if ($LASTEXITCODE -ne 0) {
        throw "Script failed: $scriptPath"
    }
}

Invoke-ManagedScript -RelativePath "scripts\stop-backend.ps1"
Invoke-ManagedScript -RelativePath "scripts\start-backend.ps1"
Invoke-ManagedScript -RelativePath "scripts\start-frontend.ps1"

Write-Host "Deployment commands completed."
