@echo off
rem Compiles and tests with plain javac. Maven (pom.xml) is the primary build.
rem Set PEBBLE_CLASSPATH to the Pebble, slf4j-api and unbescape jars (separated by ;) or let Maven resolve them.
setlocal
cd /d "%~dp0"
if exist target rmdir /s /q target
mkdir target\classes target\test-classes
set DEPS=%PEBBLE_CLASSPATH%
if "%DEPS%"=="" (
  call mvn -q -B dependency:build-classpath -Dmdep.outputFile=target\classpath.txt || exit /b 1
  set /p DEPS=<target\classpath.txt
)
dir /s /b src\main\java\*.java > target\main.txt
dir /s /b src\test\java\*.java > target\test.txt
javac --release 21 -cp "%DEPS%" -d target\classes @target\main.txt || exit /b 1
xcopy /s /y /q src\main\resources\* target\classes\ >nul
javac --release 21 -cp "target\classes;%DEPS%" -d target\test-classes @target\test.txt || exit /b 1
java -cp "target\classes;target\test-classes;%DEPS%" com.goldparser.TestRunner || exit /b 1
if "%1"=="run" java -cp "target\classes;%DEPS%" com.goldparser.demo.Main
