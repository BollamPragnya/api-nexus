param(
    [string]$PgBin = 'C:\Program Files\PostgreSQL\18\bin',
    [switch]$ServerOnly,
    [switch]$Incremental,
    [switch]$BrowserOnly
)
$ErrorActionPreference = 'Stop'
$root = (Resolve-Path "$PSScriptRoot/../..").Path
$parent = (Resolve-Path $env:TEMP).Path
$leaf = 'api-nexus-test-' + [guid]::NewGuid().ToString('N')
$work = (New-Item -ItemType Directory -Path (Join-Path $parent $leaf)).FullName
$cluster = Join-Path $work 'pg'
$started = $false
$oldUrl = $env:NEXUS_TEST_URL
$oldPassword = $env:NEXUS_TEST_PASSWORD
try {
    $listener = [Net.Sockets.TcpListener]::new([Net.IPAddress]::Loopback, 0)
    $listener.Start()
    $port = $listener.LocalEndpoint.Port
    $listener.Stop()
    $env:NEXUS_TEST_PASSWORD = [guid]::NewGuid().ToString('N')
    $env:NEXUS_TEST_URL = "jdbc:postgresql://127.0.0.1:$port/postgres"
    Set-Content -LiteralPath "$work/password" -Value $env:NEXUS_TEST_PASSWORD -Encoding Ascii
    & "$PgBin/initdb.exe" -D $cluster -U nexus_test -A scram-sha-256 "--pwfile=$work/password" -E UTF8 --locale=C
    if ($LASTEXITCODE) { throw 'initdb failed' }
    Remove-Item -LiteralPath "$work/password"
    & "$PgBin/pg_ctl.exe" -D $cluster -l "$work/server.log" -o "-h 127.0.0.1 -p $port" -w start
    if ($LASTEXITCODE) { throw 'PostgreSQL startup failed' }
    $started = $true
    if ($BrowserOnly) {
        Push-Location "$root/automation-tests"
        try {
            & npm.cmd test
            $result = $LASTEXITCODE
        } finally { Pop-Location }
    } else {
        Push-Location "$root/backend"
        try {
            $selection = @()
            if ($ServerOnly) { $selection = @('-pl','nexus-server','-am') }
            $goals = @('clean','verify')
            if ($Incremental) { $goals = @('verify') }
            & .\mvnw.cmd -B -ntp @selection @goals
            $result = $LASTEXITCODE
        } finally { Pop-Location }
    }
} finally {
    $env:NEXUS_TEST_URL = $oldUrl
    $env:NEXUS_TEST_PASSWORD = $oldPassword
    if ($started) {
        & "$PgBin/pg_ctl.exe" -D $cluster -m fast -w stop
        if ($LASTEXITCODE) { throw 'Failed to stop temporary cluster' }
    }
    if ((Resolve-Path -LiteralPath $work).Path -eq (Join-Path $parent $leaf) -and
        $leaf -match '^api-nexus-test-[0-9a-f]{32}$' -and !(Test-Path "$cluster/postmaster.pid")) {
        Remove-Item -LiteralPath $work -Force -Recurse
    }
}
exit $result
