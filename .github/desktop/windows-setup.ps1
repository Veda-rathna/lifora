# Installs the last version made with the old setup, updates it with the new one, starts what is installed, and removes it. The data must stay all the time.
param([string]$setup, [string]$old)
$ErrorActionPreference = 'Stop'
$failed = @()
function Check($what, $ok) { Write-Host ("{0}  {1}" -f $(if ($ok) { 'ok    ' } else { 'FAILED' }), $what); if (-not $ok) { $script:failed += $what } }
function Listed { @(Get-ItemProperty 'HKCU:\Software\Microsoft\Windows\CurrentVersion\Uninstall\*', 'HKLM:\Software\Microsoft\Windows\CurrentVersion\Uninstall\*' -ErrorAction SilentlyContinue | Where-Object DisplayName -like 'Lifora*') }
function Running { @(Get-Process Lifora -ErrorAction SilentlyContinue).Count }
# not Start-Process -Wait: it also waits for the Lifora that the setup opens
function Run($file, $with) { $p = Start-Process $file $with -PassThru; $null = $p.Handle; if (-not $p.WaitForExit(240000)) { throw "$file does not end" }; Write-Host "$(Split-Path $file -Leaf) $with ended with $($p.ExitCode)"; $p.ExitCode }
$data = "$env:LOCALAPPDATA\LiforaData"; $new = "$env:LOCALAPPDATA\Programs\Lifora\Lifora.exe"
$desk = [Environment]::GetFolderPath('Desktop') + '\Lifora.lnk'; $menu = [Environment]::GetFolderPath('Programs') + '\Lifora.lnk'
$run = 'HKCU:\Software\Microsoft\Windows\CurrentVersion\Run'

Check 'the old version installs' ((Run 'msiexec.exe' "/i `"$old`" /qn /norestart") -eq 0)
$was = Get-ChildItem $env:LOCALAPPDATA, "$env:LOCALAPPDATA\Programs" -Filter Lifora -Directory -ErrorAction SilentlyContinue | ForEach-Object { Join-Path $_.FullName 'Lifora.exe' } | Where-Object { Test-Path $_ } | Select-Object -First 1
Write-Host "it is $was, version $((Listed).DisplayVersion)"
Set-ItemProperty $run Lifora "`"$was`" --quiet"
Start-Process $was; Start-Sleep 15
Set-Content "$data\keep.txt" 'mine'
Check 'the old version runs' ((Running) -gt 0)

Check 'the update installs while it runs' ((Run $setup '/VERYSILENT /SUPPRESSMSGBOXES /OPEN=1 /LOG=setup.log') -eq 0)
Get-Content setup.log | Select-String 'Exec|msi|error|exit code' | ForEach-Object { Write-Host "    $_" }
$l = Listed; Write-Host "Windows lists: $($l | ForEach-Object { $_.DisplayName + ' ' + $_.DisplayVersion })"
Check 'Windows lists only the new one' ($l.Count -eq 1 -and $l[0].DisplayVersion -ne '1.1.0')
Check 'the old program is gone' (-not (Test-Path $was) -and (Test-Path $new))
Check 'it is on the desktop and in the Start menu' ((Test-Path $desk) -and (Test-Path $menu))
Check 'it still starts with Windows, from its new place' ((Get-ItemProperty $run -ErrorAction SilentlyContinue).Lifora -eq "`"$new`" --quiet")
$jar = Get-ChildItem (Split-Path $new) -Recurse -Filter *.jar | Select-Object -First 1
Check 'its files kept their date, so it opens quickly' ($jar.LastWriteTimeUtc -eq [DateTime]'2026-01-01')
Start-Sleep 12; Check 'and it opens by itself' ((Running) -gt 0)
Run $new '--quit' | Out-Null; Start-Sleep 1
Check 'it ends when a setup asks it to' ((Running) -eq 0)

./.github/desktop/windows.ps1 $new

Check 'the same setup runs again' ((Run $setup '/VERYSILENT /SUPPRESSMSGBOXES') -eq 0)
Run "$(Split-Path $new)\unins000.exe" '/VERYSILENT /SUPPRESSMSGBOXES' | Out-Null
# it goes on from a copy of itself
foreach ($n in 1..60) { if (-not (Test-Path $new) -and (Listed).Count -eq 0) { break }; Start-Sleep 1 }; Start-Sleep 2
Check 'it can be removed without a trace' (-not (Test-Path $new) -and -not (Test-Path $desk) -and -not (Test-Path $menu) -and (Listed).Count -eq 0 -and -not (Get-ItemProperty $run -ErrorAction SilentlyContinue).Lifora)
Check 'the data is still there' ((Get-Content "$data\keep.txt") -eq 'mine' -and @(Get-ChildItem $data -Recurse -File).Count -gt 3)
if ($failed) { throw "$($failed.Count) checks failed: $($failed -join '; ')" }
