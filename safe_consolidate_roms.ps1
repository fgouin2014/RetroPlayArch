
$romRoot = "K:\roms"
$masterDir = "$romRoot\FBNeo - Arcade Games"
$archiveDir = "$masterDir\_ARCHIVES_VIEILLES_VERSIONS"

if (!(Test-Path $archiveDir)) { New-Item -ItemType Directory -Path $archiveDir -Force }

$sources = @(
    "$romRoot\MAME 2003-Plus - SEGA Arcade Classic",
    "$romRoot\mame"
)

# Function to determine target subfolder based on filename or metadata
function Get-TargetSubFolder($fileName, $sourceDirName) {
    if ($sourceDirName -like "*SEGA*") { return "Sega" }
    # Try to find if this file already exists in any subfolder of Master
    $existing = Get-ChildItem -Path $masterDir -Filter $fileName -Recurse | Select-Object -First 1
    if ($existing) {
        return Split-Path $existing.Directory.FullName -Leaf
    }
    return "Others" # Fallback
}

foreach ($source in $sources) {
    if (!(Test-Path $source)) { continue }
    $sourceDirName = Split-Path $source -Leaf
    Write-Host "Processing Source: $sourceDirName"
    
    $files = Get-ChildItem -Path $source -File -Recurse
    foreach ($file in $files) {
        $targetSub = Get-TargetSubFolder $file.Name $sourceDirName
        $targetPath = "$masterDir\$targetSub\$($file.Name)"
        
        # Ensure target subfolder exists
        if (!(Test-Path "$masterDir\$targetSub")) { New-Item -ItemType Directory -Path "$masterDir\$targetSub" -Force }

        if (Test-Path $targetPath) {
            $destFile = Get-Item $targetPath
            if ($file.Length -eq $destFile.Length) {
                Write-Host "  [SKIP] Identical: $($file.Name)"
                # Safe to delete original since it's an identical duplicate
                Remove-Item $file.FullName -Force
            }
            else {
                Write-Host "  [ARCHIVE] Version Conflict: $($file.Name) ($($file.Length) vs $($destFile.Length) bytes)"
                $newArchiveName = "$($file.BaseName)_$($sourceDirName)_vOLD$($file.Extension)"
                Move-Item -Path $file.FullName -Destination "$archiveDir\$newArchiveName" -Force
            }
        }
        else {
            Write-Host "  [MOVE] Original Location: $($file.Name) -> $targetSub"
            Move-Item -Path $file.FullName -Destination $targetPath -Force
        }
    }
    
    # Cleanup empty source subfolders
    Get-ChildItem -Path $source -Directory -Recurse | Where-Object { (Get-ChildItem $_.FullName -Recurse | Measure-Object).Count -eq 0 } | Remove-Item -Recurse -Force
}

Write-Host "Consolidation Complete."
