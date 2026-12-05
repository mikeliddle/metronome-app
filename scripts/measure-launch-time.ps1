param(
    [ValidateRange(1, 10000)]
    [int]$Count = 100,

    [string]$Serial,

    [string]$Package = 'fyi.mllab.metronome.debug'
)

$ErrorActionPreference = 'Stop'
$adbCommand = Get-Command adb -ErrorAction Stop
$adbPath = $adbCommand.Source
$adbPrefix = @()

if ($Serial) {
    $adbPrefix = @('-s', $Serial)
    $deviceState = & $adbPath @adbPrefix get-state 2>&1
    if ($LASTEXITCODE -ne 0 -or ($deviceState -join '').Trim() -ne 'device') {
        throw "ADB device '$Serial' is not available or is not authorized: $($deviceState -join ' ')"
    }
}
else {
    $devices = @(& $adbPath devices 2>&1 | Select-Object -Skip 1 | Where-Object { $_ -match '^\S+\s+device$' })
    if ($devices.Count -ne 1) {
        throw "Expected exactly one authorized ADB device, found $($devices.Count). Specify -Serial when multiple devices are connected."
    }
    $Serial = ($devices[0] -split '\s+')[0]
    $adbPrefix = @('-s', $Serial)
}

function Invoke-Adb {
    param([string[]]$Arguments)

    $allArguments = @($script:adbPrefix) + $Arguments
    $output = & $script:adbPath @allArguments 2>&1
    if ($LASTEXITCODE -ne 0) {
        throw "adb $($Arguments -join ' ') failed: $($output -join ' ')"
    }
    return $output
}

function Invoke-AdbLaunch {
    param([string[]]$Arguments)

    $argumentString = (@($script:adbPrefix) + $Arguments) -join ' '
    $stdoutPath = Join-Path ([System.IO.Path]::GetTempPath()) "metronome-adb-$PID-$([Guid]::NewGuid().ToString('N')).out"
    $stderrPath = Join-Path ([System.IO.Path]::GetTempPath()) "metronome-adb-$PID-$([Guid]::NewGuid().ToString('N')).err"
    $process = $null

    try {
        $process = Start-Process -FilePath $script:adbPath -ArgumentList $argumentString -RedirectStandardOutput $stdoutPath -RedirectStandardError $stderrPath -PassThru -NoNewWindow
        if (-not $process.WaitForExit(15000)) {
            Stop-Process -Id $process.Id
            $process.WaitForExit()
            throw "adb $($Arguments -join ' ') timed out after 15 seconds."
        }

        $stdout = Get-Content -LiteralPath $stdoutPath -Raw -ErrorAction SilentlyContinue
        $stderr = Get-Content -LiteralPath $stderrPath -Raw -ErrorAction SilentlyContinue
        if ($process.ExitCode -ne 0 -and $stdout -notmatch '(?m)^Status:\s*ok\s*$') {
            throw "adb $($Arguments -join ' ') failed: $stdout $stderr"
        }
        return $stdout -split '\r?\n'
    }
    finally {
        if ($process -and -not $process.HasExited) {
            Stop-Process -Id $process.Id
            $process.WaitForExit()
        }
        Remove-Item -LiteralPath $stdoutPath, $stderrPath -Force -ErrorAction SilentlyContinue
    }
}

function Get-Distribution {
    param([int[]]$Values)

    $sorted = @($Values | Sort-Object)
    $middle = [int][Math]::Floor($sorted.Count / 2)
    if ($sorted.Count % 2 -eq 0) {
        $median = ($sorted[$middle - 1] + $sorted[$middle]) / 2
    }
    else {
        $median = $sorted[$middle]
    }

    $p90Index = [int][Math]::Ceiling(0.90 * $sorted.Count) - 1
    $p95Index = [int][Math]::Ceiling(0.95 * $sorted.Count) - 1
    $p99Index = [int][Math]::Ceiling(0.99 * $sorted.Count) - 1
    $measure = $Values | Measure-Object -Average -Minimum -Maximum
    return [pscustomobject]@{
        Median = $median
        Mean = $measure.Average
        P90 = $sorted[$p90Index]
        P95 = $sorted[$p95Index]
        P99 = $sorted[$p99Index]
        Minimum = $measure.Minimum
        Maximum = $measure.Maximum
    }
}

$launcherLines = @(Invoke-Adb @('shell', 'cmd', 'package', 'resolve-activity', '--brief', $Package))
$launcher = $launcherLines | Where-Object { $_ -match "^$([regex]::Escape($Package))/" } | Select-Object -First 1
if (-not $launcher) {
    throw "Could not resolve a launcher activity for package '$Package'. Is it installed?"
}

