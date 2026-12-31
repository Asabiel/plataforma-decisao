[CmdletBinding()]
param(
    [switch]$ManterNoAr,
    [switch]$Regressao,
    [switch]$RecompilarBackend
)

$ErrorActionPreference = 'Stop'
if ($Regressao -and $ManterNoAr) {
    throw 'Nao combine -Regressao com -ManterNoAr.'
}
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8

$DemoDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$ProjDir = Split-Path -Parent (Split-Path -Parent $DemoDir)
$RepoRoot = Split-Path -Parent (Split-Path -Parent $ProjDir)
$BackendDir = Join-Path $ProjDir 'apps\backend'
$FrontendDir = Join-Path $ProjDir 'apps\frontend'
$ComposeFile = Join-Path $RepoRoot 'infra\local\docker-compose.yml'
$Timestamp = Get-Date -Format 'yyyyMMdd-HHmmss'
$EvidenceDir = Join-Path $ProjDir "evidencias-demo\categoria-2-$Timestamp"
$VideoTmpDir = Join-Path $EvidenceDir 'playwright-tmp'
New-Item -ItemType Directory -Path $EvidenceDir -Force | Out-Null

$env:JAVA_HOME = 'C:\Program Files\Java\jdk-25'
$env:Path = "$env:JAVA_HOME\bin;$env:Path"

$CoexKey = 'demo-cat2-coexistencia'
$ScorecardKey = 'demo-cat2-scorecard-dmn'
$PortalUrl = 'http://127.0.0.1:4200'

function Read-DecisaoAmbiente {
    Write-Host 'Demo Categoria 2 concluida. Deseja parar o ambiente ou mantê-lo rodando?'
    $arquivo = $null
    if ([Console]::IsInputRedirected) {
        $arquivo = Join-Path $EvidenceDir 'decisao-ambiente.txt'
        New-Item -ItemType File -Path $arquivo -Force | Out-Null
        Write-Host "Aguardando 'parar' ou 'manter' em $arquivo"
    }
    do {
        if ($arquivo) {
            Start-Sleep -Seconds 2
            $resposta = Get-Content -LiteralPath $arquivo -Raw -ErrorAction SilentlyContinue
        } else {
            $resposta = Read-Host 'Digite parar ou manter'
        }
    } until ($resposta -and $resposta.Trim() -in @('parar', 'manter'))
    return $resposta.Trim()
}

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
    param([string]$Nome, [string]$Url, [int]$MaxTentativas = 55)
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
    $jar = Get-ChildItem (Join-Path $ModuleDir 'target') -Filter $Pattern -ErrorAction SilentlyContinue |
        Where-Object { $_.Name -notmatch 'plain|sources|javadoc' } |
        Select-Object -First 1
    if (-not $jar) { return $null }
    return $jar.FullName
}

if (-not (Test-Path -LiteralPath (Join-Path $FrontendDir 'node_modules\.bin\ng.cmd'))) {
    throw "Dependencias do Portal ausentes. Execute 'npm ci' em $FrontendDir."
}

$cpJar = Find-ExecutableJar (Join-Path $BackendDir 'control-plane') 'control-plane-*.jar'
$rtJar = Find-ExecutableJar (Join-Path $BackendDir 'engine-runtime') 'engine-runtime-*.jar'
$kieJar = Find-ExecutableJar (Join-Path $BackendDir 'kie-engine-runtime') 'kie-engine-runtime-*.jar'
if ($RecompilarBackend -or -not $cpJar -or -not $rtJar -or -not $kieJar) {
    Write-Output '=== Empacotando modulos backend (control-plane, engine-runtime, kie-engine-runtime) ==='
    Push-Location $BackendDir
    try {
        & .\mvnw.cmd -pl control-plane,engine-runtime,kie-engine-runtime -am package -DskipTests
        if ($LASTEXITCODE -ne 0) { throw 'Falha ao empacotar JARs backend.' }
    } finally { Pop-Location }
    $cpJar = Find-ExecutableJar (Join-Path $BackendDir 'control-plane') 'control-plane-*.jar'
    $rtJar = Find-ExecutableJar (Join-Path $BackendDir 'engine-runtime') 'engine-runtime-*.jar'
    $kieJar = Find-ExecutableJar (Join-Path $BackendDir 'kie-engine-runtime') 'kie-engine-runtime-*.jar'
}

Write-Output '=== Demo Categoria 2 — Motores Apache KIE DMN (VAR-02.1 a VAR-02.5) ==='
Ensure-DockerReady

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

$procs = @()
$exitCode = 0
$deveParar = $true

