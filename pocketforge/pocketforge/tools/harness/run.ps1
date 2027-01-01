# Compiles the pure-Java engine with plain javac (no Android) and runs the build pipeline.
$ErrorActionPreference = 'Stop'
$here = Split-Path -Parent $MyInvocation.MyCommand.Path
$root = Split-Path -Parent (Split-Path -Parent $here)   # pocketforge/
$jdk  = 'D:\df\jdk17\jdk-17.0.20.1+1\bin'
$androidJar = 'D:\df\android-sdk\platforms\android-34\android.jar'
$libs = Join-Path $here 'libs'
$ecj = Join-Path $libs 'ecj-3.33.0.jar'
$r8  = Join-Path $libs 'r8.jar'`n$shim = Join-Path $libs 'javax-shim.jar'
Write-Host "ecj=$ecj"
Write-Host "r8 =$r8"
# the shim must only use APIs that exist in android.jar (Runtime.version() bug, 1.4/1.5)
& python (Join-Path $here 'check_shim_api.py') $shim $androidJar
if ($LASTEXITCODE -ne 0) { throw "shim API check failed" }

$out = Join-Path $here 'out'
Remove-Item -Recurse -Force $out -ErrorAction SilentlyContinue
New-Item -ItemType Directory -Force -Path $out | Out-Null

$engineSrc = Get-ChildItem -Recurse -Filter *.java (Join-Path $root 'app\src\main\java\com\pocketforge\engine') | ForEach-Object { $_.FullName }
& "$jdk\javac.exe" -nowarn -encoding UTF-8 -cp "$ecj;$r8" -d $out $engineSrc (Join-Path $here 'Harness.java')
if ($LASTEXITCODE -ne 0) { throw "javac failed" }

$template = if ($args.Count -gt 0) { $args[0] } else { 'hello' }
$runDir = Join-Path $here 'run'
New-Item -ItemType Directory -Force -Path $runDir | Out-Null
& "$jdk\java.exe" --limit-modules java.base,java.xml,java.logging -cp "$out;$shim;$ecj;$r8" Harness $runDir $androidJar $template (Join-Path $root 'app\src\main\assets\templates\icon1.png') (Join-Path $root 'app\src\main\assets\toolchain\lambda-stubs.jar')
if ($LASTEXITCODE -ne 0) { throw "harness failed" }
