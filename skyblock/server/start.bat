@echo off
setlocal
title Solo Skyblock server
cd /d "%~dp0"
rem How much memory the server may use. The computer needs a few GB more than this. 3G is enough for a few friends.
set MEMORY=16G

if exist "java\bin\java.exe" goto eula
echo Getting Java 21 (about 45 MB, only the first time)...
if not exist java mkdir java
curl -fL -o java.zip "https://api.adoptium.net/v3/binary/latest/21/ga/windows/x64/jre/hotspot/normal/eclipse"
if errorlevel 1 goto nojava
"%SystemRoot%\System32\tar.exe" -xf java.zip -C java --strip-components 1
del java.zip
if not exist "java\bin\java.exe" goto nojava

:eula
findstr /b /c:"eula=true" eula.txt >nul 2>&1
if not errorlevel 1 goto run
echo.
echo Minecraft servers need you to agree to the Minecraft EULA: https://aka.ms/MinecraftEULA
set ANSWER=
set /p ANSWER="Type yes if you agree: "
if /i not "%ANSWER%"=="yes" goto end
>eula.txt echo eula=true

:run
echo.
echo Starting. It is ready when it says "Done". Join with the address: localhost
echo To stop it, type stop and press Enter. Don't just close this window.
echo.
java\bin\java.exe -Xms1G -Xmx%MEMORY% -jar fabric-server.jar nogui
goto end

:nojava
echo.
echo Java could not be downloaded. Check your internet connection and try again.

:end
echo.
pause
