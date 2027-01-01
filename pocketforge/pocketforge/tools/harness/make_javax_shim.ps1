# Builds app/libs/javax-shim.jar: the javax.* surface that ECJ 3.33 touches at runtime.
#
# History: 1.4 copied the whole javax.* of the JDK's java.compiler module into the app.  That worked
# on a JVM but crashed on phones: those classes call JDK 9+ APIs (Runtime.version(), java.lang.Module)
# that Android (before API 35) does not have.  Since only javax.lang.model.SourceVersion is loaded by
# the batch compiler, the shim now contains only a minimal, Android compatible SourceVersion and is
# COMPILED AGAINST android.jar, so the compiler itself rejects any JDK-only API.
#
#   powershell -File tools/harness/make_javax_shim.ps1
$ErrorActionPreference = 'Stop'
$jdkHome = if ($env:JAVA_HOME) { $env:JAVA_HOME } else { 'D:\df\jdk17\jdk-17.0.20.1+1' }
$root = Split-Path -Parent (Split-Path -Parent (Split-Path -Parent $MyInvocation.MyCommand.Path))
$androidJar = Join-Path $root 'app\src\main\assets\toolchain\android.jar'
if (-not (Test-Path $androidJar)) {
    throw "android.jar not found: $androidJar"
}
$src = Join-Path $root 'tools\javax-shim\src'
$tmp = Join-Path $env:TEMP 'javax-shim-build'
Remove-Item -Recurse -Force $tmp -ErrorAction SilentlyContinue
New-Item -ItemType Directory -Force (Join-Path $tmp 'cls') | Out-Null
$files = Get-ChildItem -Recurse -Filter *.java $src | ForEach-Object { $_.FullName }
& (Join-Path $jdkHome 'bin\javac.exe') -nowarn -encoding UTF-8 -source 8 -target 8 `
    -bootclasspath $androidJar -d (Join-Path $tmp 'cls') $files
if ($LASTEXITCODE -ne 0) { throw 'shim compilation failed' }
New-Item -ItemType Directory -Force (Join-Path $root 'app\libs') | Out-Null
& (Join-Path $jdkHome 'bin\jar.exe') --create --file (Join-Path $root 'app\libs\javax-shim.jar') -C (Join-Path $tmp 'cls') .
Copy-Item (Join-Path $root 'app\libs\javax-shim.jar') (Join-Path $root 'tools\harness\libs\javax-shim.jar') -Force
Write-Host "wrote app/libs/javax-shim.jar (compiled against android.jar)"
# verify against android.jar: every java.* API referenced by the shim must exist there
& python (Join-Path $root 'tools\harness\check_shim_api.py') (Join-Path $root 'app\libs\javax-shim.jar') $androidJar
if ($LASTEXITCODE -ne 0) { throw 'shim API check failed' }
