@echo off
rem Runs Maven with JDK 21 for this project only (the system default JDK is left alone).
rem   scripts\mvn21.cmd install      (set DATABENCH_JAVA_HOME=D:\jdk-21 first to use another JDK 21)
setlocal
if "%DATABENCH_JAVA_HOME%"=="" set "DATABENCH_JAVA_HOME=C:\Program Files\Java\jdk-21"
if not exist "%DATABENCH_JAVA_HOME%\bin\java.exe" (
  echo JDK 21 not found at %DATABENCH_JAVA_HOME% - set DATABENCH_JAVA_HOME
  exit /b 1
)
set "JAVA_HOME=%DATABENCH_JAVA_HOME%"
cd /d "%~dp0.."
call mvn %*
