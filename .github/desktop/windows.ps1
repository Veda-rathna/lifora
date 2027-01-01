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
  [DllImport("user32.dll")] public static extern void keybd_event(byte k, byte s, uint f, UIntPtr e);
  [DllImport("user32.dll")] public static extern int GetDpiForWindow(IntPtr h);
  [DllImport("user32.dll")] public static extern bool GetClientRect(IntPtr h, out R r);
  [DllImport("user32.dll")] static extern IntPtr GetDC(IntPtr h);
  [DllImport("user32.dll")] static extern int ReleaseDC(IntPtr h, IntPtr d);
  [DllImport("gdi32.dll")] static extern IntPtr CreateCompatibleDC(IntPtr d);
  [DllImport("gdi32.dll")] static extern IntPtr CreateDIBSection(IntPtr d, int[] head, uint u, out IntPtr bits, IntPtr s, uint o);
  [DllImport("gdi32.dll")] static extern IntPtr SelectObject(IntPtr d, IntPtr o);
  [DllImport("gdi32.dll")] static extern bool BitBlt(IntPtr d, int x, int y, int w, int h, IntPtr s, int a, int b, uint r);
  // Turns the wheel by one notch and tells where the page was in every picture of the next second, in pixels from where it started.
  public static string Wheel(int x, int y, int w, int h) {
    IntPtr screen = GetDC(IntPtr.Zero), mem = CreateCompatibleDC(screen), bits;
    IntPtr map = CreateDIBSection(screen, new int[] { 40, w, -h, 1 | (32 << 16), 0, 0, 0, 0, 0, 0, 0 }, 0, out bits, IntPtr.Zero, 0);
    SelectObject(mem, map);
    var all = new System.Collections.Generic.List<int[]>();
    var clock = System.Diagnostics.Stopwatch.StartNew();
    for (;;) {
      BitBlt(mem, 0, 0, w, h, screen, x, y, 0xCC0020);
      var p = new int[w * h]; Marshal.Copy(bits, p, 0, p.Length);
      var rows = new int[h * 8];
      for (int r = 0; r < h; r++) for (int c = 0; c < w; c++) rows[r * 8 + c * 8 / w] += (p[r * w + c] >> 8) & 255;
      all.Add(rows);
      if (all.Count == 1) mouse_event(0x800, 0, 0, unchecked((uint)-120), UIntPtr.Zero);
      if (clock.ElapsedMilliseconds > 1200) break;
      System.Threading.Thread.Sleep(5);
    }
    ReleaseDC(IntPtr.Zero, screen);
    var said = new System.Collections.Generic.List<string>(); int last = 0;
    foreach (var b in all) {
      int best = 0; double least = double.MaxValue;
      for (int d = 0; d < h / 2; d++) {
        double sum = 0; for (int i = 0; i < (h - d) * 8; i++) sum += Math.Abs(all[0][i + d * 8] - b[i]);
        sum /= h - d; if (sum < least) { least = sum; best = d; }
      }
      if (best != last) { said.Add(best.ToString()); last = best; }
    }
    return string.Join(" ", said);
  }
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
# through the first screens to a long page. Without Google (the page starts at the top), then the features, those of Money, the look and Social Link, each with "Continue" at the bottom, and on the last page the sample data, above that button
$q = New-Object W+R; [W]::GetClientRect($h, [ref]$q) | Out-Null; $cx = $c.X + [int]($q.Right / 2); $cy = $c.Y + [int]($q.B / 2)
Click $cx ($c.Y + 384); Start-Sleep 3; Picture 'features'
foreach ($page in 'features-of-money', 'look', 'social-link', 'ready') { Click $cx ($c.Y + $q.B - 30); Start-Sleep 3; Picture $page }
Click $cx ($c.Y + $q.B - 74); Start-Sleep 4
[W]::keybd_event(0x11, 0, 0, [UIntPtr]::Zero); [W]::keybd_event(0x33, 0, 0, [UIntPtr]::Zero); [W]::keybd_event(0x33, 0, 2, [UIntPtr]::Zero); [W]::keybd_event(0x11, 0, 2, [UIntPtr]::Zero); Start-Sleep 2
[W]::SetCursorPos($cx, $cy + 60) | Out-Null; Start-Sleep 1; Picture 'tasks'
$way = @([W]::Wheel($cx - 250, $cy - 120, 600, 400) -split ' ' | Where-Object { $_ } | ForEach-Object { [int]$_ })
Write-Host "one notch of the wheel: $way"
$jump = 0; $from = 0; foreach ($n in $way) { $jump = [math]::Max($jump, $n - $from); $from = $n }
Check 'a notch of the wheel glides' ($way.Count -ge 5 -and $jump -le 0.6 * $way[-1])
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
Start-Sleep 2; node "$PSScriptRoot/assistant.mjs" $exe; Check 'an AI assistant can connect' ($LASTEXITCODE -eq 0)
if ($failed) { throw "$($failed.Count) checks failed" }
