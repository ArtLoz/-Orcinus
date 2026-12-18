[CmdletBinding()]
param(
    # Catch2 suites built by scripts/engine.ps1: OrcaSlicer's libslic3r_tests and
    # fff_print_tests, the app facade's orca_engine_adapter_tests, and the 3D
    # view's orcinus_mesh_tree_tests.
    [string[]] $Suite = @('libslic3r_tests', 'fff_print_tests', 'orca_engine_adapter_tests', 'orcinus_mesh_tree_tests'),
    # Catch2 test spec, for example "[GCode]" or "~[Slow]".
    [string] $Filter = '',
    # adb serial when several devices are connected.
    [string] $Serial = ''
)

$ErrorActionPreference = 'Stop'
# "powershell -File" passes "a,b" as one string.
$Suite = @($Suite | ForEach-Object { $_ -split ',' } | Where-Object { $_ })
foreach ($name in $Suite) {
    if ($name -notin 'libslic3r_tests', 'fff_print_tests', 'orca_engine_adapter_tests', 'orcinus_mesh_tree_tests') {
        throw "Unknown suite $name"
    }
}
$repo = Split-Path -Parent $PSScriptRoot
$engineBuild = Join-Path $repo 'engine/build/engine-arm64'
$testData = Join-Path $repo 'upstream/OrcaSlicer/tests/data'
# Must match ENGINE_DEVICE_TEST_DIR in engine/CMakeLists.txt, which is compiled into TEST_DATA_DIR.
$deviceDir = '/data/local/tmp/orca-engine-tests'

. "$PSScriptRoot/android-tools.ps1"
$tools = Get-AndroidTools -Repo $repo
$adb = $tools.Adb
$strip = $tools.Strip
$deviceBinaries = Join-Path $engineBuild 'device'
$adbTarget = @()
if ($Serial) {
    $adbTarget = @('-s', $Serial)
}

function Invoke-Adb {
    param([Parameter(Mandatory)][string[]] $Arguments)
    & $adb @adbTarget @Arguments
    if ($LASTEXITCODE -ne 0) {
        throw "adb $($Arguments -join ' ') failed with exit code $LASTEXITCODE"
    }
}

Invoke-Adb @('shell', "rm -rf $deviceDir/data $deviceDir/tmp $deviceDir/orca && mkdir -p $deviceDir/tmp $deviceDir/orca/data $deviceDir/orca/resources")
Invoke-Adb @('push', $testData, "$deviceDir/")

# OrcaSlicer's own G-code tests read vendor profiles from PROFILES_DIR too.
if ($Suite -contains 'orca_engine_adapter_tests' -or $Suite -contains 'fff_print_tests') {
    # Same layout the app materializes: every vendor profile and the runtime
    # tables in resources; the engine installs vendor bundles into data/system.
    # The 12 000 profile files go over adb as one archive. calib holds the
    # projects OrcaSlicer ships, which the 3MF tests open.
    $orcaResources = Join-Path $repo 'upstream/OrcaSlicer/resources'
    New-Item -ItemType Directory -Force -Path $deviceBinaries | Out-Null
    $archive = Join-Path $deviceBinaries 'resources.tar'
    # The pictures PartPlate::render_logo() lays on a Bambu Lab plate, as prepareOrcaAssets packages them.
    $images = Get-ChildItem -LiteralPath (Join-Path $orcaResources 'images') -File |
        Where-Object { $_.Name -like 'bbl_bed_*.svg' -or $_.Name -eq 'orca_bed_pct_left.svg' -or $_.Name -like '*_extruder_only_area*.svg' -or $_.Name -eq 'bbl_cali_lines.svg' } |
        ForEach-Object { "images/$($_.Name)" }
    & "$env:SystemRoot\System32\tar.exe" -cf $archive -C $orcaResources profiles profiles_template info flush printers handy_models calib textures filament_mixing @images
    if ($LASTEXITCODE -ne 0) {
        throw 'Unable to archive the Orca resources'
    }
    Invoke-Adb @('push', $archive, "$deviceDir/resources.tar")
    Invoke-Adb @('shell', "tar -xf $deviceDir/resources.tar -C $deviceDir/orca/resources && rm $deviceDir/resources.tar")
}

$failed = @()
foreach ($name in $Suite) {
    $binary = Join-Path $engineBuild "tests/$($name -replace '_tests$', '')/$name"
    if (-not (Test-Path -LiteralPath $binary)) {
        throw "$binary is missing; run scripts/engine.ps1 -Stage engine -Target $name"
    }
    # Debug info makes the suites ~900 MB; the unstripped build stays for symbolizing crashes.
    New-Item -ItemType Directory -Force -Path $deviceBinaries | Out-Null
    $stripped = Join-Path $deviceBinaries $name
    & $strip --strip-debug -o $stripped $binary
    if ($LASTEXITCODE -ne 0) {
        throw "llvm-strip failed for $binary"
    }
    Invoke-Adb @('push', $stripped, "$deviceDir/$name")
    if ($name -eq 'orca_engine_adapter_tests' -and -not $Filter) {
        # The engine starts once per process: the first-run cases need their own
        # process and an empty data directory, and leave a configured one behind.
        Write-Output "=== $name [FirstRun]"
        & $adb @adbTarget shell "cd $deviceDir && chmod 755 $name && TMPDIR=$deviceDir/tmp ./$name '[FirstRun]'"
        if ($LASTEXITCODE -ne 0) {
            $failed += "$name [FirstRun]"
        }
        Invoke-Adb @('shell', "rm -rf $deviceDir/orca/data && mkdir -p $deviceDir/orca/data")
    }
    Write-Output "=== $name $Filter"
    $spec = ''
    if ($Filter) {
        $spec = "'$Filter'"
    }
    # Boost.Filesystem temp paths default to /tmp, which Android does not have.
    & $adb @adbTarget shell "cd $deviceDir && chmod 755 $name && TMPDIR=$deviceDir/tmp ./$name $spec"
    if ($LASTEXITCODE -ne 0) {
        $failed += $name
    }
}

if ($failed.Count -gt 0) {
    throw "Failed on device: $($failed -join ', ')"
}
Write-Output "All selected upstream suites passed on the device"
