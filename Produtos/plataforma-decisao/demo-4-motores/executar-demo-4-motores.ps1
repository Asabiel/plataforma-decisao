[CmdletBinding()]
param(
    [int]$TpsPorMotor = 50,
    [int]$DuracaoSegundos = 60,
    [int]$ThreadsPorMotor = 10,
    [string]$JMeterHome = '',
    [switch]$PularJMeter,
    [switch]$ManterNoAr
)

$ErrorActionPreference = 'Stop'
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8

$DemoDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$ProjDir = Split-Path -Parent $DemoDir
$RepoRoot = Split-Path -Parent (Split-Path -Parent $ProjDir)
$BackendDir = Join-Path $ProjDir 'apps\backend'
$FrontendDir = Join-Path $ProjDir 'apps\frontend'
$ComposeFile = Join-Path $RepoRoot 'infra\local\docker-compose.yml'
$ExemplosDir = Join-Path $ProjDir 'exemplos'
$JmxPath = Join-Path $DemoDir 'jmeter\demo-4-motores-50tps.jmx'
$CsvDir = (Join-Path $DemoDir 'jmeter\csv').Replace('\', '/')
$Timestamp = Get-Date -Format 'yyyyMMdd-HHmmss'
$EvidenceDir = Join-Path $ProjDir "evidencias-demo\$Timestamp"
New-Item -ItemType Directory -Path $EvidenceDir -Force | Out-Null

$env:JAVA_HOME = 'C:\Program Files\Java\jdk-25'
$env:Path = "$env:JAVA_HOME\bin;$env:Path"

$NativeSyncKey = 'elegibilidade-credito-pf'
$NativeAsyncKey = 'analise-fraude-transacao'
$DmnSyncKey = 'credito-scorecard-dmn'
$DmnAsyncKey = 'elegibilidade-seguro-dmn'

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
    param([string]$Nome, [string]$Url, [int]$MaxTentativas = 50)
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
    if (-not $jar) {
        throw "JAR nao encontrado em $ModuleDir\target ($Pattern). Execute '.\mvnw.cmd package -DskipTests' em apps\backend."
    }
    return $jar.FullName
}

function Resolve-JMeterBat {
    param([string]$Hint)
    if ($Hint -and (Test-Path (Join-Path $Hint 'bin\jmeter.bat'))) {
        return (Join-Path $Hint 'bin\jmeter.bat')
    }
    $cmd = Get-Command jmeter.bat, jmeter -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($cmd) { return $cmd.Source }
    $defaultPath = Join-Path $env:USERPROFILE 'Downloads\apache-jmeter-5.6.3\bin\jmeter.bat'
    if (Test-Path $defaultPath) { return $defaultPath }
    throw 'JMeter nao encontrado. Informe -JMeterHome <pasta-do-jmeter> ou adicione bin\ ao PATH.'
}

function Resolve-KafkaClientsJar {
    $m2 = Join-Path $env:USERPROFILE '.m2\repository\org\apache\kafka\kafka-clients'
    $jar = Get-ChildItem $m2 -Filter 'kafka-clients-*.jar' -Recurse -ErrorAction SilentlyContinue |
        Where-Object { $_.Name -notmatch 'sources|javadoc|test' } |
        Sort-Object Name -Descending |
        Select-Object -First 1
    if (-not $jar) {
        throw 'kafka-clients-*.jar nao encontrado no ~/.m2/repository. Execute mvnw compile antes.'
    }
    return $jar.FullName
}

function Invoke-ApiJson {
    param([string]$Method, [string]$Url, [string]$Body = '', [hashtable]$ExtraHeaders = @{})
    $headers = @{ 'X-Tenant-Id' = 'default' }
    $sendBody = ($Method -notin @('GET', 'HEAD', 'DELETE')) -and ($Body.Length -gt 0)
    if ($sendBody) { $headers['Content-Type'] = 'application/json' }
    foreach ($k in $ExtraHeaders.Keys) { $headers[$k] = $ExtraHeaders[$k] }
    $params = @{ Uri = $Url; Method = $Method; Headers = $headers; UseBasicParsing = $true }
    if ($sendBody) {
        $params['Body'] = [System.Text.Encoding]::UTF8.GetBytes($Body)
    }
    return Invoke-RestMethod @params
}

