param([string]$Game = '', [string]$VersionDir = '', [string]$TaczPack = '')
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.IO.Compression.FileSystem

$Root = Split-Path -Parent $MyInvocation.MyCommand.Path
$localPaths = Join-Path $Root 'local.paths.ps1'
if (Test-Path -LiteralPath $localPaths) {
    . $localPaths
}
if ([string]::IsNullOrWhiteSpace($Game)) { $Game = $env:MC_GAME_DIR }
if ([string]::IsNullOrWhiteSpace($VersionDir)) { $VersionDir = $env:MC_VERSION_DIR }
if ([string]::IsNullOrWhiteSpace($TaczPack)) { $TaczPack = $env:MC_TACZ_PACK }
if ([string]::IsNullOrWhiteSpace($Game) -or [string]::IsNullOrWhiteSpace($VersionDir)) {
    throw "Missing local Minecraft paths. Create a gitignored local.paths.ps1 or pass -Game <mcDir> -VersionDir <versionDir> (or set MC_GAME_DIR / MC_VERSION_DIR)."
}
$Lib  = Join-Path $Game 'libraries'
$Mods = Join-Path $VersionDir 'mods'
$TangyuanJar = Join-Path $Root '..\Tangyuan\build\tangyuan-0.28.1.jar'
if (!(Test-Path -LiteralPath $TangyuanJar)) {
    $latestTy = Get-ChildItem (Join-Path $Root '..\Tangyuan\build') -Filter 'tangyuan-*.jar' -ErrorAction SilentlyContinue | Sort-Object Name -Descending | Select-Object -First 1
    if ($latestTy) { $TangyuanJar = $latestTy.FullName }
}
if (!(Test-Path -LiteralPath $TangyuanJar)) {
    throw "Missing Tangyuan API jar: $TangyuanJar. Build Tangyuan first."
}
Write-Host "[Build] Using Tangyuan: $TangyuanJar"
$MtsJar = "$Mods\Immersive Vehicles-1.20.1-24.0.0.jar"
if (!(Test-Path -LiteralPath $MtsJar)) {
    throw "Missing MTS jar: $MtsJar"
}
$TaczJar = "$Mods\tacz-1.20.1-1.1.8-hotfix2.jar"
if (!(Test-Path -LiteralPath $TaczJar)) {
    throw "Missing TACZ jar: $TaczJar"
}
$GeckoJar = "$Mods\geckolib-forge-1.20.1-4.8.2.jar"
if (!(Test-Path -LiteralPath $GeckoJar)) {
    throw "Missing GeckoLib jar: $GeckoJar"
}
$SuperbWarfareJar = "$Mods\superbwarfare-0.8.9.2-mc1.20.1-65d985a64-all.jar"
if (!(Test-Path -LiteralPath $SuperbWarfareJar)) {
    throw "Missing SuperbWarfare jar: $SuperbWarfareJar"
}
$TlmJar = "$Mods\touhoulittlemaid-1.5.3-forge+mc1.20.1.jar"
if (!(Test-Path -LiteralPath $TlmJar)) {
    throw "Missing TouhouLittleMaid jar: $TlmJar"
}
$OpenYsmJar = "$Mods\openysm-forge-2.6.6.6.jar"
if (!(Test-Path -LiteralPath $OpenYsmJar)) {
    throw "Missing OpenYSM jar: $OpenYsmJar"
}
$LwjglGlJar = "$Lib\org\lwjgl\lwjgl-opengl\3.3.1\lwjgl-opengl-3.3.1.jar"
if (!(Test-Path -LiteralPath $LwjglGlJar)) {
    throw "Missing LWJGL OpenGL jar: $LwjglGlJar"
}
$LwjglCoreJar = "$Lib\org\lwjgl\lwjgl\3.3.1\lwjgl-3.3.1.jar"
if (!(Test-Path -LiteralPath $LwjglCoreJar)) {
    throw "Missing LWJGL core jar: $LwjglCoreJar"
}
$GuiClockJar = "$Mods\guiclock-1.20.1-4.7.jar"
$CollectiveJar = "$Mods\collective-1.20.1-8.13.jar"
$PlayerReviveJar = "$Mods\PlayerRevive_FORGE_v2.0.31_mc1.20.1.jar"
$RecruitsJar = "$Mods\recruits-1.20.1-1.15.2.jar"
$CreateJetpackJar = "$Mods\create_jetpack-forge-4.4.6.jar"
$JourneyMapJar = "$Mods\journeymap-1.20.1-5.10.3-forge.jar"
$MaoPhoneJar = "$Mods\maophone_trial-1.7.367.jar"
$DragonLibJar = "$Mods\dragonlib-3.0.29+mc1.20.1-forge.jar"
$FtbChunksJar = "$Mods\ftb-chunks-forge-2001.3.6.jar"
$FtbLibraryJar = "$Mods\ftb-library-forge-2001.2.10.jar"
foreach ($hj in @($GuiClockJar, $CollectiveJar, $PlayerReviveJar, $RecruitsJar, $CreateJetpackJar, $JourneyMapJar, $MaoPhoneJar, $DragonLibJar, $FtbChunksJar, $FtbLibraryJar)) {
    if (!(Test-Path -LiteralPath $hj)) { throw "Missing HUD target jar: $hj" }
}