try {
    $cpProc = Start-Process -FilePath "$env:JAVA_HOME\bin\java.exe" `
        -ArgumentList @('-jar', $cpJar, '--spring.profiles.active=local') `
        -PassThru -WindowStyle Hidden `
        -RedirectStandardOutput (Join-Path $EvidenceDir 'control-plane.out.log') `
        -RedirectStandardError (Join-Path $EvidenceDir 'control-plane.err.log')
    $procs += $cpProc

    $rtNativeProc = Start-Process -FilePath "$env:JAVA_HOME\bin\java.exe" `
        -ArgumentList @(
            '-jar', $rtJar, '--spring.profiles.active=local',
            '--server.port=8081',
            "--app.runtime.engine-key=$CoexKey",
            '--app.runtime.instance-id=demo-cat2-coex-nativo-1',
            '--app.runtime.control-plane.base-url=http://localhost:8080'
        ) `
        -PassThru -WindowStyle Hidden `
        -RedirectStandardOutput (Join-Path $EvidenceDir 'engine-runtime-coex.out.log') `
        -RedirectStandardError (Join-Path $EvidenceDir 'engine-runtime-coex.err.log')
    $procs += $rtNativeProc

    $kieCoexProc = Start-Process -FilePath "$env:JAVA_HOME\bin\java.exe" `
        -ArgumentList @(
            '-jar', $kieJar, '--spring.profiles.active=local',
            '--server.port=8091',
            "--app.runtime.engine-key=$CoexKey",
            '--app.runtime.instance-id=demo-cat2-coex-dmn-1',
            '--app.runtime.control-plane.base-url=http://localhost:8080'
        ) `
        -PassThru -WindowStyle Hidden `
        -RedirectStandardOutput (Join-Path $EvidenceDir 'kie-runtime-coex.out.log') `
        -RedirectStandardError (Join-Path $EvidenceDir 'kie-runtime-coex.err.log')
    $procs += $kieCoexProc

    $kieScoreProc = Start-Process -FilePath "$env:JAVA_HOME\bin\java.exe" `
        -ArgumentList @(
            '-jar', $kieJar, '--spring.profiles.active=local',
            '--server.port=8092',
            "--app.runtime.engine-key=$ScorecardKey",
            '--app.runtime.instance-id=demo-cat2-scorecard-1',
            '--app.runtime.control-plane.base-url=http://localhost:8080'
        ) `
        -PassThru -WindowStyle Hidden `
        -RedirectStandardOutput (Join-Path $EvidenceDir 'kie-runtime-scorecard.out.log') `
        -RedirectStandardError (Join-Path $EvidenceDir 'kie-runtime-scorecard.err.log')
    $procs += $kieScoreProc

    $feProc = Start-Process -FilePath 'cmd.exe' `
        -ArgumentList @('/c', 'npx.cmd ng serve --port 4200 --host 127.0.0.1 --proxy-config proxy.conf.json') `
        -WorkingDirectory $FrontendDir -PassThru -WindowStyle Hidden `
        -RedirectStandardOutput (Join-Path $EvidenceDir 'portal.out.log') `
        -RedirectStandardError (Join-Path $EvidenceDir 'portal.err.log')
    $procs += $feProc

    Write-Output '=== Aguardando readiness dos servicos ==='
    Wait-HttpOk 'Control Plane' 'http://localhost:8080/actuator/health' 50
    Wait-HttpOk 'Engine Runtime Coex (:8081)' 'http://localhost:8081/actuator/health/liveness' 45
    Wait-HttpOk 'KIE Runtime Coex (:8091)' 'http://localhost:8091/actuator/health/liveness' 50
    Wait-HttpOk 'KIE Runtime Scorecard (:8092)' 'http://localhost:8092/actuator/health/liveness' 50
    Wait-HttpOk 'Portal Angular (:4200)' "$PortalUrl/" 60

    $env:EVIDENCE_DIR = $EvidenceDir
    $env:PLAYWRIGHT_VIDEO_DIR = $VideoTmpDir
    $env:PORTAL_URL = $PortalUrl
    $env:CONTROL_PLANE_URL = 'http://localhost:8080'
    $env:RUNTIME_NATIVE_URL = 'http://localhost:8081'
    $env:RUNTIME_KIE_COEX_URL = 'http://localhost:8091'
    $env:RUNTIME_KIE_SCORECARD_URL = 'http://localhost:8092'

    Write-Output '=== Executando cenarios VAR-02.1 a VAR-02.5 ==='
    Push-Location $FrontendDir
    try {
        & npx.cmd playwright test --config=playwright.demo-cat2.config.ts
        $exitCode = $LASTEXITCODE
    } finally { Pop-Location }

    $webm = Get-ChildItem $VideoTmpDir -Recurse -Filter '*.webm' -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($webm) {
        Copy-Item -Path $webm.FullName -Destination (Join-Path $EvidenceDir 'navegacao-demo-categoria-2.webm') -Force
    }
    Remove-Item -Path $VideoTmpDir -Recurse -Force -ErrorAction SilentlyContinue

    $reportPath = Join-Path $EvidenceDir 'relatorio-demo-categoria-2.md'
    if (Test-Path $reportPath) {
        Write-Output ''
        Write-Output "=== Relatorio gerado: $reportPath ==="
        Get-Content $reportPath -Encoding UTF8
    } else {
        throw "Relatorio obrigatorio nao gerado em $reportPath"
    }

    if (-not $Regressao -and $exitCode -eq 0) {
        Start-Process "$PortalUrl/kie-engines/$ScorecardKey" | Out-Null
        if ($ManterNoAr) {
            $deveParar = $false
            Write-Output "Ambiente mantido no ar (-ManterNoAr). Confira em $PortalUrl/kie-engines/$ScorecardKey"
        } else {
            $decisao = Read-DecisaoAmbiente
            $deveParar = ($decisao -eq 'parar')
        }
    }
}
finally {
    if ($deveParar) {
        $ErrorActionPreference = 'Continue'
        foreach ($p in $procs) {
            if ($p -and -not $p.HasExited) {
                taskkill /PID $p.Id /T /F 2>$null | Out-Null
            }
        }
        Start-Sleep -Seconds 2
        docker compose -f $ComposeFile down
        $busy = @()
        foreach ($port in @(4200, 8080, 8081, 8091, 8092, 27017, 9092, 8085, 8086)) {
            if (Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue) { $busy += $port }
        }
        if ($busy.Count -eq 0) {
            Write-Output 'ALL_PORTS_FREE'
        } else {
            Write-Output ('BUSY_PORTS=' + ($busy -join ','))
        }
    } else {
        Write-Output "Servicos ativos para conferencia: Portal=$PortalUrl | CP=http://localhost:8080 | NATIVE=:8081 | KIE=:8091/:8092"
    }
}

if ($exitCode -ne 0) { exit $exitCode }
exit 0
