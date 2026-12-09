@echo off
setlocal DisableDelayedExpansion
pushd "%~dp0" || exit /b 1

set "NRO_ADMIN_LAUNCHER=%~f0"
powershell.exe -NoLogo -NoProfile -Command "$body = (Get-Content -LiteralPath $env:NRO_ADMIN_LAUNCHER -Raw) -split '(?m)^:POWERSHELL\r?$', 2; & ([scriptblock]::Create($body[1]))"
set "NRO_ADMIN_EXIT=%ERRORLEVEL%"
popd
exit /b %NRO_ADMIN_EXIT%

:POWERSHELL
$ErrorActionPreference = 'Stop'

$requiredFiles = @(
    'Config.properties',
    'nro-admin.jar',
    'nro-admin-lib/mysql-connector-java-5.1.49.jar'
)
foreach ($path in $requiredFiles) {
    if (-not (Test-Path -LiteralPath $path -PathType Leaf)) {
        throw "Missing file: $path"
    }
}
if (-not (Test-Path -LiteralPath 'data' -PathType Container)) {
    throw 'Missing game data directory.'
}

$java = Get-Command java.exe -CommandType Application -ErrorAction SilentlyContinue |
    Select-Object -First 1
if ($null -eq $java) {
    throw 'Install JDK 17 or newer and add java.exe to PATH.'
}
$version = & {
    $ErrorActionPreference = 'Continue'
    & $java.Source -version 2>&1 | Out-String
}
$javaMajor = [regex]::Match($version, '\bversion\s+"?([0-9]+)')
if (-not $javaMajor.Success -or [int]$javaMajor.Groups[1].Value -lt 17) {
    throw 'JDK 17 or newer is required. Check java -version.'
}

$token = $env:NRO_ADMIN_TOKEN
if ([string]::IsNullOrEmpty($token)) {
    $masked = Read-Host 'Nhap admin token (toi thieu 16 chu cai hoac chu so)' -AsSecureString
    $buffer = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($masked)
    try {
        $token = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($buffer)
    } finally {
        [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($buffer)
        $masked.Dispose()
    }
}
if ($token -cnotmatch '\A[A-Za-z0-9]{16,}\z') {
    throw 'NRO_ADMIN_TOKEN must contain at least 16 ASCII letters or digits.'
}

$launch = New-Object System.Diagnostics.ProcessStartInfo
$launch.FileName = $java.Source
$launch.Arguments = '-server -Dfile.encoding=UTF-8 -cp "nro-admin.jar;nro-admin-lib/mysql-connector-java-5.1.49.jar;nro-admin-lib/*" nro.models.server.ServerManager'
$launch.WorkingDirectory = (Get-Location).Path
$launch.UseShellExecute = $false
$launch.EnvironmentVariables['NRO_ADMIN_TOKEN'] = $token
Remove-Variable token

$process = [System.Diagnostics.Process]::Start($launch)
try {
    $process.WaitForExit()
    exit $process.ExitCode
} finally {
    $process.Dispose()
}
