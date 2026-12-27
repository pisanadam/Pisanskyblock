@echo off
chcp 65001 >nul
cd /d "%~dp0"
title Pisan Games
if exist "java\bin\java.exe" goto calistir
echo Java 25 indiriliyor (yaklasik 60 MB, yalniz ilk seferde)...
powershell -NoProfile -ExecutionPolicy Bypass -Command "$ErrorActionPreference='Stop'; $ProgressPreference='SilentlyContinue'; [Net.ServicePointManager]::SecurityProtocol='Tls12'; Invoke-WebRequest -UseBasicParsing 'https://api.adoptium.net/v3/binary/latest/25/ga/windows/x64/jre/hotspot/normal/eclipse' -OutFile 'java.zip'; if (Test-Path 'java-gecici') { Remove-Item -Recurse -Force 'java-gecici' }; Expand-Archive 'java.zip' 'java-gecici'; Move-Item (Get-ChildItem 'java-gecici' -Directory | Select-Object -First 1).FullName 'java'; Remove-Item -Recurse 'java-gecici','java.zip'"
if not exist "java\bin\java.exe" (
  echo Java indirilemedi. Internetini kontrol edip tekrar dene.
  pause
  exit /b 1
)
:calistir
"java\bin\java.exe" -Xmx128M -Dstdout.encoding=UTF-8 -Dstdin.encoding=UTF-8 -cp motor\PisanYerel.jar PisanYerel
pause
