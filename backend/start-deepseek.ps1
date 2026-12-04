$ErrorActionPreference = 'Stop'
$keyFile = Join-Path $PSScriptRoot '.secrets\deepseek.key'
$key = [Environment]::GetEnvironmentVariable('DEEPSEEK_API_KEY', 'Process')
if ([string]::IsNullOrWhiteSpace($key) -and (Test-Path -LiteralPath $keyFile)) {
    $key = [System.IO.File]::ReadAllText((Resolve-Path -LiteralPath $keyFile)).Trim()
}
if ([string]::IsNullOrWhiteSpace($key) -or -not $key.StartsWith('sk-') -or $key.Length -lt 20) {
    Write-Error '未找到有效的 DeepSeek 密钥。请设置 DEEPSEEK_API_KEY，或将密钥单独保存在 backend\.secrets\deepseek.key。'
    exit 1
}

$java = Join-Path $env:USERPROFILE '.jdks\ms-17.0.16\bin\java.exe'
$jar = Join-Path $PSScriptRoot 'target\lab-equipment-1.0.0.jar'
if (-not (Test-Path -LiteralPath $java)) { throw '未找到本机 JDK 17。' }
if (-not (Test-Path -LiteralPath $jar)) { throw '未找到后端 JAR，请先构建项目。' }

$env:DEEPSEEK_API_KEY = $key
Push-Location $PSScriptRoot
try {
    & $java -jar $jar
    exit $LASTEXITCODE
} finally {
    Pop-Location
    Remove-Item Env:DEEPSEEK_API_KEY -ErrorAction SilentlyContinue
}
