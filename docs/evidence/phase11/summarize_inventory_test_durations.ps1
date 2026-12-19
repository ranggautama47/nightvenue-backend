param(
    [string]$Report = (Join-Path $PSScriptRoot 'inventory_test_report.xml')
)

[xml]$xml = Get-Content -LiteralPath $Report -Raw
$xml.testsuite.testcase | ForEach-Object {
    [pscustomobject]@{
        test_case = $_.name
        test_case_seconds = [double]$_.time
    }
} | Sort-Object test_case | Format-Table -AutoSize
