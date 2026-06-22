$ErrorActionPreference = "Stop"

$NginxRoot = "D:\spring-ai-nginx\spring-ai-nginx"
$NginxExe = Join-Path $NginxRoot "nginx.exe"
$Port = 5173

function Get-PortProcessId {
    param([int]$PortNumber)

    $connection = Get-NetTCPConnection -State Listen -LocalPort $PortNumber -ErrorAction SilentlyContinue |
        Select-Object -First 1
    if ($null -ne $connection) {
        return [int]$connection.OwningProcess
    }

    $line = netstat -ano | Select-String ":$PortNumber\s+.*LISTENING\s+(\d+)$" | Select-Object -First 1
    if ($null -ne $line) {
        return [int]$line.Matches[0].Groups[1].Value
    }

    return $null
}

if (-not (Test-Path -LiteralPath $NginxExe)) {
    throw "Nginx executable not found: $NginxExe"
}

$portPid = Get-PortProcessId -PortNumber $Port
if ($null -ne $portPid) {
    $portProcess = Get-Process -Id $portPid -ErrorAction SilentlyContinue
    if ($null -ne $portProcess -and $portProcess.ProcessName -ieq "nginx") {
        Write-Host "Frontend already running with nginx PID $portPid."
        exit 0
    }
    throw "Port $Port is already in use by PID $portPid."
}

Push-Location $NginxRoot
try {
    & $NginxExe
} finally {
    Pop-Location
}

for ($i = 0; $i -lt 20; $i++) {
    Start-Sleep -Milliseconds 500
    $listeningPid = Get-PortProcessId -PortNumber $Port
    if ($null -ne $listeningPid) {
        Write-Host "Frontend started on port $Port with PID $listeningPid."
        exit 0
    }
}

throw "Frontend did not begin listening on port $Port in time."
