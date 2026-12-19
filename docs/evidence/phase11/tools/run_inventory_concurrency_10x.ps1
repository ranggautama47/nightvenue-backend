$ErrorActionPreference = 'Continue'
$repoRoot = (Resolve-Path (Join-Path $PSScriptRoot '..\..\..\..')).Path
$api = Join-Path $repoRoot 'api'
$settings = Join-Path $env:TEMP 'nightvenue-maven-settings.xml'
$maven = '<USER_HOME>\.m2\wrapper\dists\apache-maven-3.9.9-bin\apache-maven-3.9.9\bin\mvn.cmd'
$logs = Join-Path $PSScriptRoot 'inventory_concurrency_runs'
for ($run = 1; $run -le 10; $run++) {
    $name = 'run_{0:D2}.txt' -f $run
    Push-Location $api
    try {
        $output = & $maven -B -s $settings -Dtest=InventoryConcurrencyTests test 2>&1
        $code = $LASTEXITCODE
    } finally {
        Pop-Location
    }
    $output | Set-Content -Encoding utf8 (Join-Path $logs $name)
    $summary = @($output | Select-String '\[INFO\] Tests run: 5, Failures:|\[INFO\] BUILD (SUCCESS|FAILURE)|\[ERROR\]')
    "RUN {0:D2}; exit={1}; {2}" -f $run, $code, (($summary | ForEach-Object { $_.Line.Trim() }) -join ' | ')
}
