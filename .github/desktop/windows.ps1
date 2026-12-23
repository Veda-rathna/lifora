# Starts the built program on a real Windows and tries its window from outside: no title bar of Windows, but everything a title bar does.
param([string]$exe)
$ErrorActionPreference = 'Stop'
$shots = "$pwd/desktop/build/shots"
New-Item -ItemType Directory -Force $shots | Out-Null
Add-Type -AssemblyName System.Windows.Forms, System.Drawing
Add-Type @'
using System; using System.Runtime.InteropServices;
public static class W {
  [StructLayout(LayoutKind.Sequential)] public struct R { public int L, T, Right, B; }
  [StructLayout(LayoutKind.Sequential)] public struct P { public int X, Y; }
  [DllImport("user32.dll")] public static extern bool GetWindowRect(IntPtr h, out R r);
  [DllImport("user32.dll")] public static extern bool ClientToScreen(IntPtr h, ref P p);
  [DllImport("user32.dll")] public static extern IntPtr SendMessage(IntPtr h, int m, IntPtr w, IntPtr l);
  [DllImport("user32.dll")] public static extern bool IsZoomed(IntPtr h);
  [DllImport("user32.dll")] public static extern bool IsIconic(IntPtr h);
  [DllImport("user32.dll")] public static extern bool IsWindowVisible(IntPtr h);
  [DllImport("user32.dll")] public static extern bool ShowWindow(IntPtr h, int c);
  [DllImport("user32.dll")] public static extern bool SetForegroundWindow(IntPtr h);
  [DllImport("user32.dll")] public static extern bool SetCursorPos(int x, int y);
  [DllImport("user32.dll")] public static extern bool SetProcessDPIAware();
  [DllImport("user32.dll")] public static extern bool SetWindowPos(IntPtr h, IntPtr a, int x, int y, int w, int t, uint f);
  [DllImport("user32.dll")] public static extern void mouse_event(uint f, int x, int y, uint d, UIntPtr e);
}
'@
[W]::SetProcessDPIAware() | Out-Null
function Picture($name) {
  $b = [System.Windows.Forms.Screen]::PrimaryScreen.Bounds
  $i = New-Object System.Drawing.Bitmap $b.Width, $b.Height
  [System.Drawing.Graphics]::FromImage($i).CopyFromScreen($b.Location, [System.Drawing.Point]::Empty, $b.Size)
  $i.Save("$shots/windows-$name.png")
}
$failed = @()
function Check($what, $ok) { Write-Host ("{0}  {1}" -f $(if ($ok) { 'ok    ' } else { 'FAILED' }), $what); if (-not $ok) { $script:failed += $what } }
function Rect { $r = New-Object W+R; [W]::GetWindowRect($h, [ref]$r) | Out-Null; $r }
function Hit($x, $y) { [W]::SendMessage($h, 0x84, [IntPtr]::Zero, [IntPtr](($y -shl 16) -bor ($x -band 0xFFFF))).ToInt32() }
function Click($x, $y, $times = 1) {
  [W]::SetCursorPos($x, $y) | Out-Null; Start-Sleep -Milliseconds 250
  for ($n = 0; $n -lt $times; $n++) { [W]::mouse_event(2, 0, 0, 0, [UIntPtr]::Zero); Start-Sleep -Milliseconds 40; [W]::mouse_event(4, 0, 0, 0, [UIntPtr]::Zero); Start-Sleep -Milliseconds 60 }
  Start-Sleep -Milliseconds 900
}

$clock = [Diagnostics.Stopwatch]::StartNew()
$p = Start-Process $exe -PassThru
do { Start-Sleep -Milliseconds 100; $w = Get-Process Lifora -ErrorAction SilentlyContinue | Where-Object MainWindowTitle -eq 'Lifora' } until ($w -or $clock.Elapsed.TotalSeconds -gt 90)
if (-not $w) { Picture 'no-window'; throw 'No Lifora window' }
Write-Host "window after $([math]::Round($clock.Elapsed.TotalSeconds, 1)) s"
Start-Sleep 12
$h = @($w)[0].MainWindowHandle
[W]::SetForegroundWindow($h) | Out-Null
Picture 'start'
Get-Process Lifora | ForEach-Object { Write-Host "memory $([math]::Round($_.WorkingSet64 / 1MB)) MB" }

if ([W]::IsZoomed($h)) { [W]::ShowWindow($h, 9) | Out-Null; Start-Sleep 1 }
[W]::SetWindowPos($h, [IntPtr]::Zero, 40, 40, 900, 620, 0x14) | Out-Null; Start-Sleep 1
$r = Rect; $c = New-Object W+P; [W]::ClientToScreen($h, [ref]$c) | Out-Null
Write-Host "window $($r.L),$($r.T) to $($r.Right),$($r.B); the app starts at $($c.X),$($c.Y)"
Check 'the app starts at the very top of its window' ($c.Y - $r.T -le 1)
$mid = [int](($r.L + $r.Right) / 2); $bar = $r.T + 16
Check 'the top can be dragged' ((Hit $mid $bar) -eq 2)
Check 'the top edge can be pulled' ((Hit $mid ($r.T + 2)) -eq 12)
Check 'the maximise button is one to Windows 11 (window layouts)' ((Hit ($r.Right - 76) $bar) -eq 9)
Click $mid $bar 2
Check 'a double click on the top maximises' ([W]::IsZoomed($h)); Picture 'maximised'
$z = Rect; Click ([int](($z.L + $z.Right) / 2)) ($z.T + 24) 2
Check 'and a second one restores' (-not [W]::IsZoomed($h))
$r = Rect; Click ($r.Right - 76) ($r.T + 16)
Check 'the maximise button works' ([W]::IsZoomed($h))
[W]::ShowWindow($h, 9) | Out-Null; Start-Sleep 1
$r = Rect; [W]::SetCursorPos($mid, $bar) | Out-Null; Start-Sleep -Milliseconds 250
[W]::mouse_event(2, 0, 0, 0, [UIntPtr]::Zero); foreach ($n in 1..10) { [W]::SetCursorPos($mid + 6 * $n, $bar + 4 * $n) | Out-Null; Start-Sleep -Milliseconds 40 }; [W]::mouse_event(4, 0, 0, 0, [UIntPtr]::Zero); Start-Sleep 1
$n = Rect; Write-Host "dragged by $($n.L - $r.L),$($n.T - $r.T)"; Check 'dragging the top moves the window' ($n.L -ne $r.L)
Picture 'moved'
$r = Rect; Click ($r.Right - 122) ($r.T + 16)
Check 'the minimise button works' ([W]::IsIconic($h))
[W]::ShowWindow($h, 9) | Out-Null; Start-Sleep 1
$r = Rect; Click ($r.Right - 26) ($r.T + 16); Start-Sleep 6
Check 'the close button works' ((Get-Process Lifora -ErrorAction SilentlyContinue).Count -eq 0 -or -not [W]::IsWindowVisible($h))
Get-Process Lifora -ErrorAction SilentlyContinue | Stop-Process -Force
if ($failed) { throw "$($failed.Count) checks failed" }
