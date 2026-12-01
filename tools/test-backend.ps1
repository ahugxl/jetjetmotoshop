param(
    [switch]$UnitOnly,
    [string]$EnvFile = '.env.test',
    [string]$CleanupManifest,
    [string]$TestFilter
)
$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot
$backendPath = Join-Path $projectRoot 'backend'
$logDirectory = Join-Path $projectRoot '.cache/test-runs'
New-Item -ItemType Directory -Force -Path $logDirectory | Out-Null
$logPath = Join-Path $logDirectory ((Get-Date -Format 'yyyyMMdd-HHmmss') + '-backend.log')
$keys = @('TEST_DB_URL','TEST_DB_USERNAME','TEST_DB_PASSWORD','TEST_MONGODB_URI',
    'DB_URL','DB_USERNAME','DB_PASSWORD','FLYWAY_DB_URL','FLYWAY_DB_USERNAME','FLYWAY_DB_PASSWORD',
    'MONGODB_URI','MOTOSHOP_APP_MONGODB_URI','SPRING_CONFIG_IMPORT','SPRING_PROFILES_ACTIVE','VECTOR_ENABLED',
    'SEED_DEMO_USERS','SEED_DEMO_TRACKING','TEMP','TMP','JAVA_TOOL_OPTIONS')
$saved = @{}
foreach ($key in $keys) { $saved[$key] = [Environment]::GetEnvironmentVariable($key, 'Process') }
$exit = 1
try {
    $javaTempPath = Join-Path $projectRoot '.cache/java-temp'
    New-Item -ItemType Directory -Force -Path $javaTempPath | Out-Null
    [Environment]::SetEnvironmentVariable('TEMP', $javaTempPath, 'Process')
    [Environment]::SetEnvironmentVariable('TMP', $javaTempPath, 'Process')
    $javaOptions = [Environment]::GetEnvironmentVariable('JAVA_TOOL_OPTIONS', 'Process')
    $javaTempOption = "-Djava.io.tmpdir=$javaTempPath"
    if ($javaOptions -notmatch [regex]::Escape($javaTempOption)) {
        $javaOptions = (@($javaOptions, $javaTempOption) | Where-Object { $_ }) -join ' '
    }
    [Environment]::SetEnvironmentVariable('JAVA_TOOL_OPTIONS', $javaOptions, 'Process')
    if ($UnitOnly) {
        foreach ($key in $keys | Where-Object { $_ -like 'TEST_*' }) { [Environment]::SetEnvironmentVariable($key, $null, 'Process') }
    } else {
        $envPath = if ([IO.Path]::IsPathRooted($EnvFile)) { $EnvFile } else { Join-Path $projectRoot $EnvFile }
        if (Test-Path -LiteralPath $envPath) {
            foreach ($line in Get-Content -LiteralPath $envPath) {
                if ($line -match '^\s*(TEST_DB_URL|TEST_DB_USERNAME|TEST_DB_PASSWORD|TEST_MONGODB_URI)\s*=(.*)$') {
                    $value = $Matches[2].Trim()
                    if (($value.StartsWith('"') -and $value.EndsWith('"')) -or ($value.StartsWith("'") -and $value.EndsWith("'"))) {
                        $value = $value.Substring(1, $value.Length - 2)
                    }
                    [Environment]::SetEnvironmentVariable($Matches[1], $value, 'Process')
                }
            }
        }
        foreach ($key in $keys | Where-Object { $_ -like 'TEST_*' }) {
            if (-not [Environment]::GetEnvironmentVariable($key, 'Process')) { throw "Missing $key; no fallback to application .env" }
        }
        # Keep every Spring datasource fallback pinned to the explicitly supplied test target.
        # This prevents inherited application .env/system variables from sending tests to cloud DBs.
        [Environment]::SetEnvironmentVariable('DB_URL', $env:TEST_DB_URL, 'Process')
        [Environment]::SetEnvironmentVariable('DB_USERNAME', $env:TEST_DB_USERNAME, 'Process')
        [Environment]::SetEnvironmentVariable('DB_PASSWORD', $env:TEST_DB_PASSWORD, 'Process')
        [Environment]::SetEnvironmentVariable('FLYWAY_DB_URL', $env:TEST_DB_URL, 'Process')
        [Environment]::SetEnvironmentVariable('FLYWAY_DB_USERNAME', $env:TEST_DB_USERNAME, 'Process')
        [Environment]::SetEnvironmentVariable('FLYWAY_DB_PASSWORD', $env:TEST_DB_PASSWORD, 'Process')
        $appMongo = [Environment]::GetEnvironmentVariable('MONGODB_URI', 'Process')
        $savedAppMongo = [Environment]::GetEnvironmentVariable('MOTOSHOP_APP_MONGODB_URI', 'Process')
        if (-not $savedAppMongo -and $appMongo -and $appMongo -ne $env:TEST_MONGODB_URI) {
            [Environment]::SetEnvironmentVariable('MOTOSHOP_APP_MONGODB_URI', $appMongo, 'Process')
        }
        [Environment]::SetEnvironmentVariable('MONGODB_URI', $env:TEST_MONGODB_URI, 'Process')
    }
    $env:SPRING_CONFIG_IMPORT = ''
    # Integration classes declare @ActiveProfiles("dev"); do not contaminate
    # profile-isolation unit tests with a process-wide active profile.
    $env:SPRING_PROFILES_ACTIVE = ''
    $env:VECTOR_ENABLED = 'false'
    $env:SEED_DEMO_USERS = 'false'
    $env:SEED_DEMO_TRACKING = 'false'
    $arguments = @('-q', '-Dmaven.repo.local=../.cache/maven-repository')
    if ($CleanupManifest) {
        if ($UnitOnly) { throw 'Cleanup requires explicit TEST_* cloud settings' }
        $manifestPath = (Resolve-Path -LiteralPath $CleanupManifest).Path
        $arguments += @('test', '-Dtest=ManifestCleanupTest', "-Dtest.cleanup.manifest=$manifestPath")
    } elseif ($TestFilter) {
        $arguments += @("-Dtest=$TestFilter", 'clean', 'test')
    } else {
        $arguments += @('clean', 'test')
    }
    Push-Location $backendPath
    try {
        & .\mvnw.cmd @arguments *> $logPath
        $exit = $LASTEXITCODE
    } finally { Pop-Location }
    $total = 0; $skipped = 0; $failures = 0; $errors = 0
    foreach ($file in Get-ChildItem (Join-Path $backendPath 'target/surefire-reports/TEST-*.xml') -ErrorAction SilentlyContinue) {
        if ($CleanupManifest -and $file.Name -notlike '*ManifestCleanupTest*') { continue }
        [xml]$report = Get-Content -LiteralPath $file.FullName -Raw
        $total += [int]$report.testsuite.tests
        $skipped += [int]$report.testsuite.skipped
        $failures += [int]$report.testsuite.failures
        $errors += [int]$report.testsuite.errors
    }
    $summary = [ordered]@{ exitCode=$exit; discovered=$total; executed=($total-$skipped); skipped=$skipped; failures=$failures; errors=$errors; log=$logPath }
    $summary | ConvertTo-Json | Set-Content ($logPath + '.summary.json')
    $summary | ConvertTo-Json
    if ($UnitOnly) { Select-String -LiteralPath $logPath -Pattern 'Cloud integration skipped' | ForEach-Object { $_.Line } }
} finally {
    foreach ($key in $keys) { [Environment]::SetEnvironmentVariable($key, $saved[$key], 'Process') }
}
exit $exit
