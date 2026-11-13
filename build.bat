@echo off
rem Compiles, tests and runs the demo with only the JDK (17+).
setlocal
cd /d "%~dp0"
if exist target rmdir /s /q target
mkdir target\classes target\test-classes
dir /s /b src\main\java\*.java > target\main.txt
dir /s /b src\test\java\*.java > target\test.txt
javac --release 17 -d target\classes @target\main.txt || exit /b 1
xcopy /s /y /q src\main\resources\* target\classes\ >nul
javac --release 17 -cp target\classes -d target\test-classes @target\test.txt || exit /b 1
java -cp target\classes;target\test-classes com.goldparser.TestRunner || exit /b 1
if "%1"=="run" java -cp target\classes com.goldparser.demo.Main
