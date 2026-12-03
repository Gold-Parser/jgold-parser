mkdir out

call bin\gold-parser-generator skeleton samples\calc.cgt samples\templates\01-Header-And-Settings.pgt -o out\01-calc.txt
call bin\gold-parser-generator skeleton samples\calc.cgt samples\templates\02-Parameters.pgt -o out\02-calc.txt
call bin\gold-parser-generator skeleton samples\calc.cgt samples\templates\03-Symbols-And-Rules.pgt -o out\03-calc.txt
call bin\gold-parser-generator skeleton samples\calc.cgt samples\templates\04-Character-Sets.pgt -o out\04-calc.txt
call bin\gold-parser-generator skeleton samples\calc.cgt samples\templates\05-Dfa-And-Lalr.pgt -o out\05-calc.txt
call bin\gold-parser-generator skeleton samples\calc.cgt samples\templates\06-Groups.pgt -o out\06-calc.txt
call bin\gold-parser-generator skeleton samples\PasParse.egt samples\templates\06-Groups.pgt -o out\06-pasparse-groups.txt
call bin\gold-parser-generator skeleton samples\group-jgold.egt samples\templates\06-Groups.pgt -o out\06-group-groups.txt
call bin\gold-parser-generator skeleton samples\calc.cgt samples\templates\07-Text-And-Formatting.pgt -o out\07-calc-formatting.h
