@echo off
setlocal

set "PROJECT_JAVA_HOME=D:\Program Files\Java\JAVA-jdk21"
if not exist "%PROJECT_JAVA_HOME%\bin\java.exe" (
  echo [ERROR] 未找到 JDK 21："%PROJECT_JAVA_HOME%"
  exit /b 1
)

set "JAVA_HOME=%PROJECT_JAVA_HOME%"
set "PATH=%JAVA_HOME%\bin;%PATH%"

set "REAL_MVN=D:\MavenFiles\apache-maven-3.8.2\bin\mvn.cmd"
if not exist "%REAL_MVN%" (
  echo [ERROR] 未找到 Maven："%REAL_MVN%"
  exit /b 1
)

call "%REAL_MVN%" %*
exit /b %ERRORLEVEL%
