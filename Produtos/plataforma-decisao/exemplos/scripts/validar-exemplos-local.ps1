[CmdletBinding()]
param(
    [string]$BaseUrl = 'http://localhost:8080',
    [string]$ExemplosDir = ''
)

$ErrorActionPreference = 'Stop'
$BaseUrl = $BaseUrl.TrimEnd('/')
if ([string]::IsNullOrWhiteSpace($ExemplosDir)) {
    $ExemplosDir = Split-Path -Parent $PSScriptRoot
}

function Invoke-ApiRequest {
    param(
        [Parameter(Mandatory = $true)][string]$Method,
        [Parameter(Mandatory = $true)][string]$Uri,
        [string]$JsonBody = $null
    )

    $params = @{
        Method          = $Method
        Uri             = $Uri
        UseBasicParsing = $true
        Headers         = @{
            'Accept'           = 'application/json, application/problem+json'
            'X-Correlation-Id' = [guid]::NewGuid().ToString()
        }
    }
    if (-not [string]::IsNullOrWhiteSpace($JsonBody)) {
        $params['ContentType'] = 'application/json; charset=utf-8'
        $params['Body'] = [System.Text.Encoding]::UTF8.GetBytes($JsonBody)
    }

    try {
        $response = Invoke-WebRequest @params
        $rawContent = if ($response.Content -is [byte[]]) {
            [System.Text.Encoding]::UTF8.GetString($response.Content)
        }
        else {
            [string]$response.Content
        }
        $bodyObj = if (-not [string]::IsNullOrWhiteSpace($rawContent)) { $rawContent | ConvertFrom-Json } else { $null }
        return [pscustomobject]@{
            StatusCode = [int]$response.StatusCode
            Body       = $bodyObj
            RawBody    = $rawContent
        }
    }
    catch {
        $statusCode = 0
        $rawBody = ''
        if ($_.Exception.Response) {
            $statusCode = [int]$_.Exception.Response.StatusCode
            if ($_.ErrorDetails -and -not [string]::IsNullOrWhiteSpace($_.ErrorDetails.Message)) {
                $rawBody = $_.ErrorDetails.Message
            }
            elseif ($_.Exception.Response -is [System.Net.HttpWebResponse]) {
                $stream = $_.Exception.Response.GetResponseStream()
                if ($stream) {
                    $reader = New-Object System.IO.StreamReader($stream, [System.Text.Encoding]::UTF8)
                    $rawBody = $reader.ReadToEnd()
                    $reader.Close()
                }
            }
        }
        elseif ($_.ErrorDetails -and -not [string]::IsNullOrWhiteSpace($_.ErrorDetails.Message)) {
            $rawBody = $_.ErrorDetails.Message
        }

        $bodyObj = $null
        if (-not [string]::IsNullOrWhiteSpace($rawBody)) {
            try { $bodyObj = $rawBody | ConvertFrom-Json } catch { $bodyObj = $null }
        }
        return [pscustomobject]@{
            StatusCode = $statusCode
            Body       = $bodyObj
            RawBody    = $rawBody
        }
    }
}

function Assert-OutputMatches {
    param(
        $ExpectedOutput,
        $ActualOutput
    )
    if ($null -eq $ExpectedOutput) { return $null }
    if ($null -eq $ActualOutput) { return 'Objeto output retornado nulo.' }

    foreach ($prop in $ExpectedOutput.PSObject.Properties) {
        $key = $prop.Name
        $expectedVal = $prop.Value
        $actualProp = $ActualOutput.PSObject.Properties[$key]
        if ($null -eq $actualProp) {
            return "Campo de saida '$key' ausente na resposta."
        }
        $actualVal = $actualProp.Value
        if ($expectedVal -is [bool]) {
            if ([bool]$actualVal -ne [bool]$expectedVal) {
                return "Campo '$key': esperado '$expectedVal', obtido '$actualVal'."
            }
        }
        elseif ($expectedVal -is [ValueType] -or $expectedVal -is [decimal] -or $expectedVal -is [double] -or $expectedVal -is [int] -or $expectedVal -is [long]) {
            if ([decimal]$actualVal -ne [decimal]$expectedVal) {
                return "Campo '$key': esperado '$expectedVal', obtido '$actualVal'."
            }
        }
        else {
            if ([string]$actualVal -ne [string]$expectedVal) {
                return "Campo '$key': esperado '$expectedVal', obtido '$actualVal'."
            }
        }
    }
    return $null
}

