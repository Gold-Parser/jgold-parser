# Sample program templates

Small GOLD program templates (`.pgt`), each showing one part of the template language. They write plain text, so
the output is easy to read; copy the part you need into a template for your own language. The full language is
described in [docs/template-description-extended.md](../../docs/template-description-extended.md) and the conversion
to Pebble in [docs/pgt-to-pebble-mapping.md](../../docs/pgt-to-pebble-mapping.md).

| Template | Shows | Grammar |
|---|---|---|
| [01-Header-And-Settings.pgt](01-Header-And-Settings.pgt) | all header fields; all settings: `ID-CASE`, `ID-SEPARATOR`, `ID-SYMBOL-PREFIX`, `ID-RULE-PREFIX`, `ID-USE-RULE-BODY`, `DELIMITER`, `TRUE-VALUE`, `FALSE-VALUE`, `UNSET-VALUE`, `RANGE-CHARS`; `%ID%`, `%Delimiter%`; settings changed in the middle of a template | `calc` |
| [02-Parameters.pgt](02-Parameters.pgt) | `##PARAMETERS` (`##PROPERTIES`), grammar fields, `.XML` forms, the output file variables, `%%` | `calc` |
| [03-Symbols-And-Rules.pgt](03-Symbols-And-Rules.pgt) | `SYMBOL-TABLE`, `SYMBOLS`, `RULE-TABLE`, `RULES` (`PRODUCTIONS`), `RULE-SYMBOLS`; `%Count%`, `%Value.Padded%`, `%ID.Padded%`, `%Kind%`, `%Type%`, `%Symbol-List%`, `%Description.XML%` | `calc` |
| [04-Character-Sets.pgt](04-Character-Sets.pgt) | `CHAR-SET-TABLE`, `CHAR-SETS`, `CHARS`; `%Chars.List%`, `%Chars.RangeList%`, `%Chars.XML%` | `calc` |
| [05-Dfa-And-Lalr.pgt](05-Dfa-And-Lalr.pgt) | `DFA-TABLE`, `DFA-STATES`, `DFA-EDGES`, `LALR-TABLE`, `LALR-STATES`, `LALR-ACTIONS` | `calc` |
| [06-Groups.pgt](06-Groups.pgt) | `GROUP-TABLE`, `GROUPS`, `NESTED-GROUPS`, `%NestingList%`, `%Group%`, `%Group.Padded%` | `PasParse-jgold` (has groups) |
| [07-Text-And-Formatting.pgt](07-Text-And-Formatting.pgt) | plain text, `%Col:n%`, `%%`, an unknown variable (a warning), braces in text | `calc` |

## Run a template

Compile the grammar once, then apply a template to the compiled grammar. The output is named after the grammar and
the template's `##FILE-EXTENSION`, or use `-o`:

```
bin/gold-parser-generator skeleton samples/calc.cgt samples/templates/03-Symbols-And-Rules.pgt
bin/gold-parser-generator skeleton samples/calc.cgt samples/templates/07-Text-And-Formatting.pgt -o calc.h
bin/gold-parser-generator skeleton samples/PasParse-jgold.cgt samples/templates/06-Groups.pgt -o groups.txt
```

To build the `.cgt` from a grammar source: `bin/gold-parser-generator compile samples/calc.grm -o samples/calc.cgt`.

## Convert a template to Pebble

```
bin/gold-parser-generator pgt2pebble samples/templates/03-Symbols-And-Rules.pgt      # -> 03-Symbols-And-Rules.txt.peb
bin/gold-parser-generator skeleton samples/calc.cgt 03-Symbols-And-Rules.txt.peb
```

Both give the same text (horizontal whitespace aside). `07-Text-And-Formatting.pgt` reports one warning when
converted, on purpose: `%Unknown%` is not a variable, so it writes nothing in both languages.

## How a template is read

- A line that starts with `##TAG` is a directive. A tag with a value (`##DELIMITER ','`) is a header field or a
  setting; a tag without one (`##SYMBOLS`) opens a block that ends with `##END-SYMBOLS`.
- Loop blocks repeat their lines for every item; table blocks and `##PARAMETERS` run once and give the variables of
  the table. `##SYMBOLS`, `##RULES` and `##GROUPS` may stand alone; the other loops go inside their table block, and
  `##RULE-SYMBOLS`, `##CHARS`, `##DFA-EDGES`, `##LALR-ACTIONS` and `##NESTED-GROUPS` inside their parent loop.
- Settings are global and apply from their line on (`##ID-CASE` and the others can change between blocks).
- Every other line is copied, with `%Name%` replaced by the variable's value. A name is read up to the next percent
  sign or the end of the line.
