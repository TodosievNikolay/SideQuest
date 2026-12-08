<#
Builds a signed release APK for sharing outside Google Play.

The keystore password is stored with Windows DPAPI (ConvertFrom-SecureString), so only this
Windows account can decrypt it. It is placed in environment variables for the Gradle run only,
never printed, and removed afterwards.

Usage:  .\scripts\build-signed-apk.ps1
Output: dist\SideQuest-<version>.apk and the signing certificate's SHA-256.
#>
param(
    [string]$KeyDir = (Join-Path $env:USERPROFILE '.android\sidequest-signing')
)
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr'
$store = Join-Path $KeyDir 'sidequest-release.p12'
$secure = Get-Content (Join-Path $KeyDir 'password.dpapi') | ConvertTo-SecureString
$bstr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
$names = 'SIDEQUEST_SIGNING_STORE_FILE', 'SIDEQUEST_SIGNING_STORE_PASSWORD',
    'SIDEQUEST_SIGNING_KEY_ALIAS', 'SIDEQUEST_SIGNING_KEY_PASSWORD'
try {
    $password = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($bstr)
    $env:SIDEQUEST_SIGNING_STORE_FILE = $store
    $env:SIDEQUEST_SIGNING_STORE_PASSWORD = $password
    $env:SIDEQUEST_SIGNING_KEY_PASSWORD = $password
    $entry = & "$env:JAVA_HOME\bin\keytool.exe" -list -storetype PKCS12 -keystore $store `
        -storepass:env SIDEQUEST_SIGNING_STORE_PASSWORD | Select-String 'PrivateKeyEntry' | Select-Object -First 1
    if (-not $entry) { throw 'No private key found in the keystore.' }
    $env:SIDEQUEST_SIGNING_KEY_ALIAS = $entry.Line.Split(',')[0].Trim()

    Push-Location $root
    try {
        & .\gradlew.bat :app:assembleRelease --no-configuration-cache --no-daemon --console=plain -q
        if ($LASTEXITCODE -ne 0) { throw "Gradle failed with exit code $LASTEXITCODE." }
    } finally { Pop-Location }
} finally {
    [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($bstr)
    Remove-Variable password -ErrorAction SilentlyContinue
    foreach ($name in $names) { Remove-Item "Env:$name" -ErrorAction SilentlyContinue }
}

$version = (Select-String -Path (Join-Path $root 'app\build.gradle.kts') -Pattern 'versionName = "([^"]+)"').Matches[0].Groups[1].Value
$dist = Join-Path $root 'dist'
New-Item -ItemType Directory -Force $dist | Out-Null
$apk = Join-Path $dist "SideQuest-$version.apk"
Copy-Item (Join-Path $root 'app\build\outputs\apk\release\app-release.apk') $apk -Force

$sdk = Join-Path $env:LOCALAPPDATA 'Android\Sdk\build-tools'
$apksigner = Get-ChildItem $sdk -Directory | Sort-Object { [version]($_.Name -replace '-.*', '') } |
    Select-Object -Last 1 | ForEach-Object { Join-Path $_.FullName 'apksigner.bat' }
& $apksigner verify --print-certs $apk | Select-String 'SHA-256'
Write-Host "Signed APK: $apk"