function Get-HttpStatusCode {
    param($ErrorRecord)
    try {
        if ($ErrorRecord.Exception.Response) {
            return [int]$ErrorRecord.Exception.Response.StatusCode
        }
    } catch {}
    return 0
}

function Ensure-NativeEnginePublished {
    param([string]$EngineKey)
    $cp = 'http://localhost:8080'
    $engPath = Join-Path $ExemplosDir "$EngineKey\engine.json"
    $draftPath = Join-Path $ExemplosDir "$EngineKey\draft.json"
    $exists = $false
    try {
        Invoke-ApiJson 'GET' "$cp/api/v1/engines/$EngineKey" | Out-Null
        $exists = $true
    } catch {
        if ((Get-HttpStatusCode $_) -ne 404) { throw }
    }
    if (-not $exists) {
        $body = Get-Content $engPath -Raw -Encoding UTF8
        Invoke-ApiJson 'POST' "$cp/api/v1/engines" $body | Out-Null
        Write-Output "  [SEED] Motor NATIVE criado: $EngineKey"
    }
    $hasPublished = $false
    try {
        Invoke-ApiJson 'GET' "$cp/api/v1/engines/$EngineKey/versions/latest" | Out-Null
        $hasPublished = $true
    } catch {
        if ((Get-HttpStatusCode $_) -ne 404) { throw }
    }
    if (-not $hasPublished) {
        $draftObj = Get-Content $draftPath -Raw -Encoding UTF8 | ConvertFrom-Json
        $existingDraft = $null
        try { $existingDraft = Invoke-ApiJson 'GET' "$cp/api/v1/engines/$EngineKey/draft" } catch {
            if ((Get-HttpStatusCode $_) -ne 404) { throw }
        }
        if ($existingDraft -and $null -ne $existingDraft.version) {
            $draftObj | Add-Member -NotePropertyName version -NotePropertyValue $existingDraft.version -Force
        }
        $saved = Invoke-ApiJson 'PUT' "$cp/api/v1/engines/$EngineKey/draft" ($draftObj | ConvertTo-Json -Depth 20)
        $pubBody = @{ expectedDraftVersion = $saved.version; releaseNotes = 'demo-4-motores inicial' } | ConvertTo-Json
        $pub = Invoke-ApiJson 'POST' "$cp/api/v1/engines/$EngineKey/publish" $pubBody @{ 'Idempotency-Key' = "demo-$EngineKey-$([Guid]::NewGuid().ToString('N'))" }
        Write-Output "  [PUB] Motor NATIVE publicado: $EngineKey v$($pub.versionNumber)"
    } else {
        Write-Output "  [OK] Motor NATIVE ja possui versao publicada: $EngineKey"
    }
}