$Build   = Join-Path $Root 'build'
$out     = Join-Path $Build ([guid]::NewGuid().ToString())
$classes = Join-Path $out 'classes'
New-Item -ItemType Directory -Path $classes -Force | Out-Null

# Extract embedded SimpleBedrockModel 2.5.1 jar from SuperbWarfare jarjar
$SbmJar = Join-Path $out 'simplebedrockmodel-2.5.1.jar'
$zip = [System.IO.Compression.ZipFile]::OpenRead($SuperbWarfareJar)
try {
    $entry = $zip.GetEntry('META-INF/jarjar/simplebedrockmodel-2.5.1-forge-mc1.20.1.jar')
    if ($null -eq $entry) {
        throw "Missing META-INF/jarjar/simplebedrockmodel-2.5.1-forge-mc1.20.1.jar inside $SuperbWarfareJar"
    }
    [System.IO.Compression.ZipFileExtensions]::ExtractToFile($entry, $SbmJar, $true)
} finally {
    $zip.Dispose()
}

# Extract nested mae-1.1.4.jar from SimpleBedrockModel jarjar (compile-time superinterface Skeleton)
$MaeJar = Join-Path $out 'mae-1.1.4.jar'
$sbmZip = [System.IO.Compression.ZipFile]::OpenRead($SbmJar)
try {
    $maeEntry = $sbmZip.GetEntry('META-INF/jarjar/mae-1.1.4.jar')
    if ($null -eq $maeEntry) {
        throw "Missing META-INF/jarjar/mae-1.1.4.jar inside $SbmJar"
    }
    [System.IO.Compression.ZipFileExtensions]::ExtractToFile($maeEntry, $MaeJar, $true)
} finally {
    $sbmZip.Dispose()
}

# Extract embedded flightlib jar from create_jetpack jarjar
$FlightlibJar = Join-Path $out 'flightlib-2.2.2.jar'
$cjZip = [System.IO.Compression.ZipFile]::OpenRead($CreateJetpackJar)
try {
    $flEntry = $cjZip.GetEntry('META-INF/jarjar/flightlib-forge-2.2.2.jar')
    if ($null -eq $flEntry) {
        throw "Missing META-INF/jarjar/flightlib-forge-2.2.2.jar inside $CreateJetpackJar"
    }
    [System.IO.Compression.ZipFileExtensions]::ExtractToFile($flEntry, $FlightlibJar, $true)
} finally {
    $cjZip.Dispose()
}

