@echo off
set CP=%~dp0..\target\classes;%~dp0..\target\lib\*
if not "%PEBBLE_CLASSPATH%"=="" set CP=%CP%;%PEBBLE_CLASSPATH%
java -cp "%CP%" com.goldparser.cli.GoldParserGenerator %*
