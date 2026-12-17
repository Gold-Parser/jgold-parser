@echo off
setlocal

for %%f in (samples\*.grm) do (
    echo "%%f"
    java -jar target\jgold-1.0.0.jar compile %%f -o samples\%%~nf.egt --conflicts shift --gold
    java -jar target\jgold-1.0.0.jar compile %%f -o samples\%%~nf-jgold.cgt --conflicts shift --gold
    echo "========================================"
)

echo Conversion complete!
endlocal