$gson = "$Lib\com\google\code\gson\gson\2.10.1\gson-2.10.1.jar"
$cp = @(
    $gson,
    $TangyuanJar,
    $MtsJar,
    $TaczJar,
    $GeckoJar,
    $SbmJar,
    $MaeJar,
    $TlmJar,
    $OpenYsmJar,
    $LwjglGlJar,
    $LwjglCoreJar,
    $GuiClockJar,
    $CollectiveJar,
    $PlayerReviveJar,
    $RecruitsJar,
    $CreateJetpackJar,
    $FlightlibJar,
    $JourneyMapJar,
    $MaoPhoneJar,
    $SuperbWarfareJar,
    $DragonLibJar,
    $FtbChunksJar,
    $FtbLibraryJar,
    "$Lib\it\unimi\dsi\fastutil\8.5.9\fastutil-8.5.9.jar",
    "$Lib\net\minecraftforge\mergetool\1.1.5\mergetool-1.1.5-api.jar",
    "$Lib\net\minecraftforge\eventbus\6.0.5\eventbus-6.0.5.jar",
    "$Lib\net\minecraftforge\forgespi\7.0.1\forgespi-7.0.1.jar",
    "$Lib\org\apache\maven\maven-artifact\3.8.5\maven-artifact-3.8.5.jar",
    "$Lib\net\minecraft\client\1.20.1-20230612.114412\client-1.20.1-20230612.114412-srg.jar",
    "$Lib\net\minecraftforge\forge\1.20.1-47.4.11\forge-1.20.1-47.4.11-universal.jar",
    "$Lib\net\minecraftforge\fmlcore\1.20.1-47.4.11\fmlcore-1.20.1-47.4.11.jar",
    "$Lib\net\minecraftforge\fmlloader\1.20.1-47.4.11\fmlloader-1.20.1-47.4.11.jar",
    "$Lib\net\minecraftforge\javafmllanguage\1.20.1-47.4.11\javafmllanguage-1.20.1-47.4.11.jar",
    "$Lib\org\spongepowered\mixin\0.8.5\mixin-0.8.5.jar",
    "$Lib\org\apache\logging\log4j\log4j-api\2.19.0\log4j-api-2.19.0.jar",
    "$Lib\com\electronwill\night-config\core\3.6.4\core-3.6.4.jar",
    "$Lib\com\electronwill\night-config\toml\3.6.4\toml-3.6.4.jar",
    "$Lib\org\joml\joml\1.10.5\joml-1.10.5.jar",
    "$Lib\commons-codec\commons-codec\1.15\commons-codec-1.15.jar",
    "$Lib\org\ow2\asm\asm\9.8\asm-9.8.jar",
    "$Lib\org\ow2\asm\asm-tree\9.8\asm-tree-9.8.jar"
) -join ';'

$asm = "$Lib\org\ow2\asm\asm\9.8\asm-9.8.jar;$Lib\org\ow2\asm\asm-tree\9.8\asm-tree-9.8.jar"

$sources = (Get-ChildItem "$Root\src" -Recurse -Filter *.java).FullName
javac --release 17 -encoding UTF-8 -proc:none -cp $cp -d $classes $sources
if ($LASTEXITCODE) { throw 'ShanhaiScroll compile failed' }

javac --release 17 -encoding UTF-8 -proc:none -cp $asm -d $out "$Root\test\ApiBoundaryCheck.java"
if ($LASTEXITCODE) { throw 'ApiBoundaryCheck compile failed' }
java -ea -cp "$out;$asm" shanhaiscroll.verify.ApiBoundaryCheck $classes
if ($LASTEXITCODE) { throw 'ApiBoundaryCheck failed' }

$verifyJars = @(
    $gson,
    $MtsJar,
    $TaczJar,
    $GeckoJar,
    $SbmJar,
    $MaeJar,
    $TlmJar,
    $OpenYsmJar,
    $LwjglGlJar,
    $GuiClockJar,
    $CollectiveJar,
    $PlayerReviveJar,
    $RecruitsJar,
    $CreateJetpackJar,
    $FlightlibJar,
    $JourneyMapJar,
    $MaoPhoneJar,
    $SuperbWarfareJar,
    $DragonLibJar,
    $FtbChunksJar,
    $FtbLibraryJar,
    "$Lib\org\joml\joml\1.10.5\joml-1.10.5.jar",
    "$Lib\commons-codec\commons-codec\1.15\commons-codec-1.15.jar",
    "$Lib\net\minecraftforge\forge\1.20.1-47.4.11\forge-1.20.1-47.4.11-client.jar",
    "$Lib\net\minecraft\client\1.20.1-20230612.114412\client-1.20.1-20230612.114412-srg.jar",
    "$Lib\net\minecraftforge\forge\1.20.1-47.4.11\forge-1.20.1-47.4.11-universal.jar"
)
javac --release 17 -encoding UTF-8 -proc:none -cp $asm -d $out "$Root\test\MixinVerifyCheck.java"
if ($LASTEXITCODE) { throw 'MixinVerifyCheck compile failed' }
java -ea -cp "$out;$asm" shanhaiscroll.verify.MixinVerifyCheck "$Root\resources\shanhaiscroll.mixins.json" $classes @verifyJars
if ($LASTEXITCODE) { throw 'MixinVerifyCheck failed' }

