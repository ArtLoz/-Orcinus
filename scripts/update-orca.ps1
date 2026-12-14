[CmdletBinding()]
param(
    [Parameter(Mandatory)]
    [ValidateNotNullOrEmpty()]
    [string] $Ref
)

$ErrorActionPreference = 'Stop'
$workspaceRoot = Split-Path -Parent $PSScriptRoot
$lockPath = Join-Path $workspaceRoot 'upstream/orca.lock.json'
$lock = Get-Content -LiteralPath $lockPath -Raw | ConvertFrom-Json
$sourcePath = Join-Path $workspaceRoot $lock.sourceDirectory
$safeSourcePath = $sourcePath.Replace('\', '/')

if (-not (Test-Path -LiteralPath (Join-Path $sourcePath '.git'))) {
    throw "Initialize the OrcaSlicer submodule before updating: $sourcePath"
}

$changes = & git -c "safe.directory=$safeSourcePath" -C $sourcePath status --porcelain
if ($LASTEXITCODE -ne 0) {
    throw 'Unable to inspect the OrcaSlicer submodule worktree'
}
if ($changes) {
    throw 'Refusing to update an OrcaSlicer worktree with local changes'
}

& git -c "safe.directory=$safeSourcePath" -C $sourcePath fetch --depth 1 origin $Ref
if ($LASTEXITCODE -ne 0) {
    throw "Unable to fetch OrcaSlicer ref $Ref"
}

& git -c "safe.directory=$safeSourcePath" -C $sourcePath checkout --detach FETCH_HEAD
if ($LASTEXITCODE -ne 0) {
    throw "Unable to check out OrcaSlicer ref $Ref"
}

$commitOutput = & git -c "safe.directory=$safeSourcePath" -C $sourcePath rev-parse HEAD
if ($LASTEXITCODE -ne 0) {
    throw 'Unable to read the updated OrcaSlicer revision'
}
$newCommit = ($commitOutput | Select-Object -First 1).Trim()
$lock.release = $Ref
$lock.commit = $newCommit
# Windows PowerShell's ConvertTo-Json and "-Encoding utf8" would add a BOM and
# its own indentation, so the file keeps its two-space layout without one.
$lockText = "{`n" + (@('repository', 'release', 'commit', 'sourceDirectory', 'license' | ForEach-Object {
    "  `"$_`": `"$($lock.$_)`""
}) -join ",`n") + "`n}`n"
[System.IO.File]::WriteAllText($lockPath, $lockText, (New-Object System.Text.UTF8Encoding $false))

Write-Output "OrcaSlicer updated to $Ref at $newCommit"
Write-Output 'Run the full build and regression fixtures, then stage the lock file and submodule pointer.'
