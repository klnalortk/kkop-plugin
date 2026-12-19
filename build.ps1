<#
============================================================================
  KKOP v5.3.0  独立构建脚本（不依赖 Gradle / gradlew） —— PowerShell 版
  适用：Windows PowerShell 5.1 与 PowerShell 7，Bukkit / Arclight 1.20.1

  用法：
      Set-ExecutionPolicy -Scope Process Bypass
      .\build.ps1

  产物：build\libs\kkop-plugin.jar

  注意：本文件必须保存为 UTF-8 with BOM。
        Windows PowerShell 5.1 默认按系统 ANSI(GBK) 读取无 BOM 的 .ps1，
        会导致中文注释与消息全部乱码，甚至把注释行误解析为命令。
============================================================================
#>
$ErrorActionPreference = "Stop"
try { [Console]::OutputEncoding = [System.Text.Encoding]::UTF8 } catch { }

$Root = Split-Path -Parent $MyInvocation.MyCommand.Path
Set-Location $Root

$LibsDir    = "libs"
$BuildDir   = "build"
$ClassesDir = Join-Path $BuildDir "classes"
$OutDir     = Join-Path $BuildDir "libs"
$OutJar     = Join-Path $OutDir "kkop-plugin.jar"
$SrcDir     = Join-Path (Join-Path "src" "main") "java"
$ResDir     = Join-Path (Join-Path "src" "main") "resources"

$GsonVer   = "2.10.1"
$GsonJar   = Join-Path $LibsDir ("gson-" + $GsonVer + ".jar")
$PaperJar  = Join-Path $LibsDir "paper-api-1.20.1.jar"
$AdvVer    = "4.14.0"
$AdvJar    = Join-Path $LibsDir ("adventure-api-" + $AdvVer + ".jar")
$AdvKeyJar = Join-Path $LibsDir ("adventure-key-" + $AdvVer + ".jar")
$BungeeJar = Join-Path $LibsDir "bungeecord-chat-1.20-R0.1.jar"
$GsonUrl   = "https://repo1.maven.org/maven2/com/google/code/gson/gson/" + $GsonVer + "/gson-" + $GsonVer + ".jar"
$AdvUrl    = "https://repo1.maven.org/maven2/net/kyori/adventure-api/" + $AdvVer + "/adventure-api-" + $AdvVer + ".jar"
$AdvKeyUrl = "https://repo1.maven.org/maven2/net/kyori/adventure-key/" + $AdvVer + "/adventure-key-" + $AdvVer + ".jar"
$BungeeUrl = "https://repo1.maven.org/maven2/net/md-5/bungeecord-chat/1.20-R0.1/bungeecord-chat-1.20-R0.1.jar"
$PaperUrls = @(
  "https://repo.papermc.io/repository/maven-public/io/papermc/paper/paper-api/1.20.1-R0.1-SNAPSHOT/paper-api-1.20.1-R0.1-SNAPSHOT.jar",
  "https://maven.aliyun.com/repository/public/io/papermc/paper/paper-api/1.20.1-R0.1-SNAPSHOT/paper-api-1.20.1-R0.1-SNAPSHOT.jar"
)

function Log($m) { Write-Host ("[build] " + $m) -ForegroundColor Cyan }
function Ok($m)  { Write-Host ("[OK] " + $m)    -ForegroundColor Green }
function Err($m) { Write-Host ("[ERR] " + $m)   -ForegroundColor Red }

# --------------------------------------------------------------- 1. 定位 JDK
Log "Locating JDK 17 ..."
$javac = $null

if ($env:JAVA_HOME -and (Test-Path (Join-Path $env:JAVA_HOME "bin\javac.exe"))) {
  $javac = Join-Path $env:JAVA_HOME "bin\javac.exe"
} else {
  $c = Get-Command javac -ErrorAction SilentlyContinue
  if ($c) { $javac = $c.Source }
}

