
$playlistDir = "c:\androidProject\RetroPlayArch\pulled_playlists\playlists"
$targetRomRoot = "/storage/emulated/0/GameLibrary-Data_/roms"

$lpls = Get-ChildItem -Path $playlistDir -Filter *.lpl

foreach ($lpl in $lpls) {
    Write-Host "Normalizing paths in $($lpl.Name)..."
    $content = Get-Content $lpl.FullName -Raw | ConvertFrom-Json
    $systemName = $lpl.BaseName # e.g. "FBNeo - Arcade Games"
    
    foreach ($item in $content.items) {
        $fileName = $item.path.Split("/")[-1]
        
        # We assume the user will eventually flatten everything into the Master Hardware folder
        # So the target path should be [Root]/[SystemName]/[FileName]
        $newPath = "$targetRomRoot/$systemName/$fileName"
        
        if ($item.path -ne $newPath) {
            # Write-Host "  Updating: $($item.label) -> $newPath"
            $item.path = $newPath
        }
    }
    
    # Save back
    $json = $content | ConvertTo-Json -Depth 10
    [System.IO.File]::WriteAllText($lpl.FullName, $json)
}

Write-Host "LPL Path Normalization Complete."
