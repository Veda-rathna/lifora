# Installs the last version made with the old setup, updates it with the new one, starts what is installed, and removes it. The data must stay all the time.
param([string]$setup, [string]$old, [string]$msi)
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
# a new Windows has no such list until the first program writes into it
if (-not (Test-Path $run)) { New-Item $run -Force | Out-Null }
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
Start-Sleep 12; Check 'and it opens by itself' ((Running) -gt 0)
Run $new '--quit' | Out-Null; Start-Sleep 1
Check 'it ends when a setup asks it to' ((Running) -eq 0)

# with a dot: what it defines for windows, clicks and pictures is used further down
$before = $failed; . ./.github/desktop/windows.ps1 $new; $failed = $before

# the first start after a setup makes its classes ready, 20 seconds in; the ones after it are quick (QuickStart.kt)
$ready = "$(Split-Path $new)\app\lifora.jsa"; $log = "$env:TEMP\classes.log"
function Window { $c = [Diagnostics.Stopwatch]::StartNew(); Start-Process $new; while (-not (Get-Process Lifora -ErrorAction SilentlyContinue | Where-Object MainWindowTitle -eq 'Lifora') -and $c.Elapsed.TotalSeconds -lt 60) { Start-Sleep -Milliseconds 20 }; $c.ElapsedMilliseconds }
Set-Content "$ready.txt" ''; [IO.File]::WriteAllText($ready, '')
$slow = Window
foreach ($n in 1..120) { if ((Get-Content "$ready.txt" -Raw).Length -gt 100) { break }; Start-Sleep 1 }
Check 'the first start makes the classes ready' ((Get-Item $ready).Length -gt 10MB)
Run $new '--quit' | Out-Null; Start-Sleep 2; Window | Out-Null; Start-Sleep 3; Run $new '--quit' | Out-Null; Start-Sleep 2
$quick = Window; Start-Sleep 5; Write-Host "window after $slow ms before, $quick ms with them"; Run $new '--quit' | Out-Null; Start-Sleep 2
$env:_JAVA_OPTIONS = "-Xlog:class+load:file=`"$log`""; Start-Process $new; Start-Sleep 12; $env:_JAVA_OPTIONS = $null
Run $new '--quit' | Out-Null; Start-Sleep 2
Check 'and the next one uses them' (@(Select-String $log -Pattern 'com\.lifora.*shared objects file').Count -gt 20)

# "Update" inside Lifora: a program on this machine plays GitHub, offers the same setup as version 99.0.0, and the button beside the minimise button is pressed
$env:LIFORA_UPDATE_FEED = 'http://127.0.0.1:8123'
$feed = Start-Process python ".github/desktop/feed.py `"$setup`" Lifora-99.0.0-Windows.exe 8123" -PassThru -NoNewWindow
# Lifora asks once, 4 seconds after it opens, and then only 10 minutes later: so this has to answer before it starts (Python can need a while)
foreach ($n in 1..60) { try { (New-Object Net.Sockets.TcpClient).Connect('127.0.0.1', 8123); $answers = $true; break } catch { $answers = $false; Start-Sleep 1 } }
Write-Host "what plays GitHub answers after $n tries: $answers"; if (-not $answers) { throw 'what plays GitHub does not answer' }
# the setup empties this folder before it copies, so what lies in it tells whether it ran
$mark = "$(Split-Path $new)\app\before.txt"; Set-Content $mark 'before'
Start-Process $new
foreach ($n in 1..60) { $w = Get-Process Lifora -ErrorAction SilentlyContinue | Where-Object MainWindowTitle -eq 'Lifora'; if ($w) { break }; Start-Sleep 1 }
Start-Sleep 14; $h = @($w)[0].MainWindowHandle; $was = @($w)[0].Id
[W]::SetForegroundWindow($h) | Out-Null; Start-Sleep 1; Picture 'update-1'
$scale = [W]::GetDpiForWindow($h) / 96; $r = Rect
if ([W]::IsZoomed($h)) { [W]::ShowWindow($h, 9) | Out-Null; Start-Sleep 1; $r = Rect }
Click ([int]($r.Right - 184 * $scale)) ([int]($r.T + 17 * $scale)); Picture 'update-2'
foreach ($n in 1..40) { Start-Sleep -Milliseconds 500; if (Get-Process *setup* -ErrorAction SilentlyContinue) { break } }; Start-Sleep 2; Picture 'update-3'
foreach ($n in 1..120) { $now = Get-Process Lifora -ErrorAction SilentlyContinue | Where-Object MainWindowTitle -eq 'Lifora'; if ($now -and @($now)[0].Id -ne $was) { break }; Start-Sleep 1 }
Start-Sleep 8; Picture 'update-4'
Check '"Update" installs the new version' (-not (Test-Path $mark) -and (Test-Path $new))
Check 'and Lifora opens again by itself' ($now -and @($now)[0].Id -ne $was)
Check 'with the data as it was' ((Get-Content "$data\keep.txt") -eq 'mine')
Check 'and what it had fetched is cleared away or whole' (-not (Get-ChildItem "$data\cache\update" -Filter *.part -ErrorAction SilentlyContinue))
Run $new '--quit' | Out-Null; Start-Sleep 1; Stop-Process $feed -Force; $env:LIFORA_UPDATE_FEED = $null

