param(
    [string]$Notes = "Обновление EngTap"
)

$ErrorActionPreference = "Stop"

$gradleContent = Get-Content -Path "app\build.gradle.kts" -Raw
$versionMatch = [regex]::Match($gradleContent, 'versionName\s*=\s*"([^"]+)"')
if (-not $versionMatch.Success) {
    throw "Не удалось найти versionName в app/build.gradle.kts"
}
$version = $versionMatch.Groups[1].Value
$tag = "v$version"

Write-Host "Running unit tests for $tag..." -ForegroundColor Cyan
.\gradlew.bat testDebugUnitTest
if ($LASTEXITCODE -ne 0) { throw "Unit-тесты завершились с ошибкой" }

Write-Host "Building signed release APK for $tag..." -ForegroundColor Cyan
.\gradlew.bat assembleRelease
if ($LASTEXITCODE -ne 0) { throw "Сборка assembleRelease завершилась с ошибкой" }

$apkSource = "app\build\outputs\apk\release\app-release.apk"
if (-not (Test-Path $apkSource)) {
    throw "APK не найден: $apkSource"
}

$apkTemp = Join-Path $env:TEMP "engtap.apk"
Copy-Item -Path $apkSource -Destination $apkTemp -Force

Write-Host "Publishing GitHub Release $tag..." -ForegroundColor Green
gh release create $tag "${apkTemp}#engtap.apk" `
    --repo "uykite/EngTap" `
    --title "EngTap $tag" `
    --notes $Notes

Remove-Item -Path $apkTemp -Force -ErrorAction SilentlyContinue
Write-Host "Готово! Релиз $tag опубликован." -ForegroundColor Green
