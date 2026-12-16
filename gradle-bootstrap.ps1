$ErrorActionPreference = 'Stop'

$version = $env:GRADLE_VERSION
if ([string]::IsNullOrWhiteSpace($version)) {
    throw 'GRADLE_VERSION was not provided by gradlew.bat.'
}

$gradleUserHome = $env:GRADLE_USER_HOME
if ([string]::IsNullOrWhiteSpace($gradleUserHome)) {
    $gradleUserHome = Join-Path $env:USERPROFILE '.gradle'
}

$root = Join-Path $gradleUserHome ("wrapper\dists\gradle-{0}-bin\manual" -f $version)
$archive = Join-Path $root ("gradle-{0}-bin.zip" -f $version)
$installDir = Join-Path $root ("gradle-{0}" -f $version)
$extractDir = Join-Path $root ("gradle-{0}-extract-{1}" -f $version, $PID)
$downloadUrl = "https://services.gradle.org/distributions/gradle-{0}-bin.zip" -f $version

try {
    New-Item -ItemType Directory -Path $root -Force | Out-Null

    Write-Host "Downloading Gradle $version..."
    Invoke-WebRequest -Uri $downloadUrl -OutFile $archive -UseBasicParsing

    # ZipFile's two-argument overload is available in Windows PowerShell 5.1
    # and avoids Expand-Archive's incompatible ExtractToDirectory overload.
    Add-Type -AssemblyName System.IO.Compression.FileSystem
    [System.IO.Compression.ZipFile]::ExtractToDirectory($archive, $extractDir)

    $extractedGradleDir = Join-Path $extractDir ("gradle-{0}" -f $version)
    $gradleBatch = Join-Path $extractedGradleDir 'bin\gradle.bat'
    if (-not (Test-Path -LiteralPath $gradleBatch -PathType Leaf)) {
        throw "The downloaded archive does not contain the expected file: $gradleBatch"
    }

    if (Test-Path -LiteralPath $installDir) {
        Remove-Item -LiteralPath $installDir -Recurse -Force
    }
    Move-Item -LiteralPath $extractedGradleDir -Destination $installDir

    if (-not (Test-Path -LiteralPath (Join-Path $installDir 'bin\gradle.bat') -PathType Leaf)) {
        throw 'Gradle extraction finished, but gradle.bat is missing from the installation directory.'
    }

    Write-Host "Gradle $version is ready."
}
finally {
    if (Test-Path -LiteralPath $archive) {
        Remove-Item -LiteralPath $archive -Force -ErrorAction SilentlyContinue
    }
    if (Test-Path -LiteralPath $extractDir) {
        Remove-Item -LiteralPath $extractDir -Recurse -Force -ErrorAction SilentlyContinue
    }
}
