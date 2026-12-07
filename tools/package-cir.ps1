param(
    [string]$ProjectRoot = "D:\software\decompile-tools\CreateCIRAddition",
    [string]$Version = ""
)

# Build a runnable Create CIR Addition jar without Gradle:
# compile (local javac harness) -> copy resources -> expand @key@ placeholders -> jar.
# Mirrors build.gradle's processResources (this project uses @key@, not ${key}).

$ErrorActionPreference = "Stop"
$Jdk = "C:\Program Files\Java\jdk-21"
$Jar = Join-Path $Jdk "bin\jar.exe"
$Utf8NoBom = New-Object System.Text.UTF8Encoding($false)

$propsPath = Join-Path $ProjectRoot "gradle.properties"
$props = @{}
foreach ($line in Get-Content -LiteralPath $propsPath) {
    if ($line -match '^\s*([A-Za-z0-9_.]+)\s*=\s*(.*)$') { $props[$matches[1]] = $matches[2].Trim() }
}
if ([string]::IsNullOrWhiteSpace($Version)) {
    if (-not $props.ContainsKey('mod_version')) { throw "mod_version missing from gradle.properties" }
    $Version = $props['mod_version']
}

& powershell -NoProfile -ExecutionPolicy Bypass -File (Join-Path $ProjectRoot "tools\compile-cir.ps1") `
    -ProjectRoot $ProjectRoot -OutDir (Join-Path $ProjectRoot "build\package\classes")
if ($LASTEXITCODE -ne 0) { throw "compile failed" }

$classes = Join-Path $ProjectRoot "build\package\classes"
Copy-Item (Join-Path $ProjectRoot "src\main\resources\*") $classes -Recurse -Force

# Expand @key@ placeholders exactly like processResources did.
$tomlPath = Join-Path $classes "META-INF\neoforge.mods.toml"
$toml = [System.IO.File]::ReadAllText($tomlPath, $Utf8NoBom)
foreach ($m in [regex]::Matches($toml, '@([A-Za-z0-9_.]+)@')) {
    $key = $m.Groups[1].Value
    if ($props.ContainsKey($key)) { $toml = $toml.Replace($m.Value, $props[$key]) }
}
[System.IO.File]::WriteAllText($tomlPath, $toml, $Utf8NoBom)

if (Test-Path (Join-Path $ProjectRoot "LICENSE")) { Copy-Item (Join-Path $ProjectRoot "LICENSE") $classes -Force }

$libs = Join-Path $ProjectRoot "build\libs"
New-Item -ItemType Directory -Force -Path $libs | Out-Null
$target = Join-Path $libs ("create_cir_addition-$Version.jar")
if (Test-Path $target) { Remove-Item $target -Force }

# jar --create without --manifest regenerates a bare MANIFEST and DROPS MixinConfigs,
# which silently disables every mixin in the mod (that is what happened to 3.5.1).
# Always emit our own manifest, with CRLF line endings and a trailing blank line.
$manifestPath = Join-Path $ProjectRoot "build\package\MANIFEST.MF"
$manifestText = "Manifest-Version: 1.0`r`nImplementation-Version: $Version`r`nMixinConfigs: createciraddition.mixins.json`r`n`r`n"
[System.IO.File]::WriteAllText($manifestPath, $manifestText, $Utf8NoBom)

& $Jar --create --file $target --manifest $manifestPath -C $classes .
if ($LASTEXITCODE -ne 0) { throw "jar failed" }

$hash = (Get-FileHash $target -Algorithm SHA256).Hash
$size = (Get-Item $target).Length
Write-Host ("JAR OK  {0}  {1} bytes  sha256={2}" -f $target, $size, $hash)
