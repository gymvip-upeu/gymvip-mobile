param(
    [string]$BackendUrl='https://gymvip-api-pilot.salmonwave-b60d55e2.westus.azurecontainerapps.io',
    [string]$OutputDirectory=(Join-Path $env:USERPROFILE 'Downloads')
)
$ErrorActionPreference='Stop'
if($BackendUrl -notmatch '^https://[A-Za-z0-9.-]+(?::[0-9]+)?$') {
    throw 'Usa la URL HTTPS del backend sin rutas, credenciales ni barra final.'
}
$project=Split-Path $PSScriptRoot -Parent
Push-Location $project
try {
    & .\gradlew.bat :composeApp:assembleDebug "-Pgymvip.backendUrl=$BackendUrl" '-Pgymvip.debugApplicationId=com.gymvip.mobile.demo' --console=plain
    if($LASTEXITCODE -ne 0){throw 'No se pudo compilar el APK online.'}
    $source=Join-Path $project 'composeApp\build\outputs\apk\debug\composeApp-debug.apk'
    New-Item -ItemType Directory -Path $OutputDirectory -Force | Out-Null
    $target=Join-Path $OutputDirectory 'GYM-VIP-1.1.18-Azure-Offline.apk'
    Copy-Item -LiteralPath $source -Destination $target -Force
    [pscustomobject]@{apk=$target;backend=$BackendUrl;applicationId='com.gymvip.mobile.demo';sha256=(Get-FileHash -LiteralPath $target -Algorithm SHA256).Hash}
}finally{Pop-Location}
