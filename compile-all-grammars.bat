@echo off
setlocal

for %%f in (samples\*.grm) do (
    echo "%%f"
    java -jar target\gold-parser-generator-1.0.0.jar compile %%f -o samples\%%~nf.egt --conflicts shift
    echo "========================================"
)

echo Conversion complete!
endlocal