$health = Invoke-ApiRequest -Method 'GET' -Uri "$BaseUrl/actuator/health"
if ($health.StatusCode -ne 200) {
    Write-Error "Control Plane indisponivel em $BaseUrl (HTTP $($health.StatusCode)). Suba o control-plane antes de validar os exemplos."
    exit 1
}

$motores = @(
    'elegibilidade-credito-pf',
    'precificacao-desconto-comercial',
    'analise-fraude-transacao'
)

$totalCenarios = 0
$totalFalhas = 0

foreach ($engineKey in $motores) {
    $motorDir = Join-Path $ExemplosDir $engineKey
    $engineRaw = Get-Content -Path (Join-Path $motorDir 'engine.json') -Raw -Encoding UTF8
    $draftObj = Get-Content -Path (Join-Path $motorDir 'draft.json') -Raw -Encoding UTF8 | ConvertFrom-Json
    $simsObj = Get-Content -Path (Join-Path $motorDir 'simulacoes.json') -Raw -Encoding UTF8 | ConvertFrom-Json
    $engineObj = $engineRaw | ConvertFrom-Json

    Write-Output "=== Motor: $engineKey ==="

    $existingEngine = Invoke-ApiRequest -Method 'GET' -Uri "$BaseUrl/api/v1/engines/$engineKey"
    if ($existingEngine.StatusCode -eq 404) {
        $createRes = Invoke-ApiRequest -Method 'POST' -Uri "$BaseUrl/api/v1/engines" -JsonBody $engineRaw
        if ($createRes.StatusCode -ne 201) {
            Write-Output "  [FALHA] Cadastro do motor retornou HTTP $($createRes.StatusCode): $($createRes.RawBody)"
            $totalFalhas++
            continue
        }
        Write-Output "  [OK] Motor cadastrado (HTTP 201)."
    }
    elseif ($existingEngine.StatusCode -eq 200) {
        $updateBody = [ordered]@{
            name         = $engineObj.name
            description  = $engineObj.description
            inputFields  = $engineObj.inputFields
            outputFields = $engineObj.outputFields
            version      = [long]$existingEngine.Body.version
        } | ConvertTo-Json -Depth 15
        $updateRes = Invoke-ApiRequest -Method 'PUT' -Uri "$BaseUrl/api/v1/engines/$engineKey" -JsonBody $updateBody
        if ($updateRes.StatusCode -ne 200) {
            Write-Output "  [FALHA] Atualizacao idempotente do motor retornou HTTP $($updateRes.StatusCode): $($updateRes.RawBody)"
            $totalFalhas++
            continue
        }
        Write-Output "  [OK] Motor sincronizado via PUT (HTTP 200)."
    }
    else {
        Write-Output "  [FALHA] Consulta ao motor retornou HTTP $($existingEngine.StatusCode): $($existingEngine.RawBody)"
        $totalFalhas++
        continue
    }

    $existingDraft = Invoke-ApiRequest -Method 'GET' -Uri "$BaseUrl/api/v1/engines/$engineKey/draft"
    if ($existingDraft.StatusCode -eq 200) {
        $draftObj.version = [long]$existingDraft.Body.version
    }
    elseif ($existingDraft.StatusCode -eq 404) {
        $draftObj.version = $null
    }
    else {
        Write-Output "  [FALHA] Consulta ao rascunho retornou HTTP $($existingDraft.StatusCode): $($existingDraft.RawBody)"
        $totalFalhas++
        continue
    }

    $draftJson = $draftObj | ConvertTo-Json -Depth 20
    $saveDraftRes = Invoke-ApiRequest -Method 'PUT' -Uri "$BaseUrl/api/v1/engines/$engineKey/draft" -JsonBody $draftJson
    if ($saveDraftRes.StatusCode -ne 200) {
        Write-Output "  [FALHA] Salvamento do rascunho retornou HTTP $($saveDraftRes.StatusCode): $($saveDraftRes.RawBody)"
        $totalFalhas++
        continue
    }
    Write-Output "  [OK] Rascunho salvo (HTTP 200, version=$($saveDraftRes.Body.version), regras=$($saveDraftRes.Body.rules.Count))."

    foreach ($cenario in $simsObj.cenarios) {
        $totalCenarios++
        $simJson = $cenario.request | ConvertTo-Json -Depth 20
        $simRes = Invoke-ApiRequest -Method 'POST' -Uri "$BaseUrl/api/v1/engines/$engineKey/simulate" -JsonBody $simJson

        if ($simRes.StatusCode -ne [int]$cenario.expectedHttpStatus) {
            Write-Output "  [FALHA] $($cenario.id): HTTP esperado $($cenario.expectedHttpStatus), obtido $($simRes.StatusCode) ($($simRes.RawBody))"
            $totalFalhas++
            continue
        }

        if ($cenario.expectedHttpStatus -eq 200) {
            $exp = $cenario.expectedResponse
            $act = $simRes.Body
            $motivosFalha = @()

            if ([bool]$act.matched -ne [bool]$exp.matched) {
                $motivosFalha += "matched esperado '$($exp.matched)', obtido '$($act.matched)'"
            }
            if ([bool]$act.fallbackApplied -ne [bool]$exp.fallbackApplied) {
                $motivosFalha += "fallbackApplied esperado '$($exp.fallbackApplied)', obtido '$($act.fallbackApplied)'"
            }
            $expRuleId = if ($null -eq $exp.appliedRuleId) { '' } else { [string]$exp.appliedRuleId }
            $actRuleId = if ($null -eq $act.appliedRuleId) { '' } else { [string]$act.appliedRuleId }
            if ($actRuleId -ne $expRuleId) {
                $motivosFalha += "appliedRuleId esperado '$expRuleId', obtido '$actRuleId'"
            }

            $outErr = Assert-OutputMatches -ExpectedOutput $exp.output -ActualOutput $act.output
            if ($outErr) { $motivosFalha += $outErr }

            if ($exp.PSObject.Properties['expectedRuleStatuses']) {
                foreach ($ruleProp in $exp.expectedRuleStatuses.PSObject.Properties) {
                    $traceItem = $act.evaluatedRules | Where-Object { $_.ruleId -eq $ruleProp.Name } | Select-Object -First 1
                    if ($null -eq $traceItem) {
                        $motivosFalha += "Regra '$($ruleProp.Name)' ausente em evaluatedRules"
                    }
                    elseif ([string]$traceItem.status -ne [string]$ruleProp.Value) {
                        $motivosFalha += "Status da regra '$($ruleProp.Name)': esperado '$($ruleProp.Value)', obtido '$($traceItem.status)'"
                    }
                }
            }

            if ($motivosFalha.Count -gt 0) {
                Write-Output "  [FALHA] $($cenario.id) ($($cenario.titulo)): $($motivosFalha -join '; ')"
                $totalFalhas++
            }
            else {
                Write-Output "  [OK] $($cenario.id): matched=$($act.matched), fallbackApplied=$($act.fallbackApplied), appliedRuleId='$actRuleId' ($($act.evaluationTimeMs) ms)"
            }
        }
        else {
            $expCode = [string]$cenario.expectedError.code
            $actCode = if ($simRes.Body -and $simRes.Body.PSObject.Properties['code']) { [string]$simRes.Body.code } else { '' }
            if ($actCode -ne $expCode) {
                Write-Output "  [FALHA] $($cenario.id): code esperado '$expCode', obtido '$actCode' ($($simRes.RawBody))"
                $totalFalhas++
            }
            else {
                Write-Output "  [OK] $($cenario.id): HTTP $($simRes.StatusCode) code='$actCode' validado conforme esperado."
            }
        }
    }
}

Write-Output ""
Write-Output "Resumo US-007: $totalCenarios cenarios avaliados, $totalFalhas falha(s)."
if ($totalFalhas -gt 0) {
    exit 1
}
exit 0
