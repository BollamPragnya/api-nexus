param([switch]$CaptureDemo)
$ErrorActionPreference = 'Stop'
$root = (Resolve-Path "$PSScriptRoot/../..").Path
function Confirm-NexusCommand([string]$step) {
    if ($LASTEXITCODE -ne 0) { throw "$step failed ($LASTEXITCODE)" }
    Write-Output "Verified $step"
}
$oldCapture = $env:NEXUS_CAPTURE_DEMO
Push-Location $root
try {
    & mvn.cmd -B -ntp -f api-sandbox/pom.xml clean verify
    Confirm-NexusCommand 'sandbox'
    & java infra/scripts/VerifySandbox.java 8197
    Confirm-NexusCommand 'packaged sandbox'
    & powershell.exe -NoProfile -File infra/scripts/verify-postgres.ps1
    Confirm-NexusCommand 'backend'
    Set-Location "$root/frontend"
    & npm.cmd ci --no-audit --no-fund
    Confirm-NexusCommand 'frontend install'
    & npm.cmd run lint
    Confirm-NexusCommand 'frontend lint'
    & npm.cmd run build
    Confirm-NexusCommand 'frontend build'
    Set-Location "$root/automation-tests"
    & npm.cmd ci --no-audit --no-fund
    Confirm-NexusCommand 'automation install'
    & npm.cmd exec -- tsc --noEmit
    Confirm-NexusCommand 'automation types'
    Set-Location $root
    if ($CaptureDemo) { $env:NEXUS_CAPTURE_DEMO = 'yes' }
    & powershell.exe -NoProfile -File infra/scripts/verify-postgres.ps1 -BrowserOnly
    Confirm-NexusCommand 'browser'
} finally {
    $env:NEXUS_CAPTURE_DEMO = $oldCapture
    Pop-Location
}
