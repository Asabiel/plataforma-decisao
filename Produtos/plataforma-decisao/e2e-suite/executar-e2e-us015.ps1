[CmdletBinding()]
param(
    [string]$PortalUrl = 'http://localhost:4200',
    [string]$ControlPlaneUrl = 'http://localhost:8080',
    [string]$RuntimeKieCredito1Url = 'http://localhost:8091',
    [string]$RuntimeKieCredito2Url = 'http://localhost:8092',
    [string]$RuntimeKieSeguroUrl = 'http://localhost:8093'
)

$ErrorActionPreference = 'Stop'

$ProjetoDir = Split-Path -Parent $PSScriptRoot
$FrontendDir = Join-Path $ProjetoDir 'apps\frontend'
$Timestamp = Get-Date -Format 'yyyyMMdd-HHmmss'
$EvidenceDir = Join-Path $ProjetoDir "evidencias-e2e-dmn\$Timestamp"
New-Item -ItemType Directory -Path $EvidenceDir -Force | Out-Null

function Test-ServiceEndpoint {
    param(
        [Parameter(Mandatory = $true)][string]$Nome,
        [Parameter(Mandatory = $true)][string]$Url
    )
    try {
        $resp = Invoke-WebRequest -Uri $Url -UseBasicParsing -TimeoutSec 5
        if ([int]$resp.StatusCode -lt 200 -or [int]$resp.StatusCode -ge 400) {
            throw "Status inesperado HTTP $([int]$resp.StatusCode)"
        }
        Write-Output "  [UP] $Nome -> $Url"
    }
    catch {
        throw "Servico '$Nome' indisponivel em $Url ($($_.Exception.Message)). Suba Control Plane (:8080), Portal (:4200) e os 3 runtimes KIE (:8091/:8092/:8093) antes de executar."
    }
}

Write-Output '=== Verificando pre-requisitos da suite E2E DMN integrada (US-015) ==='
Test-ServiceEndpoint -Nome 'Control Plane' -Url "$($ControlPlaneUrl.TrimEnd('/'))/actuator/health"
Test-ServiceEndpoint -Nome 'Portal Angular' -Url "$($PortalUrl.TrimEnd('/'))/"
Test-ServiceEndpoint -Nome 'KIE Credito 1 (:8091)' -Url "$($RuntimeKieCredito1Url.TrimEnd('/'))/actuator/health"
Test-ServiceEndpoint -Nome 'KIE Credito 2 (:8092)' -Url "$($RuntimeKieCredito2Url.TrimEnd('/'))/actuator/health"
Test-ServiceEndpoint -Nome 'KIE Seguro 1 (:8093)' -Url "$($RuntimeKieSeguroUrl.TrimEnd('/'))/actuator/health"

$env:EVIDENCE_DIR = $EvidenceDir
$env:PORTAL_URL = $PortalUrl.TrimEnd('/')
$env:CONTROL_PLANE_URL = $ControlPlaneUrl.TrimEnd('/')
$env:RUNTIME_KIE_CREDITO_1_URL = $RuntimeKieCredito1Url.TrimEnd('/')
$env:RUNTIME_KIE_CREDITO_2_URL = $RuntimeKieCredito2Url.TrimEnd('/')
$env:RUNTIME_KIE_SEGURO_URL = $RuntimeKieSeguroUrl.TrimEnd('/')

Write-Output ''
Write-Output '=== Executando suite Playwright US-015 (Apache KIE DMN) ==='
Write-Output "Diretorio de evidencias: $EvidenceDir"

$exitCode = 0
Push-Location $FrontendDir
try {
    & npx.cmd playwright test --config=playwright.e2e-suite-dmn.config.ts
    $exitCode = $LASTEXITCODE
}
finally {
    Pop-Location
}

Write-Output ''
Write-Output '=== Conferindo evidencias obrigatorias geradas ==='
$obrigatorios = @(
    'quadro-desempenho-dmn.md',
    'resultado-execucao-dmn.md',
    'navegacao-portal-dmn.webm'
)

$ausentes = @()
foreach ($arquivo in $obrigatorios) {
    $caminho = Join-Path $EvidenceDir $arquivo
    if (-not (Test-Path $caminho) -or (Get-Item $caminho).Length -le 0) {
        $ausentes += $arquivo
    }
    else {
        $tamanho = (Get-Item $caminho).Length
        Write-Output "  [OK] $arquivo ($tamanho bytes)"
    }
}

if ($ausentes.Count -gt 0) {
    Write-Error "Evidencias obrigatorias ausentes ou vazias em ${EvidenceDir}: $($ausentes -join ', ')"
    exit 1
}

if ($exitCode -ne 0) {
    Write-Error "Suite E2E DMN falhou com exit code $exitCode. Consulte os artefatos em $EvidenceDir."
    exit $exitCode
}

Write-Output ''
Write-Output "Evidencias DMN geradas com sucesso em: $EvidenceDir"
exit 0
