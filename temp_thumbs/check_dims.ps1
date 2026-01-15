Add-Type -AssemblyName System.Drawing
$files = Get-ChildItem *.png
foreach ($f in $files) {
    try {
        $img = [System.Drawing.Image]::FromFile($f.FullName)
        Write-Host "$($f.Name): $($img.Width)x$($img.Height)"
        $img.Dispose()
    } catch {
        Write-Host "Error reading $($f.Name): $_"
    }
}
