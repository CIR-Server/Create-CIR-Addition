# Run after compiling the main project. This classpath is independent of the game process.
param(
    [string]$ProjectRoot = (Resolve-Path "$PSScriptRoot\..\..").Path,
    [string]$GameJar,
    [string]$ModJar,
    [string]$ClasspathFile,
    [string]$JdkHome = $env:JAVA_HOME
)
$ErrorActionPreference = 'Stop'
$javac = if ($JdkHome) { Join-Path $JdkHome 'bin\javac.exe' } else { 'javac' }
$java = if ($JdkHome) { Join-Path $JdkHome 'bin\java.exe' } else { 'java' }
if (!$ModJar) {
    $version = (Select-String -LiteralPath (Join-Path $ProjectRoot 'gradle.properties') -Pattern '^mod_version=(.+)$').Matches[0].Groups[1].Value.Trim()
    $ModJar = Join-Path $ProjectRoot "build\libs\create_cir_addition-$version.jar"
}
if (!$ClasspathFile) { $ClasspathFile = Join-Path $ProjectRoot 'build\compile-cache\classpath.txt' }
$deps = (Get-Content -LiteralPath $ClasspathFile -Raw).Trim().Split(';')
if (!$GameJar) { $GameJar = $deps | Where-Object { $_ -match '(client|server)-1\.21\.1-.*-srg\.jar$' } | Select-Object -First 1 }
if (!$GameJar) { throw 'Supply the 1.21.1 game JAR with official class names via -GameJar.' }
$deps = $deps | Where-Object {$_ -match '\\(asm|asm-commons|asm-analysis|asm-util|asm-tree|guava|failureaccess|gson|authlib|slf4j-api|log4j-api|log4j-core|sponge-mixin|commons-lang3|commons-io|commons-codec|jopt-simple|annotations|jsr305)\\|mixinextras-neoforge|neoforge-[^\\]+-universal\.jar$'}
$t = Join-Path $ProjectRoot 'build\session-checks'
$svc = Join-Path $t 'META-INF\services'
New-Item -ItemType Directory -Force -Path $svc | Out-Null
$cp = (@($t, $ModJar, $GameJar) + $deps) -join ';'
foreach ($name in 'IMixinService','IGlobalPropertyService') {
    [IO.File]::WriteAllText("$svc\org.spongepowered.asm.service.$name",'LoginMixinCheck',[Text.UTF8Encoding]::new($false))
}
& $javac -proc:none -encoding UTF-8 --release 21 -cp $cp -d $t "$PSScriptRoot\src\SessionRegression.java" "$PSScriptRoot\src\LoginMixinCheck.java"
if ($LASTEXITCODE -ne 0) { throw 'Test compilation failed' }
& $java -cp $cp SessionRegression
if ($LASTEXITCODE -ne 0) { throw 'Session regression failed' }
foreach ($side in 'SERVER','CLIENT') {
    & $java -cp $cp LoginMixinCheck $side
    if ($LASTEXITCODE -ne 0) { throw "Mixin verification failed on $side" }
}
