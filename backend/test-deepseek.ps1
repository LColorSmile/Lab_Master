param(
    [string]$KeyFile = (Join-Path $PSScriptRoot '.secrets\deepseek.key')
)

$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Net.Http

$key = [Environment]::GetEnvironmentVariable('DEEPSEEK_API_KEY', 'Process')
if ([string]::IsNullOrWhiteSpace($key) -and (Test-Path -LiteralPath $KeyFile)) {
    $key = [System.IO.File]::ReadAllText((Resolve-Path -LiteralPath $KeyFile)).Trim()
}
if ([string]::IsNullOrWhiteSpace($key) -or -not $key.StartsWith('sk-') -or $key.Length -lt 20) {
    Write-Error '未找到有效的 DeepSeek 密钥。请设置 DEEPSEEK_API_KEY，或将密钥单独保存在 backend\.secrets\deepseek.key。'
    exit 1
}

$client = [System.Net.Http.HttpClient]::new()
$content = $null
$client.Timeout = [TimeSpan]::FromSeconds(45)
$client.DefaultRequestHeaders.Authorization = [System.Net.Http.Headers.AuthenticationHeaderValue]::new('Bearer', $key)
$body = @{
    model = 'deepseek-flash'
    messages = @(@{ role = 'user'; content = '只回答：连接成功' })
    thinking = @{ type = 'disabled' }
    max_tokens = 128
    stream = $false
} | ConvertTo-Json -Depth 5 -Compress
$content = [System.Net.Http.StringContent]::new($body, [System.Text.Encoding]::UTF8, 'application/json')
$timer = [System.Diagnostics.Stopwatch]::StartNew()

try {
    $response = $client.PostAsync('https://api.deepseek.com/v1/chat/completions', $content).GetAwaiter().GetResult()
    $result = $response.Content.ReadAsStringAsync().GetAwaiter().GetResult()
    $timer.Stop()
    Write-Output "DeepSeek HTTP $([int]$response.StatusCode)，耗时 $($timer.Elapsed.TotalSeconds.ToString('F1')) 秒"
    if (-not $response.IsSuccessStatusCode) {
        $safeError = $result.Replace($key, '[REDACTED]')
        Write-Output "接口错误：$($safeError.Substring(0, [Math]::Min(300, $safeError.Length)))"
        exit 1
    }
    $data = $result | ConvertFrom-Json
    $answer = [string]$data.choices[0].message.content
    if ([string]::IsNullOrWhiteSpace($answer)) { throw '接口返回成功，但没有模型回答。' }
    Write-Output "模型回答：$($answer.Substring(0, [Math]::Min(100, $answer.Length)))"
} catch {
    $timer.Stop()
    Write-Output "调用失败：$($_.Exception.GetBaseException().Message.Replace($key, '[REDACTED]'))"
    exit 1
} finally {
    if ($null -ne $content) { $content.Dispose() }
    $client.Dispose()
}
