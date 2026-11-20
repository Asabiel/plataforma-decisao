<#
.SYNOPSIS
    Verifica pré-requisitos locais de ferramentas e disponibilidade de portas.
.DESCRIPTION
    Script somente-leitura para diagnóstico rápido antes de subir o ambiente local.
#>
[CmdletBinding()]
param()

$ErrorActionPreference = 'Continue'

function Test-ToolVersion {
    param(
        [string]$Name,
        [string]$Executable,
        [string]$Arguments,
        [string]$Requirement
    )
    $cmd = Get-Command $Executable -ErrorAction SilentlyContinue
    if (-not $cmd) {
        return [PSCustomObject]@{
            Ferramenta = $Name
            Status     = 'AUSENTE'
            Detalhe    = "Comando '$Executable' nao encontrado no PATH"
            Esperado   = $Requirement
        }
    }

    try {
        $targetExe = if ($Executable -match '[\s\\]') { "`"$Executable`"" } else { $Executable }
        $psi = New-Object System.Diagnostics.ProcessStartInfo
        $psi.FileName = 'cmd.exe'
        $psi.Arguments = "/d /s /c `"$targetExe $Arguments`""
        $psi.RedirectStandardOutput = $true
        $psi.RedirectStandardError = $true
        $psi.UseShellExecute = $false
        $psi.CreateNoWindow = $true

        $proc = [System.Diagnostics.Process]::Start($psi)
        $stdout = $proc.StandardOutput.ReadToEnd()
        $stderr = $proc.StandardError.ReadToEnd()
        $proc.WaitForExit()

        $combined = ($stdout + "`n" + $stderr) -split "`r?`n" | Where-Object { $_.Trim() -ne '' } | Select-Object -First 1
        if ($proc.ExitCode -eq 0 -and -not [string]::IsNullOrWhiteSpace($combined)) {
            return [PSCustomObject]@{
                Ferramenta = $Name
                Status     = 'OK'
                Detalhe    = $combined.Trim()
                Esperado   = $Requirement
            }
        }

        return [PSCustomObject]@{
            Ferramenta = $Name
            Status     = 'ERRO'
            Detalhe    = $(if ($combined) { $combined.Trim() } else { "Exit code $($proc.ExitCode)" })
            Esperado   = $Requirement
        }
    } catch {
        return [PSCustomObject]@{
            Ferramenta = $Name
            Status     = 'ERRO'
            Detalhe    = $_.Exception.Message
            Esperado   = $Requirement
        }
    }
}

Write-Host "`n=== Verificacao de Ferramentas Locais ===" -ForegroundColor Cyan

$javaTool = Test-ToolVersion -Name 'Java (PATH)' -Executable 'java' -Arguments '-version' -Requirement 'JDK 25 LTS'
$mavenTool = Test-ToolVersion -Name 'Maven' -Executable 'mvn' -Arguments '-version' -Requirement '3.9+ (ou mvnw)'
$dockerTool = Test-ToolVersion -Name 'Docker' -Executable 'docker' -Arguments '--version' -Requirement 'Docker Engine ativo'
$composeTool = Test-ToolVersion -Name 'Docker Compose' -Executable 'docker' -Arguments 'compose version' -Requirement 'v2+'

$tools = @(
    (Test-ToolVersion -Name 'Git' -Executable 'git' -Arguments '--version' -Requirement '2.40+'),
    $javaTool,
    $mavenTool,
    (Test-ToolVersion -Name 'Node.js' -Executable 'node' -Arguments '-v' -Requirement '22 LTS+'),
    (Test-ToolVersion -Name 'npm' -Executable 'npm' -Arguments '-v' -Requirement '10+'),
    (Test-ToolVersion -Name 'Angular CLI' -Executable 'ng' -Arguments 'version' -Requirement '22+ (ou npx)'),
    $dockerTool,
    $composeTool
)

$tools | Format-Table -AutoSize

# Verificar alinhamento Java 25 vs JAVA_HOME
Write-Host "=== Verificacao Java 25 e JAVA_HOME ===" -ForegroundColor Cyan
if ($javaTool.Status -eq 'OK' -and ($javaTool.Detalhe -notmatch '"25')) {
    Write-Host "[ATENCAO] O Java no PATH nao e Java 25: $($javaTool.Detalhe)" -ForegroundColor Yellow
} elseif ($javaTool.Status -eq 'OK') {
    Write-Host "[OK] Java no PATH e 25 LTS: $($javaTool.Detalhe)" -ForegroundColor Green
}

if ([string]::IsNullOrWhiteSpace($env:JAVA_HOME)) {
    Write-Host "[ATENCAO] Variavel JAVA_HOME nao esta definida." -ForegroundColor Yellow
} else {
    Write-Host "JAVA_HOME atual: $env:JAVA_HOME"
    $javaHomeExe = Join-Path $env:JAVA_HOME "bin\java.exe"
    if (Test-Path $javaHomeExe) {
        $jhCheck = Test-ToolVersion -Name 'JAVA_HOME' -Executable $javaHomeExe -Arguments '-version' -Requirement 'JDK 25 LTS'
        if ($jhCheck.Detalhe -notmatch '"25') {
            Write-Host "[ATENCAO] JAVA_HOME aponta para ($($jhCheck.Detalhe)), diferente de Java 25. Maven/Gradle usam JAVA_HOME!" -ForegroundColor Yellow
        } else {
            Write-Host "[OK] JAVA_HOME aponta para Java 25." -ForegroundColor Green
        }
    } else {
        Write-Host "[ATENCAO] Nao foi encontrado bin\java.exe em JAVA_HOME." -ForegroundColor Yellow
    }
}

# Verificar se daemon do Docker responde
Write-Host "`n=== Status do Docker Daemon ===" -ForegroundColor Cyan
if ($dockerTool.Status -eq 'OK') {
    $dockerDaemon = Test-ToolVersion -Name 'Docker Daemon' -Executable 'docker' -Arguments 'info --format "{{.ServerVersion}}"' -Requirement 'Ativo'
    if ($dockerDaemon.Status -eq 'OK') {
        Write-Host "[OK] Docker daemon esta ativo (ServerVersion: $($dockerDaemon.Detalhe))." -ForegroundColor Green
    } else {
        Write-Host "[ATENCAO] Docker CLI instalado, mas daemon nao respondeu ($($dockerDaemon.Detalhe)). Inicie o Docker Desktop." -ForegroundColor Yellow
    }
} else {
    Write-Host "[AUSENTE] Docker CLI nao encontrado no PATH." -ForegroundColor Yellow
}

# Verificar disponibilidade das portas locais
Write-Host "`n=== Disponibilidade de Portas Locais ===" -ForegroundColor Cyan
$ports = @(
    @{ Port = 27017; Service = 'MongoDB 8' },
    @{ Port = 9092;  Service = 'Apache Kafka 4 KRaft' },
    @{ Port = 8085;  Service = 'Kafbat Kafka UI' },
    @{ Port = 8086;  Service = 'Mongo Express' },
    @{ Port = 8080;  Service = 'Backend Spring Boot' },
    @{ Port = 4200;  Service = 'Frontend Angular' }
)

$portReport = foreach ($entry in $ports) {
    $inUse = Get-NetTCPConnection -LocalPort $entry.Port -State Listen -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($inUse) {
        [PSCustomObject]@{
            Porta   = $entry.Port
            Servico = $entry.Service
            Estado  = 'EM USO'
            PID     = $inUse.OwningProcess
        }
    } else {
        [PSCustomObject]@{
            Porta   = $entry.Port
            Servico = $entry.Service
            Estado  = 'LIVRE'
            PID     = '-'
        }
    }
}

$portReport | Format-Table -AutoSize
