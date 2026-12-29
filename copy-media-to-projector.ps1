param(
    [Parameter(Mandatory = $true)]
    [string]$SourceFolder
)

$ErrorActionPreference = 'Stop'

if (-not (Get-Command adb -ErrorAction SilentlyContinue)) {
    throw 'Nie znaleziono adb. Dodaj folder platform-tools do PATH albo uruchom skrypt z terminala, w którym działa adb.'
}

$source = (Resolve-Path -LiteralPath $SourceFolder).Path
$mediaFiles = Get-ChildItem -LiteralPath $source -File -Recurse |
    Where-Object { $_.Extension -in '.mp3', '.mp4' }

if ($mediaFiles.Count -eq 0) {
    throw "Nie znaleziono plików MP3 ani MP4 w: $source"
}

$destination = '/sdcard/Movies/YetiPlayer'

Write-Host 'Sprawdzam połączenie ADB…' -ForegroundColor Cyan
adb devices

Write-Host "Tworzę folder $destination…" -ForegroundColor Cyan
adb shell mkdir -p $destination
if ($LASTEXITCODE -ne 0) { throw 'Nie udało się utworzyć folderu na projektorze.' }

Write-Host "Kopiuję $($mediaFiles.Count) plików…" -ForegroundColor Cyan
adb push "$source\." "$destination/"
if ($LASTEXITCODE -ne 0) { throw 'ADB zgłosiło błąd podczas kopiowania.' }

Write-Host 'Odświeżam indeks multimediów…' -ForegroundColor Cyan
foreach ($file in $mediaFiles) {
    $relative = [System.IO.Path]::GetRelativePath($source, $file.FullName).Replace('\', '/')
    $remoteUri = "file://$destination/$relative"
    adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d $remoteUri | Out-Null
}

Write-Host 'Gotowe. Zawartość folderu na projektorze:' -ForegroundColor Green
adb shell ls -lh $destination
Write-Host 'Otwórz Yeti Player i naciśnij Odśwież bibliotekę.' -ForegroundColor Green