Check 'the same setup runs again' ((Run $setup '/VERYSILENT /SUPPRESSMSGBOXES') -eq 0)
Run "$(Split-Path $new)\unins000.exe" '/VERYSILENT /SUPPRESSMSGBOXES' | Out-Null
# it goes on from a copy of itself
foreach ($n in 1..60) { if (-not (Test-Path $new) -and (Listed).Count -eq 0) { break }; Start-Sleep 1 }; Start-Sleep 2
Check 'it can be removed without a trace' (-not (Test-Path $new) -and -not (Test-Path $desk) -and -not (Test-Path $menu) -and (Listed).Count -eq 0 -and -not (Get-ItemProperty $run -ErrorAction SilentlyContinue).Lifora)
Check 'the data is still there' ((Get-Content "$data\keep.txt") -eq 'mine' -and @(Get-ChildItem $data -Recurse -File).Count -gt 3)

# The way of a person: the setup of an installed Lifora has a button to remove it. Windows itself puts the same choice into the .msi.
Add-Type @'
using System; using System.Text; using System.Runtime.InteropServices;
public static class B {
  delegate bool Each(IntPtr h, IntPtr l);
  [DllImport("user32.dll")] static extern bool EnumWindows(Each e, IntPtr l);
  [DllImport("user32.dll")] static extern bool EnumChildWindows(IntPtr p, Each e, IntPtr l);
  [DllImport("user32.dll", CharSet = CharSet.Unicode)] static extern int GetWindowText(IntPtr h, StringBuilder s, int n);
  [DllImport("user32.dll")] static extern bool IsWindowVisible(IntPtr h);
  [DllImport("user32.dll")] static extern bool IsWindowEnabled(IntPtr h);
  [DllImport("user32.dll")] static extern bool PostMessage(IntPtr h, int m, IntPtr w, IntPtr l);
  // presses the button with this text in the window with this title; false when there is none
  public static bool Press(string window, string button, bool only) {
    bool done = false;
    Each look = (h, l) => { var s = new StringBuilder(300); GetWindowText(h, s, 300);
      if (!done && IsWindowVisible(h) && IsWindowEnabled(h) && s.ToString().Replace("&", "") == button) { done = true; if (!only) PostMessage(h, 0xF5, IntPtr.Zero, IntPtr.Zero); } return !done; };
    EnumWindows((h, l) => { var s = new StringBuilder(300); GetWindowText(h, s, 300); if (IsWindowVisible(h) && s.ToString() == window) EnumChildWindows(h, look, IntPtr.Zero); return !done; }, IntPtr.Zero);
    return done;
  }
}
'@
$shots = "$pwd/desktop/build/shots"; Add-Type -AssemblyName System.Windows.Forms, System.Drawing
function Shot($name) { $b = [System.Windows.Forms.Screen]::PrimaryScreen.Bounds; $i = New-Object System.Drawing.Bitmap $b.Width, $b.Height; [System.Drawing.Graphics]::FromImage($i).CopyFromScreen($b.Location, [System.Drawing.Point]::Empty, $b.Size); $i.Save("$shots/windows-$name.png") }
function Press($window, $button, $name) {
  foreach ($n in 1..120) { if ([B]::Press($window, $button, $true)) { Start-Sleep 1; Shot $name; [B]::Press($window, $button, $false) | Out-Null; Start-Sleep 1; return }; Start-Sleep -Milliseconds 500 }
  Shot "$name-missing"; throw "No button '$button' in '$window'"
}
function Gone($p) { foreach ($n in 1..60) { if ($p.HasExited -and -not (Test-Path $new) -and (Listed).Count -eq 0) { return $true }; Start-Sleep 1 }; $false }
function Kept { (Get-Content "$data\keep.txt" -ErrorAction SilentlyContinue) -eq 'mine' }

Check 'it installs for the button' ((Run $setup '/VERYSILENT /SUPPRESSMSGBOXES') -eq 0)
Start-Process $new; Start-Sleep 12
$p = Start-Process $setup -PassThru
Press 'Lifora setup' 'Remove Lifora' 'remove-1'
Press 'Remove Lifora' 'No' 'remove-2'
Press 'Lifora setup' 'Remove Lifora' 'remove-3'
Check 'after a No it is still there' (Test-Path $new)
Press 'Remove Lifora' 'Yes' 'remove-4'
Press 'Remove Lifora' 'Keep my data' 'remove-5'
Press 'Remove Lifora' 'OK' 'remove-6'
Check 'the button of the setup removes a running Lifora, and the setup ends' ((Gone $p) -and (Running) -eq 0)
Check 'and keeps the data' (Kept)

Check 'the .msi installs' ((Run 'msiexec.exe' "/i `"$msi`" /qn /norestart") -eq 0)
$p = Start-Process $setup -PassThru
Press 'Lifora setup' 'Remove Lifora' 'remove-msi-1'
Press 'Lifora setup' 'Yes' 'remove-msi-2'
Press 'Lifora setup' 'Keep my data' 'remove-msi-3'
Press 'Lifora setup' 'OK' 'remove-msi-4'
Check 'the button also removes what the .msi installed' ((Gone $p) -and (Kept))

Check 'the .msi installs again' ((Run 'msiexec.exe' "/i `"$msi`" /qn /norestart") -eq 0)
$p = Start-Process 'msiexec.exe' "/i `"$msi`"" -PassThru
Press 'Lifora Setup' 'Next' 'msi-1'
Press 'Lifora Setup' 'Remove' 'msi-2'
Press 'Lifora Setup' 'Remove' 'msi-3'
Press 'Lifora Setup' 'Finish' 'msi-4'
Check 'the .msi has its own Remove' ((Gone $p) -and (Kept))
if ($failed) { throw "$($failed.Count) checks failed: $($failed -join '; ')" }
