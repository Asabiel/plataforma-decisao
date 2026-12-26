[CmdletBinding()]
param(
    [switch]$IncluirRegressaoCompleta,
    [switch]$ManterInfraAtiva
)

$ErrorActionPreference = 'Stop'
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8

$ScriptDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$ProjDir = Split-Path -Parent $ScriptDir
$RepoRoot = Split-Path -Parent (Split-Path -Parent $ProjDir)
$BackendDir = Join-Path $ProjDir 'apps\backend'
$FrontendDir = Join-Path $ProjDir 'apps\frontend'
$ComposeFile = Join-Path $RepoRoot 'infra\local\docker-compose.yml'
$Timestamp = Get-Date -Format 'yyyyMMdd-HHmmss'
$EvidenceDir = Join-Path $ProjDir "evidencias-revalidacao\$Timestamp"
New-Item -ItemType Directory -Path $EvidenceDir -Force | Out-Null

$env:JAVA_HOME = 'C:\Program Files\Java\jdk-25'
$env:Path = "$env:JAVA_HOME\bin;$env:Path"

$NativeKey = 'reval-credito-nativo'
$KieKey = 'reval-credito-dmn'
$WebhookSecret = 'reval-webhook-secret-local-only'

function Ensure-DockerReady {
    $prev = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    try {
        & docker info 2>$null | Out-Null
        if ($LASTEXITCODE -ne 0) {
            Write-Output 'Iniciando Docker Desktop...'
            & docker desktop start
            for ($i = 0; $i -lt 36; $i++) {
                Start-Sleep -Seconds 5
                & docker info 2>$null | Out-Null
                if ($LASTEXITCODE -eq 0) { break }
            }
        }
        & docker info 2>$null | Out-Null
        if ($LASTEXITCODE -ne 0) { throw 'Docker Desktop nao respondeu.' }
    } finally {
        $ErrorActionPreference = $prev
    }
}

function Wait-HttpOk {
    param([string]$Nome, [string]$Url, [int]$MaxTentativas = 45)
    for ($i = 0; $i -lt $MaxTentativas; $i++) {
        try {
            $r = Invoke-WebRequest -Uri $Url -UseBasicParsing -TimeoutSec 3
            if ($r.StatusCode -ge 200 -and $r.StatusCode -lt 400) {
                Write-Output "  [UP] $Nome -> $Url"
                return
            }
        } catch {}
        Start-Sleep -Seconds 2
    }
    throw "Servico '$Nome' nao ficou pronto em $Url"
}

function Find-ExecutableJar {
    param([string]$ModuleDir, [string]$Pattern)
    $jar = Get-ChildItem (Join-Path $ModuleDir 'target') -Filter $Pattern |
        Where-Object { $_.Name -notmatch 'plain|sources|javadoc' } |
        Select-Object -First 1
    if (-not $jar) {
        throw "JAR nao encontrado em $ModuleDir\target ($Pattern). Execute '.\mvnw.cmd package -DskipTests' primeiro."
    }
    return $jar.FullName
}

Write-Output '=== Revalidacao Completa da Plataforma de Decisao (EP-001..EP-009) ==='
Ensure-DockerReady

if ($IncluirRegressaoCompleta) {
    Write-Output '=== Executando regressao completa (mvnw verify + Vitest + ng build + Playwright mock) ==='
    Push-Location $BackendDir
    try {
        & .\mvnw.cmd verify
        if ($LASTEXITCODE -ne 0) { throw 'Falha em mvnw verify.' }
    } finally { Pop-Location }

    Push-Location $FrontendDir
    try {
        & npm.cmd test
        if ($LASTEXITCODE -ne 0) { throw 'Falha em Vitest.' }
        & npx.cmd ng build
        if ($LASTEXITCODE -ne 0) { throw 'Falha em ng build.' }
        & npx.cmd playwright test
        if ($LASTEXITCODE -ne 0) { throw 'Falha em Playwright mock.' }
    } finally { Pop-Location }
}

Write-Output '=== Subindo MongoDB 8 e Kafka 4.2.2 ==='
$ErrorActionPreference = 'Continue'
docker compose -f $ComposeFile up -d
if ($LASTEXITCODE -ne 0) { throw 'Falha ao subir docker compose.' }
$ErrorActionPreference = 'Stop'

for ($i = 0; $i -lt 30; $i++) {
    $m = Get-NetTCPConnection -LocalPort 27017 -State Listen -ErrorAction SilentlyContinue
    $k = Get-NetTCPConnection -LocalPort 9092 -State Listen -ErrorAction SilentlyContinue
    if ($m -and $k) { break }
    Start-Sleep -Seconds 2
}

$cpJar = Find-ExecutableJar (Join-Path $BackendDir 'control-plane') 'control-plane-*.jar'
$rtJar = Find-ExecutableJar (Join-Path $BackendDir 'engine-runtime') 'engine-runtime-*.jar'
$kieJar = Find-ExecutableJar (Join-Path $BackendDir 'kie-engine-runtime') 'kie-engine-runtime-*.jar'
$gwJar = Find-ExecutableJar (Join-Path $BackendDir 'decision-gateway') 'decision-gateway-*.jar'

$procs = @()
$exitCode = 0
$prevRevalSecret = $env:REVAL_WEBHOOK_SECRET
$prevGatewayJson = $env:SPRING_APPLICATION_JSON

