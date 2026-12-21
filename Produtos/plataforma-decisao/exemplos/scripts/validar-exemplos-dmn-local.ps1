[CmdletBinding()]
param(
    [string]$ControlPlaneUrl = 'http://localhost:8080'
)

$ErrorActionPreference = 'Stop'
$BaseUrl = $ControlPlaneUrl.TrimEnd('/')
$DmnExamplesDir = Join-Path (Split-Path -Parent $PSScriptRoot) 'dmn'
$Exemplos = @('credito-scorecard-dmn', 'elegibilidade-seguro-dmn')

function Invoke-ApiJson {
    param(
        [Parameter(Mandatory = $true)][string]$Method,
        [Parameter(Mandatory = $true)][string]$Url,
        [string]$Body
    )
    try {
        $params = @{
            Method          = $Method
            Uri             = $Url
            UseBasicParsing = $true
            TimeoutSec      = 15
        }
        if ($Body) {
            $params['ContentType'] = 'application/json; charset=utf-8'
            $params['Body'] = [System.Text.Encoding]::UTF8.GetBytes($Body)
        }
        $resp = Invoke-WebRequest @params
        return @{ StatusCode = [int]$resp.StatusCode; Content = $resp.Content }
    }
    catch {
        $response = $_.Exception.Response
        if ($response) {
            $reader = New-Object System.IO.StreamReader($response.GetResponseStream())
            $content = $reader.ReadToEnd()
            return @{ StatusCode = [int]$response.StatusCode; Content = $content }
        }
        throw
    }
}

$total = 0
$failures = 0

Write-Output "=== Validando exemplos DMN contra $BaseUrl ==="

foreach ($slug in $Exemplos) {
    $dir = Join-Path $DmnExamplesDir $slug
    $engineDef = Get-Content (Join-Path $dir 'engine.json') -Raw -Encoding UTF8 | ConvertFrom-Json
    $dmnXml = [System.IO.File]::ReadAllText((Join-Path $dir 'model.dmn'), [System.Text.Encoding]::UTF8)
    $suite = Get-Content (Join-Path $dir 'simulacoes.json') -Raw -Encoding UTF8 | ConvertFrom-Json

    $getEngine = Invoke-ApiJson -Method 'GET' -Url "$BaseUrl/api/v1/kie-engines/$slug"
    if ($getEngine.StatusCode -eq 404) {
        $createBody = $engineDef | ConvertTo-Json -Depth 10
        $created = Invoke-ApiJson -Method 'POST' -Url "$BaseUrl/api/v1/kie-engines" -Body $createBody
        if ($created.StatusCode -ne 201) {
            throw "Falha ao criar motor DMN '$slug': HTTP $($created.StatusCode) - $($created.Content)"
        }
        Write-Output "  [CRIADO] $slug (HTTP 201)"
    }
    elseif ($getEngine.StatusCode -eq 200) {
        Write-Output "  [EXISTE] $slug (HTTP 200)"
    }
    else {
        throw "Erro ao consultar motor DMN '$slug': HTTP $($getEngine.StatusCode) - $($getEngine.Content)"
    }

    $draftVersion = $null
    $getDraft = Invoke-ApiJson -Method 'GET' -Url "$BaseUrl/api/v1/kie-engines/$slug/draft"
    if ($getDraft.StatusCode -eq 200) {
        $draftObj = $getDraft.Content | ConvertFrom-Json
        $draftVersion = $draftObj.version
    }

    $draftPayload = @{
        dmnXml  = [string]$dmnXml
        version = $draftVersion
    } | ConvertTo-Json -Depth 5
    $saved = Invoke-ApiJson -Method 'PUT' -Url "$BaseUrl/api/v1/kie-engines/$slug/draft" -Body $draftPayload
    if ($saved.StatusCode -ne 200) {
        throw "Falha ao salvar rascunho DMN '$slug': HTTP $($saved.StatusCode) - $($saved.Content)"
    }
    Write-Output "  [DRAFT OK] $slug"

    foreach ($cenario in $suite.cenarios) {
        $total++
        $simBody = @{
            target        = 'DRAFT'
            input         = $cenario.input
            decisionNames = @($cenario.decisionNames)
        } | ConvertTo-Json -Depth 10
        $res = Invoke-ApiJson -Method 'POST' -Url "$BaseUrl/api/v1/kie-engines/$slug/simulate" -Body $simBody

        if ($res.StatusCode -ne [int]$cenario.expectedHttpStatus) {
            Write-Output "  [FALHA] $($cenario.id): HTTP esperado $($cenario.expectedHttpStatus), obtido $($res.StatusCode)"
            $failures++
            continue
        }

        $json = $res.Content | ConvertFrom-Json
        if ([int]$cenario.expectedHttpStatus -eq 200) {
            if ([bool]$json.hasErrors -ne [bool]$cenario.expectedHasErrors) {
                Write-Output "  [FALHA] $($cenario.id): hasErrors esperado $($cenario.expectedHasErrors), obtido $($json.hasErrors)"
                $failures++
                continue
            }
            $mismatch = $false
            if ($cenario.expectedOutputs) {
                foreach ($prop in $cenario.expectedOutputs.PSObject.Properties) {
                    $actual = $json.outputs.$($prop.Name)
                    if ("$actual" -ne "$($prop.Value)") {
                        Write-Output "  [FALHA] $($cenario.id): $($prop.Name) esperado '$($prop.Value)', obtido '$actual'"
                        $mismatch = $true
                    }
                }
            }
            if ($mismatch) {
                $failures++
                continue
            }
        }
        elseif ($cenario.expectedErrorCode -and $json.code -ne $cenario.expectedErrorCode) {
            Write-Output "  [FALHA] $($cenario.id): code esperado '$($cenario.expectedErrorCode)', obtido '$($json.code)'"
            $failures++
            continue
        }

        Write-Output "  [OK] $($cenario.id) - $($cenario.titulo)"
    }
}

Write-Output ""
Write-Output "Resumo: $($total - $failures)/$total cenários aprovados ($failures falhas)."
if ($failures -gt 0) {
    exit 1
}
exit 0
