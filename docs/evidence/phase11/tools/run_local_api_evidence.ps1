param(
    [string]$OutputDir = (Join-Path $PSScriptRoot ("api_evidence_run_{0}" -f (Get-Date -Format 'yyyyMMdd_HHmmss')))
)

$ErrorActionPreference = 'Continue'
$PSNativeCommandUseErrorActionPreference = $false
$repoRoot = (Resolve-Path (Join-Path $PSScriptRoot '..\..\..\..')).Path
$tools = $PSScriptRoot
$out = if ([IO.Path]::IsPathRooted($OutputDir)) {
    [IO.Path]::GetFullPath($OutputDir)
} else {
    [IO.Path]::GetFullPath((Join-Path $tools $OutputDir))
}
$snapshotFile = Join-Path $out 'webhook_duplicate_snapshots.json'
if (Test-Path -LiteralPath $out) {
    $existingOutput = Get-ChildItem -LiteralPath $out -Force | Select-Object -First 1
    if ($null -ne $existingOutput) {
        throw "Refusing to overwrite existing API evidence output in $out. Move or archive prior outputs before running."
    }
}
New-Item -ItemType Directory -Path $out -Force | Out-Null
$project = 'nightvenue-phase11-evidence-' + [guid]::NewGuid().ToString('N').Substring(0, 8)
$tempEnv = Join-Path $env:TEMP 'nightvenue-phase11-evidence.env'
$tempCompose = Join-Path $env:TEMP 'nightvenue-phase11-compose.yml'
$callbackToken = [guid]::NewGuid().ToString('N')
$dbPassword = [guid]::NewGuid().ToString('N')
$jwtBytes = New-Object byte[] 48
$random = [Security.Cryptography.RandomNumberGenerator]::Create()
$random.GetBytes($jwtBytes)
$random.Dispose()
$jwt = [Convert]::ToBase64String($jwtBytes)
$mlToken = [guid]::NewGuid().ToString('N')
@"
SPRING_PROFILES_ACTIVE=dev
SPRING_DATASOURCE_URL=jdbc:postgresql://postgres:5432/nightvenue
SPRING_DATASOURCE_USERNAME=nightvenue
SPRING_DATASOURCE_PASSWORD=$dbPassword
REDIS_URL=redis://redis:6379
ML_SERVICE_URL=http://ml-service:8000
ML_INTERNAL_TOKEN=$mlToken
JWT_SECRET=$jwt
AUTH_COOKIE_SECURE=false
NIGHTVENUE_SEED_ENABLED=true
NIGHTVENUE_SHIFT_CUTOFF_ENABLED=false
XENDIT_SECRET_KEY=local-only-not-real
XENDIT_BASE_URL=http://ml-service:8001
XENDIT_CALLBACK_TOKEN=$callbackToken
"@ | Set-Content -Encoding ascii $tempEnv
$composeContent = [System.IO.File]::ReadAllText((Join-Path $repoRoot 'docker-compose.yml'))
$composeContent = [regex]::Replace($composeContent, '(?m)^    ports:\r?\n      # Bound to 127\.0\.0\.1 only — DEV CONVENIENCE; not published in production\r?\n      - "127\.0\.0\.1:5433:5432"\r?\n', '')
$composeContent = [regex]::Replace($composeContent, '(?m)^    ports:\r?\n      # Bound to 127\.0\.0\.1 only — DEV CONVENIENCE; not published in production\r?\n      - "127\.0\.0\.1:6379:6379"\r?\n', '')
$composeContent = $composeContent.Replace('127.0.0.1:8080:8080', '127.0.0.1:18081:8080')
$composeContent = $composeContent.Replace('      XENDIT_API_VERSION: ${XENDIT_API_VERSION:-2024-11-11}', "      XENDIT_API_VERSION: `${XENDIT_API_VERSION:-2024-11-11}`r`n      XENDIT_CALLBACK_TOKEN: `${XENDIT_CALLBACK_TOKEN:-}")
[System.IO.File]::WriteAllText($tempCompose, $composeContent, [System.Text.UTF8Encoding]::new($false))
$compose = @('compose', '--project-directory', $repoRoot, '-f', $tempCompose, '--project-name', $project, '--env-file', $tempEnv)
$started = $false
$project | Set-Content -Encoding utf8 (Join-Path $out 'compose_project_name.txt')
function Invoke-LocalSql([string]$query) {
    $result = & docker @compose exec -T postgres psql -U nightvenue -d nightvenue -Atqc $query 2>&1
    $code = $LASTEXITCODE
    if ($code -ne 0) { throw "Local snapshot SQL failed with exit ${code}: $($result -join ' ')" }
    $lastResult = $result | Select-Object -Last 1
    if ($null -eq $lastResult) { return '' }
    return $lastResult.ToString().Trim()
}
Push-Location $repoRoot
try {
        $started = $true
        $composeOutput = & docker @compose up --build -d 2>&1
        $composeExit = $LASTEXITCODE
        $composeOutput | Set-Content -Encoding utf8 (Join-Path $out 'compose_up_output.txt')
        if ($composeExit -ne 0) { throw "docker compose up failed with exit $composeExit" }
        $deadline = (Get-Date).AddMinutes(8)
        $health = $null
        while ((Get-Date) -lt $deadline) {
            try {
                $health = Invoke-RestMethod -Uri 'http://127.0.0.1:18081/actuator/health' -TimeoutSec 5 -ErrorAction Stop
                if ($health.status -eq 'UP') { break }
            } catch { Start-Sleep -Seconds 5 }
        }
        if ($null -eq $health -or $health.status -ne 'UP') { throw 'API /actuator/health did not become UP within eight minutes' }
        $health | ConvertTo-Json -Depth 8 | Set-Content -Encoding utf8 (Join-Path $out 'actuator_health.json')
        $composePs = & docker @compose ps 2>&1
        $composePs | Set-Content -Encoding utf8 (Join-Path $out 'compose_ps.txt')
        $mlHealth = & docker @compose exec -T ml-service python -c "import urllib.request; print(urllib.request.urlopen('http://localhost:8000/health').read().decode())" 2>&1
        $mlHealth | Set-Content -Encoding utf8 (Join-Path $out 'ml_health.txt')

        $loginBody = '{"email":"manager@nightvenue.demo","password":"password"}'
        $login = Invoke-RestMethod -Method Post -Uri 'http://127.0.0.1:18081/api/v1/auth/login' -ContentType 'application/json' -Body $loginBody -ErrorAction Stop
        $token = [string]$login.accessToken
        if ([string]::IsNullOrWhiteSpace($token)) { throw 'Manager login returned no access token' }
        $headers = @{ Authorization = "Bearer $token" }
        $inventoryResponse = Invoke-WebRequest -Uri 'http://127.0.0.1:18081/api/v1/inventory?venueId=1' -Headers $headers -UseBasicParsing -ErrorAction Stop
        $inventoryResponse.Content | Set-Content -Encoding utf8 (Join-Path $out 'inventory_list_response.json')
        $itemId = Invoke-LocalSql 'SELECT i.id FROM inventory_items i JOIN stock_locations l ON l.id=i.location_id WHERE l.venue_id=1 ORDER BY i.id LIMIT 1;'
        if ($itemId -notmatch '^\d+$') { throw 'Seeder returned no inventory item for venue 1' }
        $itemBefore = Invoke-LocalSql "SELECT quantity::text||'|'||version FROM inventory_items WHERE id=$itemId;"
        $ledgerBefore = Invoke-LocalSql 'SELECT COUNT(*) FROM inventory_transactions;'
        $itemLedgerBefore = Invoke-LocalSql "SELECT COUNT(*) FROM inventory_transactions WHERE inventory_item_id=$itemId;"
        $duplicateRefsBefore = Invoke-LocalSql "SELECT COUNT(*) FROM (SELECT reference_type,reference_id,inventory_item_id FROM inventory_transactions WHERE reference_type IS NOT NULL AND reference_id IS NOT NULL GROUP BY reference_type,reference_id,inventory_item_id HAVING COUNT(*)>1) d;"
        $env:PHASE11_BEARER_TOKEN = $token
        $initialQuantity, $initialVersion = $itemBefore.Split('|')
        $latencyJson = & python (Join-Path $tools 'measure_inventory_api_latency.py') 'http://127.0.0.1:18081' ([string]$itemId) ([string]$initialVersion) '50'
        $latencyExit = $LASTEXITCODE
        Remove-Item Env:\PHASE11_BEARER_TOKEN -ErrorAction SilentlyContinue
        if ($latencyExit -ne 0) { throw "latency runner failed with exit $latencyExit" }
        $latencyJson | Set-Content -Encoding utf8 (Join-Path $out 'inventory_latency.json')
        $itemAfter = Invoke-LocalSql "SELECT quantity::text||'|'||version FROM inventory_items WHERE id=$itemId;"
        $itemLedgerAfter = Invoke-LocalSql "SELECT COUNT(*) FROM inventory_transactions WHERE inventory_item_id=$itemId;"
        $ledgerAfter = Invoke-LocalSql 'SELECT COUNT(*) FROM inventory_transactions;'
        $duplicateRefsAfter = Invoke-LocalSql "SELECT COUNT(*) FROM (SELECT reference_type,reference_id,inventory_item_id FROM inventory_transactions WHERE reference_type IS NOT NULL AND reference_id IS NOT NULL GROUP BY reference_type,reference_id,inventory_item_id HAVING COUNT(*)>1) d;"
        [pscustomobject]@{ item_id=$itemId; before_quantity_version=$itemBefore; after_quantity_version=$itemAfter; ledger_rows_before=$ledgerBefore; ledger_rows_after=$ledgerAfter; ledger_rows_delta=([int64]$ledgerAfter-[int64]$ledgerBefore); item_ledger_rows_before=$itemLedgerBefore; item_ledger_rows_after=$itemLedgerAfter; duplicate_reference_groups_before=$duplicateRefsBefore; duplicate_reference_groups_after=$duplicateRefsAfter } | ConvertTo-Json | Set-Content -Encoding utf8 (Join-Path $out 'inventory_state_after_latency.json')

        $refId = 'nv_p11_' + [guid]::NewGuid().ToString('N')
        $requestId = 'pr-p11-' + [guid]::NewGuid().ToString('N').Substring(0, 20)
        $providerPaymentId = 'phase11-provider-payment'
        $orderNumber = 'PH11-' + [guid]::NewGuid().ToString('N').Substring(0, 18)
        $insertOrderSql = "INSERT INTO orders(venue_id,order_number,cashier_id,business_date,status,subtotal,total_due,opened_at,created_at,updated_at,version) SELECT 1,'$orderNumber',id,CURRENT_DATE,'OPEN',10000,10000,now(),now(),now(),0 FROM users WHERE email='cashier@nightvenue.demo' RETURNING id;"
        $orderId = Invoke-LocalSql $insertOrderSql
        if ($orderId -notmatch '^\d+$') { throw 'Could not create local synthetic webhook order fixture' }
        $insertPaymentSql = "INSERT INTO payments(order_id,venue_id,business_date,method,amount,status,provider,provider_reference_id,provider_request_id,charge_state,charge_started_at,charge_attempts,created_by,created_at,updated_at,version) SELECT $orderId,1,CURRENT_DATE,'QRIS',10000,'PENDING','XENDIT','$refId','$requestId','AMBIGUOUS',now(),1,id,now(),now(),0 FROM users WHERE email='cashier@nightvenue.demo' RETURNING id;"
        $paymentId = Invoke-LocalSql $insertPaymentSql
        if ($paymentId -notmatch '^\d+$') { throw 'Could not create local synthetic webhook payment fixture' }
        $mockContainer = (& docker @compose ps -q ml-service).Trim()
        & docker cp (Join-Path $tools 'mock_xendit_status_api.py') "${mockContainer}:/tmp/phase11_mock_xendit.py" | Out-Null
        & docker @compose exec -T -d -e "MOCK_REFERENCE_ID=$refId" -e "MOCK_PROVIDER_PAYMENT_ID=$providerPaymentId" ml-service python /tmp/phase11_mock_xendit.py | Out-Null
        Start-Sleep -Seconds 2
        $snapshotSql = @"
SELECT jsonb_build_object(
    'inventory_items', (SELECT COALESCE(jsonb_agg(jsonb_build_object(
        'id', id, 'quantity', quantity, 'version', version
    ) ORDER BY id), '[]'::jsonb) FROM inventory_items),
    'inventory_transactions', (SELECT COALESCE(jsonb_agg(jsonb_build_object(
        'id', id, 'inventory_item_id', inventory_item_id, 'type', type,
        'reference_type', reference_type, 'reference_id', reference_id
    ) ORDER BY id), '[]'::jsonb) FROM inventory_transactions)
)::text;
"@
        $inventoryBeforeJson = Invoke-LocalSql $snapshotSql
        $inventoryBefore = $inventoryBeforeJson | ConvertFrom-Json
        $paymentSnapshotSql = "SELECT p.status||'|'||p.version||'|'||o.status||'|'||o.version||'|'||(SELECT COUNT(*) FROM payment_events WHERE payment_id=p.id)||'|'||(SELECT COUNT(*) FROM audit_logs WHERE entity_id=p.id AND action='PAYMENT_SETTLED')||'|'||(SELECT COALESCE(SUM(quantity),0) FROM inventory_items)||'|'||(SELECT COUNT(*) FROM inventory_transactions)||'|'||(SELECT COUNT(*) FROM inventory_items WHERE quantity<0) FROM payments p JOIN orders o ON o.id=p.order_id WHERE p.id=$paymentId;"
        $before = Invoke-LocalSql $paymentSnapshotSql
        $payload = @{ event='payment.capture'; data=@{ payment_request_id=$requestId; reference_id=$refId; payment_id=$providerPaymentId; request_amount=10000; currency='IDR'; country='ID'; channel_code='QRIS'; type='PAY'; status='SUCCEEDED' } } | ConvertTo-Json -Depth 5 -Compress
        $webhookResults = @()
        for ($delivery=1; $delivery -le 2; $delivery++) {
            $response = Invoke-WebRequest -Method Post -Uri 'http://127.0.0.1:18081/api/v1/webhooks/xendit' -Headers @{ 'x-callback-token'=$callbackToken } -ContentType 'application/json' -Body $payload -UseBasicParsing -ErrorAction Stop
            $webhookResults += [pscustomobject]@{ delivery=$delivery; http_status=[int]$response.StatusCode; response=$response.Content }
        }
        $inventoryAfterJson = Invoke-LocalSql $snapshotSql
        $inventoryAfter = $inventoryAfterJson | ConvertFrom-Json
        $after = Invoke-LocalSql $paymentSnapshotSql
        $mockLogs = & docker @compose exec -T ml-service cat /tmp/phase11-mock.log 2>&1
        $beforeItems = @($inventoryBefore.inventory_items | ForEach-Object { [string]$_.id })
        $afterItems = @($inventoryAfter.inventory_items | ForEach-Object { [string]$_.id })
        $beforeLedger = @($inventoryBefore.inventory_transactions | ForEach-Object { [string]$_.id })
        $afterLedger = @($inventoryAfter.inventory_transactions | ForEach-Object { [string]$_.id })
        $itemMapBefore = @{}; foreach ($row in $inventoryBefore.inventory_items) { $itemMapBefore[[string]$row.id] = $row }
        $itemMapAfter = @{}; foreach ($row in $inventoryAfter.inventory_items) { $itemMapAfter[[string]$row.id] = $row }
        $changedItems = @($afterItems | Where-Object { $itemMapBefore.ContainsKey($_) -and ($itemMapBefore[$_].quantity -ne $itemMapAfter[$_].quantity -or $itemMapBefore[$_].version -ne $itemMapAfter[$_].version) } | ForEach-Object { $itemMapAfter[$_] })
        $beforeLedgerMap = @{}; foreach ($row in $inventoryBefore.inventory_transactions) { $beforeLedgerMap[[string]$row.id] = $row }
        $afterLedgerMap = @{}; foreach ($row in $inventoryAfter.inventory_transactions) { $afterLedgerMap[[string]$row.id] = $row }
        $addedLedger = @($afterLedger | Where-Object { -not $beforeLedgerMap.ContainsKey($_) } | ForEach-Object { $afterLedgerMap[$_] })
        $removedLedger = @($beforeLedger | Where-Object { -not $afterLedgerMap.ContainsKey($_) } | ForEach-Object { $beforeLedgerMap[$_] })
        [pscustomobject]@{
            order_id=$orderId; payment_id=$paymentId; reference_id=$refId; provider_request_id=$requestId
            before_snapshot=$before; webhook_deliveries=$webhookResults; after_snapshot=$after
            inventory_before=$inventoryBefore; inventory_after=$inventoryAfter
            inventory_comparison=[pscustomobject]@{
                row_count_before=$beforeItems.Count; row_count_after=$afterItems.Count
                added_ids=@(Compare-Object $beforeItems $afterItems -PassThru | Where-Object SideIndicator -eq '=>')
                removed_ids=@(Compare-Object $beforeItems $afterItems -PassThru | Where-Object SideIndicator -eq '<=')
                changed_quantity_or_version=$changedItems
            }
            ledger_comparison=[pscustomobject]@{
                row_count_before=$beforeLedger.Count; row_count_after=$afterLedger.Count
                added_rows=$addedLedger; removed_rows=$removedLedger
            }
            mock_status_reads=@($mockLogs | ForEach-Object { ([string]$_).Trim() })
        } | ConvertTo-Json -Depth 10 | Set-Content -Encoding utf8 $snapshotFile

        $cleanupFixtureSql = "DELETE FROM payment_events WHERE payment_id=$paymentId; DELETE FROM payments WHERE id=$paymentId; DELETE FROM orders WHERE id=$orderId;"
        Invoke-LocalSql $cleanupFixtureSql | Out-Null
        $pgContainer = (& docker @compose ps -q postgres).Trim()
        & docker cp (Join-Path $tools 'explain_head.sql') "${pgContainer}:/tmp/phase11_explain_head.sql" | Out-Null
        $explainOutput = & docker @compose exec -T postgres psql -U nightvenue -d nightvenue -v ON_ERROR_STOP=1 -f /tmp/phase11_explain_head.sql 2>&1
        $explainExit = $LASTEXITCODE
        $explainOutput | Set-Content -Encoding utf8 (Join-Path $out 'explain_head_output.txt')
        if ($explainExit -ne 0) { throw "HEAD EXPLAIN SQL failed with exit ${explainExit}" }
        $runtimeSql = "SELECT version(); SELECT max(version) FROM flyway_schema_history; SELECT count(*) FROM flyway_schema_history WHERE success;"
        $runtimeOutput = & docker @compose exec -T postgres psql -U nightvenue -d nightvenue -Atqc $runtimeSql 2>&1
        if ($LASTEXITCODE -ne 0) { throw 'Could not capture PostgreSQL/Flyway runtime versions' }
        $runtimeOutput | Set-Content -Encoding utf8 (Join-Path $out 'postgres_flyway_version.txt')
        $apiLogs = & docker @compose logs --no-color api 2>&1
        $apiLogs | Set-Content -Encoding utf8 (Join-Path $out 'api_startup_output.txt')
        'API and webhook evidence script completed'
} catch {
    ($_ | Out-String) | Set-Content -Encoding utf8 (Join-Path $out 'api_runner_error.txt')
    $apiLogs = & docker @compose logs --tail 100 api 2>&1
    $apiLogs | Set-Content -Encoding utf8 (Join-Path $out 'api_container_logs.txt')
    throw
} finally {
    Pop-Location
    if ($started) {
        $downOutput = & docker @compose down 2>&1
        $downOutput | Set-Content -Encoding utf8 (Join-Path $out 'compose_down_output.txt')
    }
    Remove-Item -LiteralPath $tempEnv -Force -ErrorAction SilentlyContinue
    Remove-Item -LiteralPath $tempCompose -Force -ErrorAction SilentlyContinue
    Remove-Item Env:\PHASE11_BEARER_TOKEN -ErrorAction SilentlyContinue
}
