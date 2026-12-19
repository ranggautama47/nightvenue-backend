$root = (Resolve-Path (Join-Path $PSScriptRoot '..\phase10_6')).Path
foreach ($provider in @('groq', 'gemini')) {
    $capture = Get-Content (Join-Path $root "$provider\capture.json") -Raw | ConvertFrom-Json
    $logs = Get-Content (Join-Path $root "$provider\routelogs.json") -Raw | ConvertFrom-Json
    $h2 = @($capture.calls | Where-Object arm -eq 'H2')
    $local = @($logs | Where-Object route -eq 'LOCAL')
    $llm = @($logs | Where-Object route -eq 'LLM')
    $classifier = @($local | ForEach-Object classifier_ms | Sort-Object)
    $providerMs = @($h2 | ForEach-Object h2_provider_ms | Sort-Object)
    [pscustomobject]@{
        provider = $provider
        route_local = $local.Count
        route_llm = $llm.Count
        route_refused = @($logs | Where-Object route -eq 'REFUSED').Count
        classifier_ms_n = $classifier.Count
        classifier_ms_min = $classifier[0]
        classifier_ms_median = $classifier[[math]::Floor(($classifier.Count - 1) / 2)]
        classifier_ms_max = $classifier[-1]
        llm_ms_n = $llm.Count
        llm_ms = ($llm | Select-Object -First 1).llm_ms
        llm_input_tokens = ($llm | Measure-Object input_tokens -Sum).Sum
        llm_output_tokens = ($llm | Measure-Object output_tokens -Sum).Sum
        direct_h2_n = $h2.Count
        direct_h2_input_tokens = ($h2 | Measure-Object input_tokens -Sum).Sum
        direct_h2_output_tokens = ($h2 | Measure-Object output_tokens -Sum).Sum
        direct_h2_ms_min = $providerMs[0]
        direct_h2_ms_median = $providerMs[[math]::Floor(($providerMs.Count - 1) / 2)]
        direct_h2_ms_max = $providerMs[-1]
    } | ConvertTo-Json -Compress
}
