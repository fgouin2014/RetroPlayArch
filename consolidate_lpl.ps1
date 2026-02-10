
$sourceDir = "c:\androidProject\RetroPlayArch\backup_playlists\original_pulled"
$targetDir = "c:\androidProject\RetroPlayArch\pulled_playlists\playlists"

if (-not (Test-Path $targetDir)) {
    New-Item -ItemType Directory -Path $targetDir -Force
}

# Clear existing LPLs in target
Remove-Item "$targetDir\*.lpl" -Force

$masterPlaylists = @{} # Key: SystemName, Value: LplObject

$files = Get-ChildItem -Path $sourceDir -Filter *.lpl
Write-Host "Found $($files.Count) playlists in backup."

foreach ($file in $files) {
    $filePath = $file.FullName
    $fileName = $file.Name
    Write-Host "Processing $fileName..."
    
    try {
        $rawJson = Get-Content $filePath -Raw
        if ([string]::IsNullOrWhiteSpace($rawJson)) { continue }
        
        $content = $rawJson | ConvertFrom-Json
        $items = $content.items
        
        foreach ($item in $items) {
            # 1. Resolve Target System Name
            $targetSystem = $item.db_name
            if ([string]::IsNullOrWhiteSpace($targetSystem)) {
                $targetSystem = $fileName # Fallback
            }
            
            # Normalize extension
            if (-not $targetSystem.EndsWith(".lpl", [System.StringComparison]::OrdinalIgnoreCase)) {
                $targetSystem += ".lpl"
            }
            
            # 2. Initialize Master Playlist Object if new
            if (-not $masterPlaylists.ContainsKey($targetSystem)) {
                $masterPlaylists[$targetSystem] = @{
                    version              = "1.5"
                    default_core_path    = $content.default_core_path
                    default_core_name    = $content.default_core_name
                    label_display_mode   = 0
                    right_thumbnail_mode = 0
                    left_thumbnail_mode  = 0
                    sort_mode            = 0
                    items                = New-Object System.Collections.Generic.List[PSObject]
                }
            }
            
            # 3. Add item (de-duplicate by path)
            $isDuplicate = $false
            foreach ($existing in $masterPlaylists[$targetSystem].items) {
                if ($existing.path -eq $item.path) {
                    $isDuplicate = $true
                    break
                }
            }
            
            if (-not $isDuplicate) {
                # Ensure db_name is set correctly for the item
                $item.db_name = $targetSystem
                $masterPlaylists[$targetSystem].items.Add($item)
            }
        }
    }
    catch {
        $err = "Error processing $fileName"
        Write-Warning $err
    }
}

# Write back consolidated files
foreach ($system in $masterPlaylists.Keys) {
    $outputPath = Join-Path $targetDir $system
    $itemCount = $masterPlaylists[$system].items.Count
    Write-Host "Writing: $system ($itemCount games)"
    
    # Sort items by label
    $sortedItems = $masterPlaylists[$system].items | Sort-Object -Property label
    
    $outputObj = @{
        version              = $masterPlaylists[$system].version
        default_core_path    = $masterPlaylists[$system].default_core_path
        default_core_name    = $masterPlaylists[$system].default_core_name
        label_display_mode   = $masterPlaylists[$system].label_display_mode
        right_thumbnail_mode = $masterPlaylists[$system].right_thumbnail_mode
        left_thumbnail_mode  = $masterPlaylists[$system].left_thumbnail_mode
        sort_mode            = $masterPlaylists[$system].sort_mode
        items                = $sortedItems
    }
    
    $json = $outputObj | ConvertTo-Json -Depth 10
    [System.IO.File]::WriteAllText($outputPath, $json)
}

Write-Host "Consolidation complete. Total systems: $($masterPlaylists.Count)"
