@echo off
REM Compile the app and its JUnit tests, then run every test.
setlocal
cd /d "%~dp0"

set "JUNIT=lib\test\junit-platform-console-standalone-1.11.4.jar"
set "SQLITE=lib\sqlite-jdbc-3.49.1.0.jar"
set "OUT=build\test-classes"

if exist "%OUT%" rmdir /s /q "%OUT%"
mkdir "%OUT%"

javac -encoding UTF-8 -cp "%SQLITE%;%JUNIT%" -d "%OUT%" src\*.java test\*.java
if errorlevel 1 exit /b 1

java --enable-native-access=ALL-UNNAMED -jar "%JUNIT%" execute --class-path "%OUT%;%SQLITE%" --scan-class-path "%OUT%" --disable-banner --details=tree
exit /b %ERRORLEVEL%