if (-not $javac) {
  $roots = @()
  if ($env:ProgramFiles) { $roots += (Join-Path $env:ProgramFiles "Java") }
  if ($env:ProgramFiles) { $roots += (Join-Path $env:ProgramFiles "Eclipse Adoptium") }
  if ($env:ProgramFiles) { $roots += (Join-Path $env:ProgramFiles "Zulu") }
  foreach ($r in $roots) {
    if (-not (Test-Path $r)) { continue }
    $dirs = Get-ChildItem -Path $r -Directory -ErrorAction SilentlyContinue |
            Sort-Object Name -Descending
    foreach ($d in $dirs) {
      $p = Join-Path $d.FullName "bin\javac.exe"
      if (Test-Path $p) { $javac = $p; break }
    }
    if ($javac) { break }
  }
}

# Last resort: JDK bundled with the Minecraft launcher
# (e.g. %APPDATA%\.minecraft\runtime\java-runtime-beta\bin\javac.exe)
if (-not $javac -and $env:APPDATA) {
  $mcRoot = Join-Path $env:APPDATA ".minecraft\runtime"
  if (Test-Path $mcRoot) {
    $dirs = Get-ChildItem -Path $mcRoot -Directory -ErrorAction SilentlyContinue |
            Where-Object { $_.Name -like "java-runtime*" } |
            Sort-Object Name -Descending
    foreach ($d in $dirs) {
      $p = Join-Path $d.FullName "bin\javac.exe"
      if (Test-Path $p) { $javac = $p; break }
    }
  }
}

if (-not $javac) {
  Err "javac not found. Install JDK 17 and/or set JAVA_HOME."
  exit 1
}

$verOut = (& $javac -version 2>&1 | Out-String)
$major  = 0
if ($verOut -match 'javac[^\d]*(\d+)') { $major = [int]$Matches[1] }
Log ("Compiler: " + $javac + "  (Java " + $major + ")")
if ($major -lt 17) {
  Err "Java 17 or newer required, found $major."
  exit 1
}

$jarBin = Join-Path (Split-Path -Parent $javac) "jar.exe"
if (-not (Test-Path $jarBin)) {
  $jc = Get-Command jar -ErrorAction SilentlyContinue
  if ($jc) { $jarBin = $jc.Source } else { Err "jar.exe not found."; exit 1 }
}

New-Item -ItemType Directory -Force -Path $LibsDir    | Out-Null
New-Item -ItemType Directory -Force -Path $BuildDir   | Out-Null

