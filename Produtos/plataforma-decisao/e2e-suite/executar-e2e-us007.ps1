[CmdletBinding()]
param(
    [string]$PortalUrl = 'http://localhost:4200',
    [string]$ControlPlaneUrl = 'http://localhost:8080',
    [string]$RuntimeCreditoUrl = 'http://localhost:8081',
    [string]$RuntimePrecoUrl = 'http://localhost:8082',
    [string]$RuntimeFraudeUrl = 'http://localhost:8083'
)

$ErrorActionPreference = 'Stop'

$ProjetoDir = Split-Path -Parent $PSScriptRoot
$FrontendDir = Join-Path $ProjetoDir 'apps\frontend'
$Timestamp = Get-Date -Format 'yyyyMMdd-HHmmss'
$EvidenceDir = Join-Path $ProjetoDir "evidencias-e2e\$Timestamp"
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
        throw "Servico '$Nome' indisponivel em $Url ($($_.Exception.Message)). Suba Control Plane (:8080), Portal (:4200) e os 3 runtimes (:8081/:8082/:8083) antes de executar."
    }
}

Write-Output '=== Verificando pre-requisitos da suite E2E integrada (US-008) ==='
Test-ServiceEndpoint -Nome 'Control Plane' -Url "$($ControlPlaneUrl.TrimEnd('/'))/actuator/health"
Test-ServiceEndpoint -Nome 'Portal Angular' -Url "$($PortalUrl.TrimEnd('/'))/"
Test-ServiceEndpoint -Nome 'Runtime Credito PF (:8081)' -Url "$($RuntimeCreditoUrl.TrimEnd('/'))/actuator/health"
Test-ServiceEndpoint -Nome 'Runtime Precificacao (:8082)' -Url "$($RuntimePrecoUrl.TrimEnd('/'))/actuator/health"
Test-ServiceEndpoint -Nome 'Runtime Antifraude (:8083)' -Url "$($RuntimeFraudeUrl.TrimEnd('/'))/actuator/health"

$env:EVIDENCE_DIR = $EvidenceDir
$env:PORTAL_URL = $PortalUrl.TrimEnd('/')
$env:CONTROL_PLANE_URL = $ControlPlaneUrl.TrimEnd('/')
$env:RUNTIME_CREDITO_URL = $RuntimeCreditoUrl.TrimEnd('/')
$env:RUNTIME_PRECO_URL = $RuntimePrecoUrl.TrimEnd('/')
$env:RUNTIME_FRAUDE_URL = $RuntimeFraudeUrl.TrimEnd('/')

Write-Output ''
Write-Output "=== Executando suite Playwright US-007 integrada ==="
Write-Output "Diretorio de evidencias: $EvidenceDir"

$exitCode = 0
Push-Location $FrontendDir
try {
    & npx.cmd playwright test --config=playwright.e2e-suite.config.ts
    $exitCode = $LASTEXITCODE
}
finally {
    Pop-Location
}

Write-Output ''
Write-Output '=== Conferindo evidencias obrigatorias geradas ==='
$obrigatorios = @(
    'quadro-desempenho.md',
    'resultado-execucao.md',
    'navegacao-portal.webm'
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
    Write-Error "Suite E2E falhou com exit code $exitCode. Consulte os artefatos gerados em $EvidenceDir."
    exit $exitCode
}

Write-Output ''
Write-Output "Evidencias geradas com sucesso em: $EvidenceDir"
exit 0
