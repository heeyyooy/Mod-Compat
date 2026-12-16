@echo off
setlocal

rem Self-bootstrapping Gradle launcher for Windows.
rem Keeps the Gradle distribution in the user's Gradle cache.
set "GRADLE_VERSION=9.2.1"
if not defined GRADLE_USER_HOME set "GRADLE_USER_HOME=%USERPROFILE%\.gradle"
set "GRADLE_INSTALL_DIR=%GRADLE_USER_HOME%\wrapper\dists\gradle-%GRADLE_VERSION%-bin\manual\gradle-%GRADLE_VERSION%"

if not exist "%GRADLE_INSTALL_DIR%\bin\gradle.bat" (
    echo Gradle %GRADLE_VERSION% was not found. Downloading the Gradle distribution...
    powershell.exe -NoLogo -NoProfile -ExecutionPolicy Bypass -File "%~dp0gradle-bootstrap.ps1"
    if errorlevel 1 (
        echo Failed to download or extract Gradle %GRADLE_VERSION%.
        exit /b 1
    )
)

call "%GRADLE_INSTALL_DIR%\bin\gradle.bat" %*
exit /b %ERRORLEVEL%