function Ensure-DmnEnginePublished {
    param([string]$EngineKey)
    $cp = 'http://localhost:8080'
    $engPath = Join-Path $ExemplosDir "dmn\$EngineKey\engine.json"
    $dmnPath = Join-Path $ExemplosDir "dmn\$EngineKey\model.dmn"
    $exists = $false
    try {
        Invoke-ApiJson 'GET' "$cp/api/v1/kie-engines/$EngineKey" | Out-Null
        $exists = $true
    } catch {
        if ((Get-HttpStatusCode $_) -ne 404) { throw }
    }
    if (-not $exists) {
        $body = Get-Content $engPath -Raw -Encoding UTF8
        Invoke-ApiJson 'POST' "$cp/api/v1/kie-engines" $body | Out-Null
        Write-Output "  [SEED] Motor DMN criado: $EngineKey"
    }
    $hasPublished = $false
    try {
        Invoke-ApiJson 'GET' "$cp/api/v1/kie-engines/$EngineKey/versions/latest" | Out-Null
        $hasPublished = $true
    } catch {
        if ((Get-HttpStatusCode $_) -ne 404) { throw }
    }
    if (-not $hasPublished) {
        $dmnXml = Get-Content $dmnPath -Raw -Encoding UTF8
        $existingDraft = $null
        try { $existingDraft = Invoke-ApiJson 'GET' "$cp/api/v1/kie-engines/$EngineKey/draft" } catch {
            if ((Get-HttpStatusCode $_) -ne 404) { throw }
        }
        $draftBody = @{ dmnXml = $dmnXml; version = if ($existingDraft) { $existingDraft.version } else { $null } } | ConvertTo-Json -Depth 5
        $saved = Invoke-ApiJson 'PUT' "$cp/api/v1/kie-engines/$EngineKey/draft" $draftBody
        $pubBody = @{ expectedDraftVersion = $saved.version; releaseNotes = 'demo-4-motores inicial' } | ConvertTo-Json
        $pub = Invoke-ApiJson 'POST' "$cp/api/v1/kie-engines/$EngineKey/publish" $pubBody @{ 'Idempotency-Key' = "demo-$EngineKey-$([Guid]::NewGuid().ToString('N'))" }
        Write-Output "  [PUB] Motor DMN publicado: $EngineKey v$($pub.versionNumber)"
    } else {
        Write-Output "  [OK] Motor DMN ja possui versao publicada: $EngineKey"
    }
}

function Wait-SnapshotLoaded {
    param([string]$Nome, [string]$Url)
    for ($i = 0; $i -lt 30; $i++) {
        try {
            $info = Invoke-RestMethod -Uri $Url -UseBasicParsing -TimeoutSec 3
            if ($info.snapshotLoaded -eq $true) {
                Write-Output "  [READY] $Nome (v$($info.activeVersion))"
                return
            }
        } catch {}
        Start-Sleep -Seconds 2
    }
    throw "Snapshot nao carregado em $Nome ($Url)"
}

Write-Output '=== Demo 4 Motores (2 Decision Table + 2 DMN | Sync + Async @ 50 TPS cada) ==='
Ensure-DockerReady

