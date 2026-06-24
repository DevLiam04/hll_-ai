$ErrorActionPreference = "Stop"

$TaskName = "HLL-AI-Deploy"

Unregister-ScheduledTask -TaskName $TaskName -Confirm:$false -ErrorAction SilentlyContinue
Write-Host "Scheduled task '$TaskName' removed if it existed."