try {
    $env:REVAL_WEBHOOK_SECRET = $WebhookSecret
    $cpProc = Start-Process -FilePath "$env:JAVA_HOME\bin\java.exe" -ArgumentList @('-jar', $cpJar, '--spring.profiles.active=local') -PassThru -WindowStyle Hidden -RedirectStandardOutput (Join-Path $EvidenceDir 'control-plane.out.log') -RedirectStandardError (Join-Path $EvidenceDir 'control-plane.err.log')
    $procs += $cpProc

    $rtProc = Start-Process -FilePath "$env:JAVA_HOME\bin\java.exe" -ArgumentList @(
        '-jar', $rtJar, '--spring.profiles.active=local',
        "--server.port=8081",
        "--app.runtime.engine-key=$NativeKey",
        "--app.runtime.instance-id=reval-native-1",
        "--app.runtime.control-plane.base-url=http://localhost:8080"
    ) -PassThru -WindowStyle Hidden -RedirectStandardOutput (Join-Path $EvidenceDir 'engine-runtime.out.log') -RedirectStandardError (Join-Path $EvidenceDir 'engine-runtime.err.log')
    $procs += $rtProc

    $kieProc = Start-Process -FilePath "$env:JAVA_HOME\bin\java.exe" -ArgumentList @(
        '-jar', $kieJar, '--spring.profiles.active=local',
        "--server.port=8091",
        "--app.runtime.engine-key=$KieKey",
        "--app.runtime.instance-id=reval-kie-1",
        "--app.runtime.control-plane.base-url=http://localhost:8080"
    ) -PassThru -WindowStyle Hidden -RedirectStandardOutput (Join-Path $EvidenceDir 'kie-engine-runtime.out.log') -RedirectStandardError (Join-Path $EvidenceDir 'kie-engine-runtime.err.log')
    $procs += $kieProc

    $gwProc = Start-Process -FilePath "$env:JAVA_HOME\bin\java.exe" -ArgumentList @(
        '-jar', $gwJar, '--spring.profiles.active=local', '--server.port=8088',
        "--app.gateway.static-routes.[NATIVE:$NativeKey]=http://localhost:8081",
        "--app.gateway.static-routes.[APACHE_KIE_DMN:$KieKey]=http://localhost:8091"
    ) -PassThru -WindowStyle Hidden -RedirectStandardOutput (Join-Path $EvidenceDir 'decision-gateway.out.log') -RedirectStandardError (Join-Path $EvidenceDir 'decision-gateway.err.log')
    $procs += $gwProc

    $feProc = Start-Process -FilePath 'cmd.exe' -ArgumentList @('/c', 'npx.cmd ng serve --port 4200 --host 127.0.0.1') -WorkingDirectory $FrontendDir -PassThru -WindowStyle Hidden -RedirectStandardOutput (Join-Path $EvidenceDir 'portal.out.log') -RedirectStandardError (Join-Path $EvidenceDir 'portal.err.log')
    $procs += $feProc

    Write-Output '=== Aguardando readiness dos 5 servicos ==='
    Wait-HttpOk 'Control Plane' 'http://localhost:8080/actuator/health' 50
    Wait-HttpOk 'Engine Runtime' 'http://localhost:8081/actuator/health/liveness' 40
    Wait-HttpOk 'KIE Engine Runtime' 'http://localhost:8091/actuator/health/liveness' 45
    Wait-HttpOk 'Decision Gateway' 'http://localhost:8088/actuator/health' 40
    Wait-HttpOk 'Portal Angular' 'http://localhost:4200/' 60

    $env:EVIDENCE_DIR = $EvidenceDir
    $env:PORTAL_URL = 'http://localhost:4200'
    $env:CONTROL_PLANE_URL = 'http://localhost:8080'
    $env:RUNTIME_NATIVE_URL = 'http://localhost:8081'
    $env:RUNTIME_KIE_URL = 'http://localhost:8091'
    $env:GATEWAY_URL = 'http://localhost:8088'
    $env:REVAL_NATIVE_KEY = $NativeKey
    $env:REVAL_KIE_KEY = $KieKey

    Write-Output '=== Executando cenario full-system (12 fases / US-001..US-030) ==='
    Push-Location $FrontendDir
    try {
        & npx.cmd playwright test --config=playwright.revalidacao.config.ts
        $exitCode = $LASTEXITCODE
    } finally { Pop-Location }

    $reportPath = Join-Path $EvidenceDir 'relatorio-revalidacao.md'
    if (-not (Test-Path $reportPath) -or (Get-Item $reportPath).Length -le 0) {
        throw "Relatorio obrigatorio nao gerado em $reportPath"
    }
    Write-Output "=== Relatorio gerado: $reportPath ==="
    Get-Content $reportPath -Encoding UTF8
}
finally {
    $env:REVAL_WEBHOOK_SECRET = $prevRevalSecret
    $env:SPRING_APPLICATION_JSON = $prevGatewayJson
    $ErrorActionPreference = 'Continue'
    foreach ($p in $procs) {
        if ($p -and -not $p.HasExited) {
            taskkill /PID $p.Id /T /F 2>$null | Out-Null
        }
    }
    Start-Sleep -Seconds 2
    if (-not $ManterInfraAtiva) {
        docker compose -f $ComposeFile down
    }
    $busy = @()
    foreach ($port in @(4200, 8080, 8081, 8088, 8091, 27017, 9092, 8085, 8086)) {
        if (Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue) { $busy += $port }
    }
    if ($busy.Count -eq 0) {
        Write-Output 'ALL_PORTS_FREE'
    } else {
        Write-Output ('BUSY_PORTS=' + ($busy -join ','))
    }
}

if ($exitCode -ne 0) { exit $exitCode }
exit 0
