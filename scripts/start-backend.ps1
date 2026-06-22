$ErrorActionPreference = "Stop"

$AppRoot = "D:\temp\HLL-ai"
$JavaHome = "C:\Program Files\Java\jdk-23"
$JavaExe = Join-Path $JavaHome "bin\java.exe"
$JarPath = Join-Path $AppRoot "target\HLL-ai-0.0.1-SNAPSHOT.jar"
$OutLog = Join-Path $AppRoot "spring-boot-8080.out.log"
$ErrLog = Join-Path $AppRoot "spring-boot-8080.err.log"
$PidFile = Join-Path $AppRoot "spring-boot-8080.pid"
$Port = 8080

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

function Get-TrackedProcess {
    if (-not (Test-Path -LiteralPath $PidFile)) {
        return $null
    }

    $pidValue = Get-Content -Raw -LiteralPath $PidFile
    if ([string]::IsNullOrWhiteSpace($pidValue)) {
        return $null
    }

    return Get-Process -Id ([int]$pidValue.Trim()) -ErrorAction SilentlyContinue
}

if (-not (Test-Path -LiteralPath $JavaExe)) {
    throw "Java executable not found: $JavaExe"
}

if (-not (Test-Path -LiteralPath $JarPath)) {
    throw "Jar file not found: $JarPath"
}

$tracked = Get-TrackedProcess
if ($null -ne $tracked) {
    Write-Host "Backend already running with tracked PID $($tracked.Id)."
    exit 0
}

$portPid = Get-PortProcessId -PortNumber $Port
if ($null -ne $portPid) {
    $portProcess = Get-Process -Id $portPid -ErrorAction SilentlyContinue
    $owner = if ($null -ne $portProcess) { "$($portProcess.ProcessName) (PID $portPid)" } else { "PID $portPid" }
    throw "Port $Port is already in use by $owner. Stop that process or run scripts\\stop-backend.ps1 first."
}

if (Test-Path -LiteralPath $OutLog) {
    Remove-Item -LiteralPath $OutLog -Force
}
if (Test-Path -LiteralPath $ErrLog) {
    Remove-Item -LiteralPath $ErrLog -Force
}

$process = Start-Process -FilePath $JavaExe `
    -ArgumentList "-jar", $JarPath `
    -WorkingDirectory $AppRoot `
    -RedirectStandardOutput $OutLog `
    -RedirectStandardError $ErrLog `
    -WindowStyle Hidden `
    -PassThru

$process.Id | Set-Content -LiteralPath $PidFile -Encoding ascii

for ($i = 0; $i -lt 20; $i++) {
    Start-Sleep -Milliseconds 750
    $running = Get-Process -Id $process.Id -ErrorAction SilentlyContinue
    if ($null -eq $running) {
        Remove-Item -LiteralPath $PidFile -Force -ErrorAction SilentlyContinue
        $errTail = if (Test-Path -LiteralPath $ErrLog) { (Get-Content -Tail 40 -LiteralPath $ErrLog) -join "`n" } else { "" }
        throw "Backend exited unexpectedly.`n$errTail"
    }

    $listeningPid = Get-PortProcessId -PortNumber $Port
    if ($listeningPid -eq $process.Id) {
        Write-Host "Backend started on port $Port with PID $($process.Id)."
        exit 0
    }
}

throw "Backend process started (PID $($process.Id)) but did not begin listening on port $Port in time."
