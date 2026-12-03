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
    $metadata=Get-Content -LiteralPath (Join-Path (Split-Path $source) 'output-metadata.json') -Raw | ConvertFrom-Json
    if($metadata.applicationId -ne 'com.gymvip.mobile.demo'){throw 'El APK no tiene el identificador de la entrega Azure.'}
    $androidSdk=if($env:ANDROID_SDK_ROOT){$env:ANDROID_SDK_ROOT}elseif($env:ANDROID_HOME){$env:ANDROID_HOME}else{Join-Path $env:LOCALAPPDATA 'Android\Sdk'}
    $buildTools=Get-ChildItem -LiteralPath (Join-Path $androidSdk 'build-tools') -Directory |
        Where-Object { $_.Name -match '^\d+\.\d+\.\d+$' -and (Test-Path -LiteralPath (Join-Path $_.FullName 'apksigner.bat')) } |
        Sort-Object { [version]$_.Name } -Descending | Select-Object -First 1
    if(!$buildTools){throw 'No se encontró apksigner en Android SDK Build Tools.'}
    & (Join-Path $buildTools.FullName 'apksigner.bat') verify $source
    if($LASTEXITCODE -ne 0){throw 'La firma del APK no es válida. No se copiará a Descargas.'}
    & (Join-Path $buildTools.FullName 'zipalign.exe') -c 4 $source
    if($LASTEXITCODE -ne 0){throw 'La alineación del APK no es válida. No se copiará a Descargas.'}
    New-Item -ItemType Directory -Path $OutputDirectory -Force | Out-Null
    $apkVersion=$metadata.elements[0].versionName
    $target=Join-Path $OutputDirectory "GYM-VIP-$apkVersion-Azure.apk"
    Copy-Item -LiteralPath $source -Destination $target -Force
    [pscustomobject]@{apk=$target;backend=$BackendUrl;applicationId='com.gymvip.mobile.demo';sha256=(Get-FileHash -LiteralPath $target -Algorithm SHA256).Hash}
}finally{Pop-Location}