$usableTimes = [System.Collections.Generic.List[int]]::new()
$activityTimes = [System.Collections.Generic.List[int]]::new()
$failures = [System.Collections.Generic.List[string]]::new()
$logPath = Join-Path ([System.IO.Path]::GetTempPath()) "metronome-launch-$PID.log"
$logErrorPath = Join-Path ([System.IO.Path]::GetTempPath()) "metronome-launch-$PID.err"
$logcatProcess = $null

try {
    $logcatArguments = '-s "{0}" logcat -v brief -s Metronome:I' -f $Serial
    $logcatProcess = Start-Process -FilePath $adbPath -ArgumentList $logcatArguments -RedirectStandardOutput $logPath -RedirectStandardError $logErrorPath -PassThru -WindowStyle Hidden
    Start-Sleep -Milliseconds 250
    if ($logcatProcess.HasExited) {
        throw "Could not start the ADB logcat monitor: $(Get-Content -LiteralPath $logErrorPath -Raw -ErrorAction SilentlyContinue)"
    }

    for ($iteration = 1; $iteration -le $Count; $iteration++) {
        $probe = [Guid]::NewGuid().ToString('N')
        try {
            Invoke-Adb @('shell', 'am', 'force-stop', $Package) | Out-Null

            $timer = [System.Diagnostics.Stopwatch]::StartNew()
            $startOutput = Invoke-AdbLaunch @('shell', 'am', 'start', '-W', '-n', $launcher, '--es', 'launch_probe', $probe)
            $startText = $startOutput -join "`n"
            if ($startText -notmatch '(?m)^Status:\s*ok\s*$') {
                throw "Launch did not report Status: ok: $startText"
            }
            if ($startText -notmatch '(?m)^TotalTime:\s*(\d+)\s*$') {
                throw "Launch output did not contain TotalTime: $startText"
            }
            $activityTime = [int]$Matches[1]

            $readyTimeout = [System.Diagnostics.Stopwatch]::StartNew()
            $ready = $false
            while (-not $ready -and $readyTimeout.Elapsed.TotalSeconds -lt 10) {
                if ($logcatProcess.HasExited) {
                    throw "ADB logcat monitor stopped unexpectedly: $(Get-Content -LiteralPath $logErrorPath -Raw -ErrorAction SilentlyContinue)"
                }
                $logContents = Get-Content -LiteralPath $logPath -Raw -ErrorAction SilentlyContinue
                $ready = $logContents -and $logContents.Contains("BENCH_USABLE:$probe")
                if (-not $ready) {
                    Start-Sleep -Milliseconds 10
                }
            }
            if (-not $ready) {
                throw 'Timed out waiting for the app to enable its Start control.'
            }

            $timer.Stop()
            $usableTime = [int][Math]::Round($timer.Elapsed.TotalMilliseconds)
            $usableTimes.Add($usableTime)
            $activityTimes.Add($activityTime)
            Write-Output ("Run {0}/{1}: usable {2} ms; am start TotalTime {3} ms" -f $iteration, $Count, $usableTime, $activityTime)
        }
        catch {
            $failures.Add(("Run {0}: {1}" -f $iteration, $_.Exception.Message))
            Write-Warning $failures[$failures.Count - 1]
        }
    }

    if ($usableTimes.Count -eq 0) {
        throw "No successful launches out of $Count attempts."
    }

    $usableStats = Get-Distribution $usableTimes.ToArray()
    $activityStats = Get-Distribution $activityTimes.ToArray()

    Write-Output ''
    Write-Output "Device: $Serial"
    Write-Output "Package: $Package"
    Write-Output 'Primary metric: elapsed host time from am start -W invocation until the app logs that its Start control is enabled (milliseconds).'
    Write-Output 'The endpoint is app-side; the observed duration includes ADB launch and logcat delivery overhead.'
    Write-Output ("Successful usable launches: {0}/{1}" -f $usableTimes.Count, $Count)
    Write-Output ("Usable launch median: {0:N1} ms" -f $usableStats.Median)
    Write-Output ("Usable launch mean: {0:N1} ms; p90: {1} ms; p95: {2} ms; p99: {3} ms; min: {4} ms; max: {5} ms" -f $usableStats.Mean, $usableStats.P90, $usableStats.P95, $usableStats.P99, $usableStats.Minimum, $usableStats.Maximum)
    Write-Output ("Separate am start TotalTime median: {0:N1} ms; mean: {1:N1} ms; p90: {2} ms; p95: {3} ms; p99: {4} ms" -f $activityStats.Median, $activityStats.Mean, $activityStats.P90, $activityStats.P95, $activityStats.P99)

    if ($failures.Count -gt 0) {
        Write-Output "Failed launches: $($failures.Count)"
        $failures | ForEach-Object { Write-Output "  $_" }
        exit 1
    }
}
finally {
    if ($logcatProcess -and -not $logcatProcess.HasExited) {
        Stop-Process -Id $logcatProcess.Id
        $logcatProcess.WaitForExit()
    }
    Remove-Item -LiteralPath $logPath, $logErrorPath -Force -ErrorAction SilentlyContinue
}
