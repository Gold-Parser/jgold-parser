@echo off
setlocal

for %%f in (templates\*.pgt) do (
    echo "%%f"
    ::call GOLDbuild -export %%f %%~nf.cgt %%~nf.log
    java -jar target\jgold-1.0.0.jar pgt2pebble %%f
)

for %%f in (samples\templates\*.pgt) do (
    echo "%%f"
    ::call GOLDbuild -export %%f %%~nf.cgt %%~nf.log
    java -jar target\jgold-1.0.0.jar pgt2pebble %%f
)

echo Conversion complete!
endlocal

