@echo off
setlocal

for %%f in (test-grammars\*.grm) do (
    echo "%%f"
    ::call GOLDbuild -export %%f %%~nf.cgt %%~nf.log
    java -jar target\gold-parser-generator-1.0.0.jar compile %%f -o test-grammars\%%~nf-jgold.egt --conflicts shift --gold
    echo "========================================"
)

echo Conversion complete!
endlocal

