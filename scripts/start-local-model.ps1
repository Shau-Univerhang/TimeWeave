param(
    [Parameter(Mandatory)][string]$ModelDir,
    [string]$Adb = 'adb.exe',
    [string]$Serial = 'emulator-5580',
    [switch]$Stop
)
$ErrorActionPreference = 'Stop'
$dir = (Resolve-Path -LiteralPath $ModelDir).Path
$server = (Resolve-Path -LiteralPath (Join-Path $dir 'cpu\llama-server.exe')).Path
$model = Join-Path $dir 'qwen.gguf'
$running = Get-Process -Name llama-server -ErrorAction SilentlyContinue |
    Where-Object { $_.Path -eq $server }
if ($Stop) {
    & $Adb -s $Serial reverse --remove tcp:18765
    if ($running) { $running | Stop-Process }
    return
}
if (!$running) {
    if ((Get-FileHash -LiteralPath $model).Hash -ne '9465E63A22ADD5354D9BB4B99E90117043C7124007664907259BD16D043BB031') {
        throw 'Expected Qwen3-0.6B-Q8_0.gguf. Check the model hash.'
    }
    $running = Start-Process -FilePath $server -WorkingDirectory $dir -WindowStyle Hidden -PassThru -ArgumentList @(
        '-m','qwen.gguf','--host','127.0.0.1','--port','18765','-c','2048','-t','6','-np','1','--no-webui','--reasoning','off'
    )
}
for ($i = 0; $i -lt 25; $i++) {
    if ($running.HasExited) { throw 'llama-server exited.' }
    try {
        $health = Invoke-RestMethod 'http://127.0.0.1:18765/health' -TimeoutSec 2
        if ($health.status -eq 'ok') { break }
    } catch { Start-Sleep -Seconds 1 }
}
if ($health.status -ne 'ok') { throw 'Local model unavailable.' }
& $Adb -s $Serial reverse tcp:18765 tcp:18765
if ($LASTEXITCODE -ne 0) { throw 'Connect your test device first.' }
Write-Output "TimeWeave local model ready on $Serial."
