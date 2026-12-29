@echo off
setlocal
echo === ElytraSwap 2.0 build ===
where java >nul 2>nul || (echo Java is not installed or not on PATH.& pause & exit /b 1)
java -version 2>&1 | findstr /C:"25." >nul
if errorlevel 1 (
  echo This project requires JDK 25. Install JDK 25 and reopen this window.
  pause
  exit /b 1
)
where gradle >nul 2>nul || (
  echo Gradle 9.6 or newer is required but was not found on PATH.
  echo Install Gradle 9.6+, then run this file again.
  pause
  exit /b 1
)
gradle build
if errorlevel 1 (
  echo Build failed. See the error above.
  pause
  exit /b 1
)
echo.
echo Build complete. JAR location: build\libs\elytraswap-2.0.0.jar
pause
