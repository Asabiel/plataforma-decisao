<#
.SYNOPSIS
    Verifica a saúde dos serviços locais (Docker Compose, Backend e Frontend de um projeto em Produtos/).
.DESCRIPTION
    Script somente-leitura para validar conectividade TCP e endpoints HTTP do ambiente local.
#>
[CmdletBinding()]
param(
    [string]$ComposeFile = "infra/local/docker-compose.yml",
    [string]$Projeto = ""
)

$ErrorActionPreference = 'Continue'

function Test-TcpEndpoint {
    param(
        [string]$HostName = '127.0.0.1',
        [int]$Port,
        [int]$TimeoutMs = 1500
    )
    $client = New-Object System.Net.Sockets.TcpClient
    try {
        $async = $client.BeginConnect($HostName, $Port, $null, $null)
        $connected = $async.AsyncWaitHandle.WaitOne($TimeoutMs, $false)
        if ($connected -and $client.Connected) {
            $client.EndConnect($async) | Out-Null
            return $true
        }
        return $false
    } catch {
        return $false
    } finally {
        $client.Close()
    }
}

function Test-HttpEndpoint {
    param(
        [string]$Url,
        [int]$TimeoutSec = 3
    )
    try {
        $response = Invoke-WebRequest -Uri $Url -Method Get -TimeoutSec $TimeoutSec -UseBasicParsing -ErrorAction Stop
        return @{ Ok = ($response.StatusCode -ge 200 -and $response.StatusCode -lt 400); Code = $response.StatusCode }
    } catch {
        return @{ Ok = $false; Code = 'N/A' }
    }
}

Write-Host "`n=== Status dos Containers Docker ===" -ForegroundColor Cyan
$dockerCmd = Get-Command docker -ErrorAction SilentlyContinue
if (-not $dockerCmd) {
    Write-Host "[AVISO] Docker CLI nao encontrado no PATH." -ForegroundColor Yellow
} elseif (Test-Path $ComposeFile) {
    docker compose -f $ComposeFile ps
} else {
    Write-Host "[AVISO] Arquivo compose nao encontrado em: $ComposeFile" -ForegroundColor Yellow
}

# Descobrir projeto alvo dentro de Produtos/
$targetProject = $Projeto.Trim()
$projectState = "DEFINIDO"

if ([string]::IsNullOrWhiteSpace($targetProject)) {
    $availableProjects = @()
    if (Test-Path 'Produtos') {
        $availableProjects = Get-ChildItem 'Produtos' -Directory | Where-Object { $_.Name -ne '_template-projeto' }
    }
    if ($availableProjects.Count -eq 1) {
        $targetProject = $availableProjects[0].Name
        $projectState = "AUTO"
    } elseif ($availableProjects.Count -eq 0) {
        $projectState = "NENHUM"
    } else {
        $projectState = "MULTIPLOS"
    }
} elseif (-not (Test-Path (Join-Path 'Produtos' $targetProject))) {
    $projectState = "NAO_ENCONTRADO"
}

Write-Host "`n=== Healthcheck de Conectividade Local ===" -ForegroundColor Cyan
if ($targetProject -and ($projectState -in @("DEFINIDO", "AUTO"))) {
    Write-Host "Projeto alvo: Produtos/$targetProject"
} elseif ($projectState -eq "MULTIPLOS") {
    Write-Host "Multiplos projetos em Produtos/. Passe -Projeto <slug> para verificar apps especificos." -ForegroundColor Yellow
} elseif ($projectState -eq "NAO_ENCONTRADO") {
    Write-Host "[AVISO] Projeto 'Produtos/$targetProject' nao encontrado." -ForegroundColor Yellow
}

$mongoOk = Test-TcpEndpoint -Port 27017
$kafkaOk = Test-TcpEndpoint -Port 9092
$kafkaUi = Test-HttpEndpoint -Url 'http://localhost:8085'
$mongoExp = Test-HttpEndpoint -Url 'http://localhost:8086'

$backendHealth = Test-HttpEndpoint -Url 'http://localhost:8080/actuator/health'
$frontendHealth = Test-HttpEndpoint -Url 'http://localhost:4200'

$backendExists = $false
$frontendExists = $false
if ($targetProject -and ($projectState -in @("DEFINIDO", "AUTO"))) {
    $beDir = Join-Path "Produtos/$targetProject" "apps/backend"
    $feDir = Join-Path "Produtos/$targetProject" "apps/frontend"
    $backendExists = (Test-Path "$beDir/pom.xml") -or (Test-Path "$beDir/build.gradle") -or (Test-Path "$beDir/build.gradle.kts")
    $frontendExists = Test-Path "$feDir/package.json"
}

function Resolve-AppStatus {
    param(
        [hashtable]$Health,
        [bool]$AppExists,
        [string]$ProjState,
        [string]$ProjName
    )
    if ($Health.Ok) { return "UP ($($Health.Code))" }
    switch ($ProjState) {
        "NENHUM"         { return "NENHUM PROJETO EM Produtos/" }
        "MULTIPLOS"      { return "DOWN (informe -Projeto <slug>)" }
        "NAO_ENCONTRADO" { return "PROJETO NAO ENCONTRADO ($ProjName)" }
        default {
            if ($AppExists) { return "DOWN" }
            return "NAO GERADO AINDA ($ProjName)"
        }
    }
}

$results = @(
    [PSCustomObject]@{ Servico = 'MongoDB 8';           Endpoint = 'localhost:27017';                 Status = $(if ($mongoOk) { 'UP' } else { 'DOWN' }) },
    [PSCustomObject]@{ Servico = 'Kafka 4.2 (KRaft)';   Endpoint = 'localhost:9092';                  Status = $(if ($kafkaOk) { 'UP' } else { 'DOWN' }) },
    [PSCustomObject]@{ Servico = 'Kafbat Kafka UI';     Endpoint = 'http://localhost:8085';           Status = $(if ($kafkaUi.Ok) { "UP ($($kafkaUi.Code))" } else { 'DOWN' }) },
    [PSCustomObject]@{ Servico = 'Mongo Express';       Endpoint = 'http://localhost:8086';           Status = $(if ($mongoExp.Ok) { "UP ($($mongoExp.Code))" } else { 'DOWN' }) },
    [PSCustomObject]@{
        Servico  = 'Backend Spring Boot'
        Endpoint = 'http://localhost:8080/actuator/health'
        Status   = (Resolve-AppStatus -Health $backendHealth -AppExists $backendExists -ProjState $projectState -ProjName $targetProject)
    },
    [PSCustomObject]@{
        Servico  = 'Frontend Angular'
        Endpoint = 'http://localhost:4200'
        Status   = (Resolve-AppStatus -Health $frontendHealth -AppExists $frontendExists -ProjState $projectState -ProjName $targetProject)
    }
)

$results | Format-Table -AutoSize
