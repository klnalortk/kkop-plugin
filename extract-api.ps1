<#
============================================================================
  Extract a real Bukkit API jar from your Minecraft server installation
  ------------------------------------------------------------------
  KKOP v4.2.3 helper script  |  Bukkit / Arclight 1.20.1

  WHY THIS EXISTS
  ---------------
  paper-api is a SNAPSHOT artifact: the real file in the repository is named
  with a timestamp (paper-api-1.20.1-R0.1-20230612.114412-xx.jar), so the
  plain name "paper-api-1.20.1-R0.1-SNAPSHOT.jar" cannot be downloaded
  directly. Public repositories are also often unreachable.

  You do not need to download anything: your Arclight server already ships
  the Bukkit API. This script locates it and extracts a clean API jar.

  USAGE
  -----
    Set-ExecutionPolicy -Scope Process Bypass
    .\extract-api.ps1 -ServerDir "D:\errdzg\MSL\Server5"

  Or set the environment variable first:

    $env:SERVER_DIR = "D:\errdzg\MSL\Server5"
    .\extract-api.ps1

  PARAMETERS
  ----------
    -ServerDir   Server root folder to scan (recursive).
    -SourceJar   Optional: a specific jar to extract from, skipping the scan.
    -OutFile     Output path. Default: libs\paper-api-1.20.1.jar

  OUTPUT
  ------
    libs\paper-api-1.20.1.jar  containing org/bukkit/** from the real server.
============================================================================
#>
param(
  [string]$ServerDir = $(if ($env:SERVER_DIR) { $env:SERVER_DIR } else { "D:\errdzg\MSL\Server5" }),
  [string]$SourceJar = "",
  [string]$OutFile   = "libs\paper-api-1.20.1.jar"
)

$ErrorActionPreference = "Stop"
try { [Console]::OutputEncoding = [System.Text.Encoding]::UTF8 } catch { }

Add-Type -AssemblyName System.IO.Compression.FileSystem

function Info($m) { Write-Host "[api] $m" -ForegroundColor Cyan }
function Ok($m)   { Write-Host "[OK ] $m" -ForegroundColor Green }
function Err($m)  { Write-Host "[ERR] $m" -ForegroundColor Red }

$OutFull = Join-Path (Get-Location).Path $OutFile
$outDir  = Split-Path -Parent $OutFull
if (-not (Test-Path $outDir)) { New-Item -ItemType Directory -Path $outDir | Out-Null }

# ------------------------------------------------------------------ locate
$jar = $null

if ($SourceJar -and (Test-Path $SourceJar)) {
  $jar = (Resolve-Path $SourceJar).Path
  Info "Using specified jar: $jar"
} else {
  if (-not $ServerDir) {
    Err "No server folder given."
    Err '  Run:  .\extract-api.ps1 -ServerDir "D:\errdzg\MSL\Server5"'
    Err '  Or:   $env:SERVER_DIR = "D:\errdzg\MSL\Server5"'
    exit 1
  }
  if (-not (Test-Path $ServerDir)) {
    Write-Host "[WARN] Default folder not found: $ServerDir" -ForegroundColor Yellow
    $ServerDir = Read-Host "Enter your Arclight server folder path"
    if (-not $ServerDir -or -not (Test-Path $ServerDir)) {
      Err "Folder not found: $ServerDir"
      exit 1
    }
  }

  Info "Scanning $ServerDir for a jar containing org/bukkit/Bukkit.class ..."
  $jars = Get-ChildItem -Path $ServerDir -Recurse -Filter *.jar -ErrorAction SilentlyContinue
  Info ("Candidate jars: " + $jars.Count)

  foreach ($j in $jars) {
    try {
      $z = [System.IO.Compression.ZipFile]::OpenRead($j.FullName)
      $hit = $z.Entries | Where-Object { $_.FullName -eq "org/bukkit/Bukkit.class" } | Select-Object -First 1
      $z.Dispose()
      if ($hit) {
        $jar = $j.FullName
        Ok ("Found Bukkit API: " + $jar)
        break
      }
    } catch { }
  }
}

if (-not $jar) {
  Err "No jar containing org/bukkit/Bukkit.class was found."
  Err "Check that ServerDir points at your Arclight server root."
  exit 1
}

# ------------------------------------------------------------------ extract
Info "Extracting org/bukkit/** ..."
$tmp = Join-Path ([System.IO.Path]::GetTempPath()) ("bukkiextract_" + [System.Guid]::NewGuid().ToString("N"))
New-Item -ItemType Directory -Path $tmp | Out-Null

$count = 0
try {
  $z = [System.IO.Compression.ZipFile]::OpenRead($jar)
  $entries = $z.Entries | Where-Object { $_.FullName -like "org/bukkit/*" }
  foreach ($e in $entries) {
    if ($e.FullName.EndsWith("/")) { continue }
    $dest = Join-Path $tmp $e.FullName
    $d = Split-Path -Parent $dest
    if (-not (Test-Path $d)) { New-Item -ItemType Directory -Path $d | Out-Null }
    [System.IO.Compression.ZipFileExtensions]::ExtractToFile($e, $dest, $true)
    $count++
  }
  $z.Dispose()
} catch {
  Err ("Extraction failed: " + $_.Exception.Message)
  Remove-Item $tmp -Recurse -Force -ErrorAction SilentlyContinue
  exit 1
}

if ($count -eq 0) {
  Err "No org/bukkit classes were extracted."
  Remove-Item $tmp -Recurse -Force -ErrorAction SilentlyContinue
  exit 1
}
Info ("Extracted " + $count + " class/resource entries")

# ------------------------------------------------------------------- package
if (Test-Path $OutFull) { Remove-Item $OutFull -Force }
Add-Type -AssemblyName System.IO.Compression
[System.IO.Compression.ZipFile]::CreateFromDirectory($tmp, $OutFull,
  [System.IO.Compression.CompressionLevel]::Optimal, $false)
Remove-Item $tmp -Recurse -Force -ErrorAction SilentlyContinue

if (Test-Path $OutFull) {
  $kb = [math]::Round((Get-Item $OutFull).Length / 1KB, 1)
  Ok ("Created: " + $OutFull + "  (" + $kb + " KB, " + $count + " entries)")
  Write-Host ""
  Info "Now run:  .\build.bat   (or .\build.ps1)"
} else {
  Err "Packaging failed."
  exit 1
}
