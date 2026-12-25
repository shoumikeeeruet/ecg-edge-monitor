param([string]$Exe)
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Windows.Forms,System.Drawing
Add-Type @"
using System; using System.Runtime.InteropServices;
public class W {
 [DllImport("user32.dll")] public static extern bool SetProcessDPIAware();
 [DllImport("user32.dll")] public static extern bool GetWindowRect(IntPtr h, out R r);
 [DllImport("user32.dll")] public static extern bool SetForegroundWindow(IntPtr h);
 [DllImport("user32.dll")] public static extern bool SetCursorPos(int x,int y);
 [DllImport("user32.dll")] public static extern void mouse_event(uint f,uint x,uint y,int d,UIntPtr e);
 public struct R { public int L,T,Rt,B; }
}
"@
[W]::SetProcessDPIAware() | Out-Null
New-Item -ItemType Directory -Force shots | Out-Null
$script:n = 0
function Shot($name) {
  $script:n++
  $b = [System.Windows.Forms.Screen]::PrimaryScreen.Bounds
  $bmp = New-Object System.Drawing.Bitmap $b.Width,$b.Height
  $g = [System.Drawing.Graphics]::FromImage($bmp); $g.CopyFromScreen(0,0,0,0,$bmp.Size)
  $bmp.Save("$PWD\shots\$('{0:d2}' -f $script:n)-$name.png"); $g.Dispose(); $bmp.Dispose()
}
$t = Get-Date
$p = Start-Process $Exe -ArgumentList '/quiet','/norestart' -PassThru -Wait
"old exit $($p.ExitCode)"
$p = Start-Process "$PWD\ECG-new.exe" -ArgumentList '/quiet','/norestart' -PassThru -Wait
"new exit $($p.ExitCode)"
Get-ItemProperty HKCU:\Software\Microsoft\Windows\CurrentVersion\Uninstall\*,HKLM:\Software\Microsoft\Windows\CurrentVersion\Uninstall\* -ErrorAction SilentlyContinue | ? DisplayName -like 'ECG*' | Format-Table DisplayName,DisplayVersion | Out-String
"installer exit $($p.ExitCode) in $(((Get-Date)-$t).TotalSeconds) s"
$app = Get-ChildItem -Recurse -Filter 'ECG Edge Monitor.exe' "$env:LOCALAPPDATA","$env:ProgramFiles" -ErrorAction SilentlyContinue | Select-Object -First 1
"installed: $($app.FullName)"
"size MB: $((Get-ChildItem -Recurse $app.DirectoryName | Measure-Object Length -Sum).Sum/1MB)"
Get-ChildItem -Recurse "$env:APPDATA\Microsoft\Windows\Start Menu","$env:USERPROFILE\Desktop" -Filter '*ECG*' | % FullName
function Win { Get-Process 'ECG Edge Monitor' -ErrorAction SilentlyContinue | ? { $_.MainWindowHandle -ne 0 } | Select-Object -First 1 }
$t = Get-Date
Start-Process $app.FullName
while (-not (Win) -and ((Get-Date)-$t).TotalSeconds -lt 60) { Start-Sleep -Milliseconds 300 }
"window after $(((Get-Date)-$t).TotalSeconds) s"
$h = (Win).MainWindowHandle
Start-Sleep 5
function Rect { $r = New-Object W+R; [W]::GetWindowRect($h,[ref]$r) | Out-Null; $r }
$r = Rect; "rect $($r.L),$($r.T),$($r.Rt),$($r.B)"
# x,y are fractions of the window
function Click($fx,$fy) {
  $r = Rect
  [W]::SetCursorPos([int]($r.L+($r.Rt-$r.L)*$fx),[int]($r.T+($r.B-$r.T)*$fy)) | Out-Null
  Start-Sleep -Milliseconds 150; [W]::mouse_event(2,0,0,0,[UIntPtr]::Zero); Start-Sleep -Milliseconds 60; [W]::mouse_event(4,0,0,0,[UIntPtr]::Zero); Start-Sleep -Milliseconds 900
}
function Wheel($d) { $r=Rect; [W]::SetCursorPos([int](($r.L+$r.Rt)/2),[int](($r.T+$r.B)/2))|Out-Null; 1..12 | % { [W]::mouse_event(0x800,0,0,$d,[UIntPtr]::Zero); Start-Sleep -Milliseconds 40 }; Start-Sleep -Milliseconds 700 }
$steps = Get-Content "$PSScriptRoot/dev-steps.txt"
foreach ($s in $steps) {
  $a = $s -split ' '
  switch ($a[0]) {
    'shot'  { Shot $a[1] }
    'click' { Click ([double]$a[1]) ([double]$a[2]) }
    'wheel' { Wheel ([int]$a[1]) }
    'sleep' { Start-Sleep ([int]$a[1]) }
    'start' { Start-Process $app.FullName; Start-Sleep 4 }
    'close' { [void](Win).CloseMainWindow(); Start-Sleep 2 }
    'keys'  { [System.Windows.Forms.SendKeys]::SendWait($a[1]); Start-Sleep 1 }
    'procs' { Get-Process 'ECG Edge Monitor' -ErrorAction SilentlyContinue | Format-Table Id,CPU,WorkingSet64,MainWindowTitle | Out-String }
  }
}
Get-ChildItem -Recurse "$env:LOCALAPPDATA\ECG Edge Monitor Data" | Format-Table Name,Length | Out-String