# --------------------------------------------------------------- 2. 下拉依赖
function Fetch-Jar {
  param([string]$Url, [string]$Dest, [string]$Name)
  if (Test-Path $Dest) {
    if ((Get-Item $Dest).Length -gt 1024) { Log ("Skip (exists): " + $Name); return $true }
    Remove-Item $Dest -Force
  }
  Log ("Downloading " + $Name + " ...")
  $tmp = $Dest + ".part"
  if (Test-Path $tmp) { Remove-Item $tmp -Force }
  try {
    [Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
    $wc = New-Object System.Net.WebClient
    $wc.DownloadFile($Url, (Join-Path (Get-Location).Path $tmp))
    $wc.Dispose()
  } catch {
    Log ("  failed: " + $_.Exception.Message)
  }
  if (Test-Path $tmp) {
    if ((Get-Item $tmp).Length -gt 1024) {
      Move-Item $tmp $Dest -Force
      Ok ($Name + " downloaded")
      return $true
    }
    Remove-Item $tmp -Force
  }
  return $false
}

if (-not (Fetch-Jar -Url $GsonUrl -Dest $GsonJar -Name "gson-$GsonVer")) {
  Err "Gson download failed."
  Err ("Please download manually to: " + (Join-Path (Get-Location).Path $GsonJar))
  Err ("  " + $GsonUrl)
  exit 1
}

# paper-api 1.20.1 的编译期传递依赖：adventure-api 与 bungeecord-chat
if (-not (Fetch-Jar -Url $AdvUrl -Dest $AdvJar -Name "adventure-api-$AdvVer")) {
  Err "adventure-api download failed."
  Err ("Please download manually to: " + (Join-Path (Get-Location).Path $AdvJar))
  Err ("  " + $AdvUrl)
  exit 1
}
if (-not (Fetch-Jar -Url $AdvKeyUrl -Dest $AdvKeyJar -Name "adventure-key-$AdvVer")) {
  Err "adventure-key download failed."
  Err ("Please download manually to: " + (Join-Path (Get-Location).Path $AdvKeyJar))
  Err ("  " + $AdvKeyUrl)
  exit 1
}
if (-not (Fetch-Jar -Url $BungeeUrl -Dest $BungeeJar -Name "bungeecord-chat-1.20-R0.1")) {
  Err "bungeecord-chat download failed."
  Err ("Please download manually to: " + (Join-Path (Get-Location).Path $BungeeJar))
  Err ("  " + $BungeeUrl)
  exit 1
}

$gotPaper = $false
foreach ($u in $PaperUrls) {
  if (Fetch-Jar -Url $u -Dest $PaperJar -Name "paper-api 1.20.1") { $gotPaper = $true; break }
}
if (-not $gotPaper) {
  # Fallback: scan the Minecraft server folder for a jar that ships the Bukkit API.
  # Set SERVER_DIR first, e.g.  $env:SERVER_DIR = "D:\errdzg\MSL\Server5"
  Log "Scanning server folder for a jar containing the Bukkit API ..."
  $found = $null
  $serverDir = $env:SERVER_DIR
  if (-not $serverDir) { $serverDir = "D:\errdzg\MSL\Server5" }
  if (-not (Test-Path $serverDir)) {
    Write-Host "[WARN] Default folder not found: $serverDir" -ForegroundColor Yellow
    $serverDir = Read-Host "Enter your Arclight server folder path"
  }
  if ($serverDir -and (Test-Path $serverDir)) {
    Add-Type -AssemblyName System.IO.Compression.FileSystem
    $jars = Get-ChildItem -Path $serverDir -Recurse -Filter *.jar -ErrorAction SilentlyContinue
    foreach ($j in $jars) {
      try {
        $z = [System.IO.Compression.ZipFile]::OpenRead($j.FullName)
        $hit = $z.Entries | Where-Object { $_.FullName -eq "org/bukkit/Bukkit.class" } | Select-Object -First 1
        $z.Dispose()
        if ($hit) { $found = $j.FullName; break }
      } catch { }
    }
    if ($found) {
      Log ("Found Bukkit API in: " + $found)
      Copy-Item $found (Join-Path (Get-Location).Path $PaperJar) -Force
      $gotPaper = $true
    }
  }
}

if (-not $gotPaper) {
  Err ""
  Err "paper-api download failed (SNAPSHOT filenames are unstable)."
  Err ("Please save a Bukkit API jar manually as: " + (Join-Path (Get-Location).Path $PaperJar))
  Err ""
  Err "Fastest fix - copy it from your Arclight server, e.g.:"
  Err '  $env:SERVER_DIR = "D:\errdzg\MSL\Server5"'
  Err "  .\build.ps1"
  Err ""
  Err "Or set JAVA_HOME + SERVER_DIR and rerun. See README.md for details."
  exit 1
}

# 校验确实是 jar（PK 头）
foreach ($j in @($GsonJar, $PaperJar)) {
  $fs = [System.IO.File]::OpenRead((Join-Path (Get-Location).Path $j))
  $b0 = $fs.ReadByte(); $b1 = $fs.ReadByte(); $fs.Close()
  if (-not ($b0 -eq 0x50 -and $b1 -eq 0x4B)) {
    Err "$j is not a valid jar (probably an HTML error page). Delete and retry."
    exit 1
  }
}

# jar 可能存在但不可用：HTML 错误页、0 字节、或压根不含 org/bukkit。
# 必须在编译前校验，否则 javac 会刷出几百个"程序包 org.bukkit 不存在"。
$apiFull = Join-Path (Get-Location).Path $PaperJar
$apiUsable = $false
try {
  $z = [System.IO.Compression.ZipFile]::OpenRead($apiFull)
  $hit = $z.Entries | Where-Object { $_.FullName -eq "org/bukkit/Bukkit.class" } | Select-Object -First 1
  $z.Dispose()
  if ($hit) { $apiUsable = $true }
} catch { }

if (-not $apiUsable) {
  Err "$PaperJar does not contain org/bukkit/Bukkit.class - not a Bukkit API jar."
  Remove-Item $apiFull -Force -ErrorAction SilentlyContinue
  Err "Removed it. Run .\extract-api.ps1 to recover a real one from your server."
  exit 1
}
Ok "Bukkit API jar validated (contains org/bukkit/Bukkit.class)"

# ------------------------------------------------------------------ 3. 编译
Log "Cleaning and compiling ..."
if (Test-Path $ClassesDir) { Remove-Item $ClassesDir -Recurse -Force -ErrorAction SilentlyContinue }
New-Item -ItemType Directory -Force -Path $ClassesDir | Out-Null

$sources = Get-ChildItem -Path $SrcDir -Recurse -Filter *.java | ForEach-Object { $_.FullName }
if ($sources.Count -eq 0) { Err "No .java files found under $SrcDir"; exit 1 }
Log ("Source files: " + $sources.Count)

$sourcesFile = Join-Path (Get-Location).Path (Join-Path $BuildDir "sources.txt")
Set-Content -Path $sourcesFile -Value $sources -Encoding UTF8

$classpath = (Join-Path (Get-Location).Path $PaperJar) + ";" + (Join-Path (Get-Location).Path $GsonJar) + ";" + (Join-Path (Get-Location).Path $AdvJar) + ";" + (Join-Path (Get-Location).Path $AdvKeyJar) + ";" + (Join-Path (Get-Location).Path $BungeeJar)
$outDirAbs = Join-Path (Get-Location).Path $ClassesDir
# 关键：'@' 必须与变量拼接成字符串后作为参数传入，
# 直接写 "@$var" 会被 PowerShell 当作展开运算符而解析失败。
$argFile   = '@' + $sourcesFile

$javacArgs = @(
  '-encoding','UTF-8',
  '--release','17',
  '-nowarn',
  '-cp',$classpath,
  '-d',$outDirAbs,
  $argFile
)

& $javac $javacArgs
if ($LASTEXITCODE -ne 0) {
  Err "Compilation failed. See javac output above."
  exit 1
}
Ok "Compiled (0 error)"

# -------------------------------------------------------------- 4. 资源+Gson
Log "Copying resources ..."
if (Test-Path $ResDir) {
  Copy-Item -Path (Join-Path $ResDir "*") -Destination $outDirAbs -Recurse -Force
}

Log "Merging Gson into output (no runtime classpath dependency) ..."
$tmpGson = Join-Path (Get-Location).Path (Join-Path $BuildDir "_gson")
if (Test-Path $tmpGson) { Remove-Item $tmpGson -Recurse -Force }
New-Item -ItemType Directory -Force -Path $tmpGson | Out-Null
Add-Type -AssemblyName System.IO.Compression.FileSystem
[System.IO.Compression.ZipFile]::ExtractToDirectory((Join-Path (Get-Location).Path $GsonJar), $tmpGson)
$metaInf = Join-Path $tmpGson "META-INF"
if (Test-Path $metaInf) { Remove-Item $metaInf -Recurse -Force }
Copy-Item -Path (Join-Path $tmpGson "*") -Destination $outDirAbs -Recurse -Force

# ----------------------------------------------------------------- 5. 打包
New-Item -ItemType Directory -Force -Path $OutDir | Out-Null
$outJarAbs = Join-Path (Get-Location).Path $OutJar
if (Test-Path $outJarAbs) { Remove-Item $outJarAbs -Force }

$manifest = Join-Path (Get-Location).Path (Join-Path $BuildDir "manifest.txt")
Set-Content -Path $manifest -Value "Manifest-Version: 1.0`r`n" -Encoding ASCII

& $jarBin @('cfm', $outJarAbs, $manifest, '-C', $outDirAbs, '.')
if ($LASTEXITCODE -ne 0) {
  & $jarBin @('cf', $outJarAbs, '-C', $outDirAbs, '.')
}

if (Test-Path $outJarAbs) {
  $size = [math]::Round((Get-Item $outJarAbs).Length / 1KB, 1)
  Ok ("Built: " + $outJarAbs + "  (" + $size + " KB)")
} else {
  Err "Packaging failed."
  exit 1
}

Write-Host ""
Log ("Deploy: copy " + $OutJar + " to your server's plugins\ folder, then restart.")
Log "First run: execute in server console -> kklctpop <yourName>"
Write-Host ""
