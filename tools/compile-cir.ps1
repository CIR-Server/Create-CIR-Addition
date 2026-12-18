param(
    [string]$ProjectRoot = "D:\software\decompile-tools\CreateCIRAddition",
    [string]$OutDir = ""
)

# Create CIR Addition local compile harness (no Gradle).
# Classpath = NeoForge 21.1.267 runtime libs + official-named MC jar + every mod jar
# in the client pack + zstd-jni. javac only resolves what is actually imported.

$ErrorActionPreference = "Stop"
$Jdk = "C:\Program Files\Java\jdk-21"
$Javac = Join-Path $Jdk "bin\javac.exe"
$Libraries = "D:\Minecraft\.minecraft\libraries"
$Mods = "D:\Minecraft\.minecraft\versions\CIR-MODPACK-v4.1\mods"
$VersionJson = "D:\Minecraft\.minecraft\versions\CIR-MODPACK-v4.1\CIR-MODPACK-v4.1.json"
$NeoForgeDir = Join-Path $Libraries "net\neoforged\neoforge\21.1.267"
$ClientJar = Join-Path $NeoForgeDir "neoforge-21.1.267-client.jar"
$UniversalJar = Join-Path $NeoForgeDir "neoforge-21.1.267-universal.jar"
$MinecraftJar = Join-Path $Libraries "net\minecraft\client\1.21.1-20240808.144430\client-1.21.1-20240808.144430-srg.jar"
$ExtraLibs = "D:\software\decompile-tools\libs"
$Cache = Join-Path $ProjectRoot "build\compile-cache"

if ([string]::IsNullOrWhiteSpace($OutDir)) { $OutDir = Join-Path $ProjectRoot "build\compile-check\classes" }
New-Item -ItemType Directory -Force -Path $OutDir, $Cache | Out-Null

function Ensure-Extracted($JarPath, $EntryName, $TargetName) {
    $target = Join-Path $Cache $TargetName
    if (-not (Test-Path $target)) {
        Add-Type -AssemblyName System.IO.Compression.FileSystem
        $zip = [System.IO.Compression.ZipFile]::OpenRead($JarPath)
        try {
            $entry = $zip.Entries | Where-Object { $_.FullName -eq $EntryName } | Select-Object -First 1
            if ($null -eq $entry) { throw "missing entry $EntryName in $JarPath" }
            [System.IO.Compression.ZipFileExtensions]::ExtractToFile($entry, $target, $true)
        } finally { $zip.Dispose() }
    }
    return $target
}

$MixinExtras = Ensure-Extracted $UniversalJar "META-INF/jarjar/mixinextras-neoforge-0.5.5.jar" "mixinextras-neoforge-0.5.5.jar"

$jars = New-Object System.Collections.Generic.List[string]
$jars.Add($ClientJar)
$jars.Add($MinecraftJar)
$jars.Add($UniversalJar)
$jars.Add($MixinExtras)
# The Create ticker exposes a Ponder interface through SmartBlockEntity.
$CreateJar = Join-Path $Mods "create-1.21.1-6.0.10.jar"
$Ponder = Ensure-Extracted $CreateJar "META-INF/jarjar/ponder-neoforge-1.0.82+mc1.21.1.jar" "ponder-neoforge-1.0.82+mc1.21.1.jar"
$jars.Add($Ponder)

$version = Get-Content $VersionJson -Raw | ConvertFrom-Json
foreach ($lib in $version.libraries) {
    $rel = $null
    if ($lib.downloads -and $lib.downloads.artifact -and $lib.downloads.artifact.path) {
        $rel = $lib.downloads.artifact.path
    } else {
        $name = [string]$lib.name
        $parts = $name.Split(":")
        if ($parts.Count -ge 3) {
            $group = $parts[0].Replace(".", "\")
            $artifact = $parts[1]
            $ver = $parts[2]
            $classifier = if ($parts.Count -ge 4) { "-" + $parts[3] } else { "" }
            $rel = "$group\$artifact\$ver\$artifact-$ver$classifier.jar"
        }
    }
    if (-not $rel) { continue }
    $full = Join-Path $Libraries $rel
    if (Test-Path $full) { $jars.Add($full) }
}

# every mod jar (client pack) - javac resolves symbols on demand.
# SKIP names with spaces / CJK brackets: javac's @argfile cannot reliably carry them.
# Copies of the mods we actually need live in $ExtraLibs under clean names.
Get-ChildItem -Path $Mods -Filter "*.jar" -File -ErrorAction SilentlyContinue |
    Where-Object { $_.Name -notmatch ' ' -and $_.Name -notlike 'create_cir_addition-*.jar' } | ForEach-Object { $jars.Add($_.FullName) }
# extra compile-only libs (zstd-jni used by network compression)
if (Test-Path $ExtraLibs) {
    Get-ChildItem -Path $ExtraLibs -Filter "*.jar" -File -ErrorAction SilentlyContinue | ForEach-Object { $jars.Add($_.FullName) }
}

$Utf8NoBom = New-Object System.Text.UTF8Encoding($false)
$cpFile = Join-Path $Cache "classpath.txt"
[System.IO.File]::WriteAllText($cpFile, (($jars | Select-Object -Unique) -join ";"), $Utf8NoBom)

$sources = Get-ChildItem -Path (Join-Path $ProjectRoot "src\main\java") -Recurse -Filter *.java | ForEach-Object { $_.FullName }
if ($sources.Count -eq 0) { throw "no sources under $ProjectRoot\src\main\java" }

if (Test-Path $OutDir) { Remove-Item -Recurse -Force $OutDir }
New-Item -ItemType Directory -Force -Path $OutDir | Out-Null

$argFile = Join-Path $Cache "javac-args.txt"
$argLines = New-Object System.Collections.Generic.List[string]
$cpValue = (Get-Content $cpFile -Raw).Trim()
# all classpath entries are space-free now, so no quoting is needed
foreach ($a in @("-encoding", "UTF-8", "-proc:none", "-nowarn", "-Xlint:none", "--release", "21",
                 "-d", $OutDir, "-cp", $cpValue)) {
    $argLines.Add($a)
}
foreach ($s in $sources) { $argLines.Add($s) }
[System.IO.File]::WriteAllLines($argFile, $argLines.ToArray(), $Utf8NoBom)

Write-Host "Compiling $($sources.Count) sources with $($jars.Count) classpath entries..."
$prevEap = $ErrorActionPreference
$ErrorActionPreference = "Continue"
$out = & $Javac "-J-Duser.language=en" "-J-Duser.country=US" "@$argFile" 2>&1
$code = $LASTEXITCODE
$ErrorActionPreference = $prevEap
$out = $out | Where-Object { "$_" -notmatch '^Note:' }
if ($code -ne 0) {
    $out | ForEach-Object { Write-Host $_ }
    Write-Host "COMPILE FAILED (exit $code)"
} else {
    if ($out) { $out | Select-Object -First 10 | ForEach-Object { Write-Host $_ } }
    Write-Host "COMPILE OK ($($sources.Count) sources)"
}
exit $code