Write-Output '=== Subindo MongoDB 8, Kafka 4.2.2, Kafbat UI (:8085) e Mongo Express (:8086) ==='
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
try {
    # Control Plane (:8080)
    $procs += Start-Process -FilePath "$env:JAVA_HOME\bin\java.exe" -ArgumentList @('-jar', $cpJar, '--spring.profiles.active=local') -PassThru -WindowStyle Hidden -RedirectStandardOutput (Join-Path $EvidenceDir 'control-plane.out.log') -RedirectStandardError (Join-Path $EvidenceDir 'control-plane.err.log')

    # 1. NATIVE Sync (:8081)
    $procs += Start-Process -FilePath "$env:JAVA_HOME\bin\java.exe" -ArgumentList @(
        '-jar', $rtJar, '--spring.profiles.active=local', '--server.port=8081',
        "--app.runtime.engine-key=$NativeSyncKey", '--app.runtime.instance-id=demo-native-sync-1',
        '--app.runtime.control-plane.base-url=http://localhost:8080',
        '--app.async-evaluation.enabled=false'
    ) -PassThru -WindowStyle Hidden -RedirectStandardOutput (Join-Path $EvidenceDir 'native-sync.out.log') -RedirectStandardError (Join-Path $EvidenceDir 'native-sync.err.log')

    # 2. NATIVE Async (:8082)
    $procs += Start-Process -FilePath "$env:JAVA_HOME\bin\java.exe" -ArgumentList @(
        '-jar', $rtJar, '--spring.profiles.active=local', '--server.port=8082',
        "--app.runtime.engine-key=$NativeAsyncKey", '--app.runtime.instance-id=demo-native-async-1',
        '--app.runtime.control-plane.base-url=http://localhost:8080',
        '--app.async-evaluation.enabled=true'
    ) -PassThru -WindowStyle Hidden -RedirectStandardOutput (Join-Path $EvidenceDir 'native-async.out.log') -RedirectStandardError (Join-Path $EvidenceDir 'native-async.err.log')

    # 3. DMN Sync (:8091)
    $procs += Start-Process -FilePath "$env:JAVA_HOME\bin\java.exe" -ArgumentList @(
        '-jar', $kieJar, '--spring.profiles.active=local', '--server.port=8091',
        "--app.runtime.engine-key=$DmnSyncKey", '--app.runtime.instance-id=demo-dmn-sync-1',
        '--app.runtime.control-plane.base-url=http://localhost:8080',
        '--app.async-evaluation.enabled=false'
    ) -PassThru -WindowStyle Hidden -RedirectStandardOutput (Join-Path $EvidenceDir 'dmn-sync.out.log') -RedirectStandardError (Join-Path $EvidenceDir 'dmn-sync.err.log')

    # 4. DMN Async (:8092)
    $procs += Start-Process -FilePath "$env:JAVA_HOME\bin\java.exe" -ArgumentList @(
        '-jar', $kieJar, '--spring.profiles.active=local', '--server.port=8092',
        "--app.runtime.engine-key=$DmnAsyncKey", '--app.runtime.instance-id=demo-dmn-async-1',
        '--app.runtime.control-plane.base-url=http://localhost:8080',
        '--app.async-evaluation.enabled=true'
    ) -PassThru -WindowStyle Hidden -RedirectStandardOutput (Join-Path $EvidenceDir 'dmn-async.out.log') -RedirectStandardError (Join-Path $EvidenceDir 'dmn-async.err.log')

    # Gateway (:8088)
    $procs += Start-Process -FilePath "$env:JAVA_HOME\bin\java.exe" -ArgumentList @(
        '-jar', $gwJar, '--spring.profiles.active=local', '--server.port=8088',
        '--app.gateway.rate-limit-requests-per-second=500',
        "--app.gateway.static-routes.[NATIVE:$NativeSyncKey]=http://localhost:8081",
        "--app.gateway.static-routes.[NATIVE:$NativeAsyncKey]=http://localhost:8082",
        "--app.gateway.static-routes.[APACHE_KIE_DMN:$DmnSyncKey]=http://localhost:8091",
        "--app.gateway.static-routes.[APACHE_KIE_DMN:$DmnAsyncKey]=http://localhost:8092"
    ) -PassThru -WindowStyle Hidden -RedirectStandardOutput (Join-Path $EvidenceDir 'decision-gateway.out.log') -RedirectStandardError (Join-Path $EvidenceDir 'decision-gateway.err.log')

    if ($ManterNoAr -and (Test-Path (Join-Path $FrontendDir 'node_modules'))) {
        $procs += Start-Process -FilePath 'cmd.exe' -ArgumentList @('/c', 'npx.cmd ng serve --port 4200 --host 127.0.0.1') -WorkingDirectory $FrontendDir -PassThru -WindowStyle Hidden -RedirectStandardOutput (Join-Path $EvidenceDir 'portal.out.log') -RedirectStandardError (Join-Path $EvidenceDir 'portal.err.log')
    }

    Write-Output '=== Aguardando readiness dos servicos ==='
    Wait-HttpOk 'Control Plane' 'http://localhost:8080/actuator/health' 55
    Wait-HttpOk 'NATIVE Sync (elegibilidade-credito-pf)' 'http://localhost:8081/actuator/health/liveness' 45
    Wait-HttpOk 'NATIVE Async (analise-fraude-transacao)' 'http://localhost:8082/actuator/health/liveness' 45
    Wait-HttpOk 'DMN Sync (credito-scorecard-dmn)' 'http://localhost:8091/actuator/health/liveness' 50
    Wait-HttpOk 'DMN Async (elegibilidade-seguro-dmn)' 'http://localhost:8092/actuator/health/liveness' 50
    Wait-HttpOk 'Decision Gateway' 'http://localhost:8088/actuator/health' 45

    Write-Output '=== Semeando e publicando os 4 motores (idempotente) ==='
    Ensure-NativeEnginePublished $NativeSyncKey
    Ensure-NativeEnginePublished $NativeAsyncKey
    Ensure-DmnEnginePublished $DmnSyncKey
    Ensure-DmnEnginePublished $DmnAsyncKey

    Write-Output '=== Aguardando snapshots carregados nos 4 runtimes ==='
    Wait-SnapshotLoaded 'NATIVE Sync' 'http://localhost:8081/api/v1/runtime/info'
    Wait-SnapshotLoaded 'NATIVE Async' 'http://localhost:8082/api/v1/runtime/info'
    Wait-SnapshotLoaded 'DMN Sync' 'http://localhost:8091/api/v1/runtime/info'
    Wait-SnapshotLoaded 'DMN Async' 'http://localhost:8092/api/v1/runtime/info'

    if (-not $PularJMeter) {
        $jmeterBat = Resolve-JMeterBat $JMeterHome
        $kafkaJar = Resolve-KafkaClientsJar
        $jtlPath = Join-Path $EvidenceDir 'resultado.jtl'
        $dashDir = Join-Path $EvidenceDir 'dashboard-html'
        $jmeterLog = Join-Path $EvidenceDir 'jmeter.log'
        $throughputMin = $TpsPorMotor * 60

        Write-Output "=== Disparando JMeter: $TpsPorMotor TPS x 4 motores ($($TpsPorMotor * 4) TPS total) por ${DuracaoSegundos}s ==="
        $prevErr = $ErrorActionPreference
        $ErrorActionPreference = 'Continue'
        & $jmeterBat -n -t $JmxPath -l $jtlPath -j $jmeterLog -e -o $dashDir `
            "-Juser.classpath=$kafkaJar" `
            "-JTHROUGHPUT_PER_MIN=$throughputMin" `
            "-JDURATION_SECONDS=$DuracaoSegundos" `
            "-JTHREADS_PER_MOTOR=$ThreadsPorMotor" `
            "-JCSV_DIR=$CsvDir" `
            "-JGW_HOST=localhost" `
            "-JGW_PORT=8088" `
            "-JKAFKA_BOOTSTRAP=localhost:9092"
        $exitCode = $LASTEXITCODE
        $ErrorActionPreference = $prevErr

        if (-not (Test-Path $jtlPath)) { throw "Arquivo JTL nao foi gerado em $jtlPath" }

        Start-Sleep -Seconds 3
        $rows = Import-Csv $jtlPath
        $motorLabels = @(
            'NATIVE_SYNC_elegibilidade-credito-pf',
            'NATIVE_ASYNC_analise-fraude-transacao',
            'DMN_SYNC_credito-scorecard-dmn',
            'DMN_ASYNC_elegibilidade-seguro-dmn'
        )
        $mdLines = @(
            '# Relatório da Demo — 4 Motores (2 Decision Table + 2 DMN | Sync + Async)',
            '',
            "- **Data:** $(Get-Date -Format 'yyyy-MM-dd HH:mm:ss')",
            "- **Alvo:** **$TpsPorMotor TPS por motor** ($($TpsPorMotor * 4) TPS total) por **${DuracaoSegundos}s** ($ThreadsPorMotor threads/motor)",
            "- **Dashboard HTML JMeter:** $dashDir\index.html",
            '',
            '| Motor / Canal | Requests | Erros | Erro (%) | TPS Real | Média (ms) | P95 (ms) | Max (ms) |',
            '| :--- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |'
        )
        $bt = [char]96
        foreach ($lbl in $motorLabels) {
            $subset = @($rows | Where-Object { $_.label -eq $lbl })
            if ($subset.Count -eq 0) { continue }
            $errCount = @($subset | Where-Object { $_.success -ne 'true' }).Count
            $errPct = [Math]::Round(($errCount / $subset.Count) * 100, 2)
            $elapsed = @($subset | ForEach-Object { [double]$_.elapsed } | Sort-Object)
            $avg = [Math]::Round(($elapsed | Measure-Object -Average).Average, 2)
            $p95Idx = [Math]::Min($elapsed.Count - 1, [Math]::Floor($elapsed.Count * 0.95))
            $p95 = [Math]::Round($elapsed[$p95Idx], 2)
            $max = [Math]::Round($elapsed[$elapsed.Count - 1], 2)
            $minTs = ($subset | ForEach-Object { [long]$_.timeStamp } | Measure-Object -Minimum).Minimum
            $maxTs = ($subset | ForEach-Object { [long]$_.timeStamp + [long]$_.elapsed } | Measure-Object -Maximum).Maximum
            $sec = [Math]::Max(1.0, ($maxTs - $minTs) / 1000.0)
            $tps = [Math]::Round($subset.Count / $sec, 2)
            $mdLines += ('| {0}{1}{0} | {2} | {3} | {4}% | {5} | {6} | {7} | {8} |' -f $bt, $lbl, $subset.Count, $errCount, $errPct, $tps, $avg, $p95, $max)
        }

        # Telemetria de execuções no último minuto direto dos 4 runtimes
        $mdLines += ''
        $mdLines += ('## Execuções Confirmadas nos Runtimes ({0}executionsLastMinute{0})' -f $bt)
        $mdLines += ''
        foreach ($rt in @(
            @{ Nome = "NATIVE Sync (${bt}elegibilidade-credito-pf${bt} :8081)"; Url = 'http://localhost:8081/api/v1/runtime/info' },
            @{ Nome = "NATIVE Async (${bt}analise-fraude-transacao${bt} :8082)"; Url = 'http://localhost:8082/api/v1/runtime/info' },
            @{ Nome = "DMN Sync (${bt}credito-scorecard-dmn${bt} :8091)"; Url = 'http://localhost:8091/api/v1/runtime/info' },
            @{ Nome = "DMN Async (${bt}elegibilidade-seguro-dmn${bt} :8092)"; Url = 'http://localhost:8092/api/v1/runtime/info' }
        )) {
            try {
                $info = Invoke-RestMethod -Uri $rt.Url -UseBasicParsing -TimeoutSec 3
                $mdLines += ('- **{0}:** v{1} — {2}executionsLastMinute={3}{2}' -f $rt.Nome, $info.activeVersion, $bt, $info.executionsLastMinute)
            } catch {}
        }

        $resumoPath = Join-Path $EvidenceDir 'resumo-demo.md'
        [System.IO.File]::WriteAllText($resumoPath, ($mdLines -join "`n") + "`n", (New-Object System.Text.UTF8Encoding($false)))
        Write-Output "=== Resumo gerado: $resumoPath ==="
        Get-Content $resumoPath -Encoding UTF8
    }

    if ($ManterNoAr) {
        Write-Output ''
        Write-Output '=== Ambiente mantido NO AR (-ManterNoAr) ==='
        Write-Output '  Control Plane:  http://localhost:8080/actuator/health'
        Write-Output '  Gateway:        http://localhost:8088/api/v1/gateway/routes'
        Write-Output '  Kafbat UI:      http://localhost:8085'
        Write-Output '  Mongo Express:  http://localhost:8086'
        Write-Output '  Portal Angular: http://localhost:4200 (se node_modules presente)'
        Write-Output "  Logs/Evidencias: $EvidenceDir"
    }
}
finally {
    if (-not $ManterNoAr) {
        $ErrorActionPreference = 'Continue'
        foreach ($p in $procs) {
            if ($p -and -not $p.HasExited) {
                taskkill /PID $p.Id /T /F 2>$null | Out-Null
            }
        }
        Start-Sleep -Seconds 2
        docker compose -f $ComposeFile down
        $busy = @()
        foreach ($port in @(4200, 8080, 8081, 8082, 8088, 8091, 8092, 27017, 9092, 8085, 8086)) {
            if (Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue) { $busy += $port }
        }
        if ($busy.Count -eq 0) {
            Write-Output 'ALL_PORTS_FREE'
        } else {
            Write-Output ('BUSY_PORTS=' + ($busy -join ','))
        }
    }
}

if ($exitCode -ne 0) { exit $exitCode }
exit 0