$log4j = "$Lib\org\apache\logging\log4j\log4j-api\2.19.0\log4j-api-2.19.0.jar;$Lib\org\apache\logging\log4j\log4j-core\2.19.0\log4j-core-2.19.0.jar"
$pfCp = "$classes;$asm;$log4j;$Lib\org\spongepowered\mixin\0.8.5\mixin-0.8.5.jar"
javac --release 17 -encoding UTF-8 -proc:none -cp $pfCp -d $out "$Root\test\MixinPreflightCheck.java"
if ($LASTEXITCODE) { throw 'MixinPreflightCheck compile failed' }
java -ea -cp "$out;$pfCp" shanhaiscroll.verify.MixinPreflightCheck "$Root\resources\shanhaiscroll.mixins.json" $classes @verifyJars
if ($LASTEXITCODE) { throw 'MixinPreflightCheck failed' }

$cubeCp = "$classes;$asm;$gson;$TaczJar;$Lib\com\google\guava\guava\31.1-jre\guava-31.1-jre.jar"
javac --release 17 -encoding UTF-8 -proc:none -cp $cubeCp -d $out "$Root\test\CubeJsonCheck.java"
if ($LASTEXITCODE) { throw 'CubeJsonCheck compile failed' }
$pack = $TaczPack
$packArgs = @()
if (![string]::IsNullOrWhiteSpace($pack) -and (Test-Path -LiteralPath $pack)) { $packArgs += $pack }
java -ea -cp "$out;$cubeCp" shanhaiscroll.verify.CubeJsonCheck @packArgs
if ($LASTEXITCODE) { throw 'CubeJsonCheck failed' }

$jar = Join-Path $Build 'shanhaiscroll-0.18.2.jar'
jar cfm $jar "$Root\manifest.mf" -C $classes . -C "$Root\resources" .
if ($LASTEXITCODE) { throw 'Packaging failed' }

# Verify MTS projection selection (shadow pass vs main pass vs fallbacks) and blend-lock helper.
$projCp = "$jar;$Lib\org\joml\joml\1.10.5\joml-1.10.5.jar"
javac --release 17 -encoding UTF-8 -proc:none -cp $projCp -d $out "$Root\test\MtsProjectionCheck.java"
if ($LASTEXITCODE) { throw 'MtsProjectionCheck compile failed' }
java -ea -cp "$out;$projCp" shanhaiscroll.mts.MtsProjectionCheck
if ($LASTEXITCODE) { throw 'MtsProjectionCheck failed' }

# Verify the optional bridge with no Fangtang, then with locally available releases.
$ftBuild = Join-Path $Root '..\Fangtang\build'
javac --release 17 -encoding UTF-8 -proc:none -cp $jar -d $out "$Root\test\MtsColdFallback.java"
if ($LASTEXITCODE) { throw 'MTS fallback test compile failed' }
java -ea -cp "$out;$jar" shanhaiscroll.verify.MtsColdFallback
if ($LASTEXITCODE) { throw 'MTS fallback failed' }
if (Test-Path -LiteralPath "$ftBuild\fangtang-0.3.0.jar") {
    java -ea -cp "$out;$jar;$ftBuild\fangtang-0.3.0.jar" shanhaiscroll.verify.MtsColdFallback
    if ($LASTEXITCODE) { throw 'MTS legacy fallback failed' }
}
if (Test-Path -LiteralPath "$ftBuild\fangtang-0.3.1.jar") {
    $bridgeCp = "$jar;$ftBuild\fangtang-0.3.1.jar;$TangyuanJar;$Lib\org\joml\joml\1.10.5\joml-1.10.5.jar"
    javac --release 17 -encoding UTF-8 -proc:none -cp $bridgeCp -d $out "$Root\test\MtsColdIntegration.java"
    if ($LASTEXITCODE) { throw 'MTS integration compile failed' }
    java -ea -cp "$out;$bridgeCp" fangtang.core.MtsColdIntegration
    if ($LASTEXITCODE) { throw 'MTS cold cache integration failed' }
}

# Verify jar contains zero test/verify classes and includes pack.mcmeta
$entries = jar tf $jar
$bad = $entries | Where-Object { $_ -match 'Check\.class$|/verify/' }
if ($bad) { throw "Forbidden test classes found in jar: $($bad -join ', ')" }
if (!($entries -contains 'pack.mcmeta')) { throw 'Missing pack.mcmeta in packaged jar' }
if (!($entries -contains 'icon.png')) { throw 'Missing icon.png in packaged jar' }
if (!($entries -contains 'META-INF/LICENSE')) { throw 'Missing META-INF/LICENSE in packaged jar' }
Write-Output "ShanhaiScroll jar cleanliness check PASSED ($($entries.Count) entries, 0 test classes, pack.mcmeta, icon.png & META-INF/LICENSE present)"

Get-FileHash $jar
