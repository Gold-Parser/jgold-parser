# Mapping of PGT templates to Pebble

`pgt2pebble` (`PgtToPebbleConverter`) turns a GOLD program template (`.pgt`) into a Pebble template (`.peb`) that
generates the same output from the model described in [pebble-templates.md](pebble-templates.md). This document lists
every construct and what it becomes. For the PGT language itself see
[template-description-extended.md](template-description-extended.md).

## Overall layout of the converted file

```
{# @template-name: ... #}          header comments
{# @converted-from: x.pgt #}
{% set ... %}                      defaults of settings read before the template sets them
{% set ... %}                      one per ##SETTING directive, at its line
...body...
```

## Header fields

One comment per field, in this order; empty fields are left out. `##NOTES` gives one `@notes` comment per line.
A `#}` inside a value is written `# }`.

| PGT | Pebble |
|---|---|
| `##TEMPLATE-NAME 'x'` | `{# @template-name: x #}` |
| `##LANGUAGE 'x'` | `{# @language: x #}` |
| `##ENGINE-NAME 'x'` | `{# @engine-name: x #}` |
| `##SYSTEM-VERSION 'x'` | `{# @system-version: x #}` |
| `##AUTHOR 'x'` | `{# @author: x #}` |
| `##FILE-EXTENSION 'x'` | `{# @file-extension: x #}` (default `txt`; also the extension of the converted output name) |
| `##NOTES` ... `##END-NOTES` | `{# @notes: line #}` per line |
| (source file name) | `{# @converted-from: file #}` |

## Settings (global values)

Settings are global and sequential, as in GOLD. Each directive becomes a `set` at its line, and everything that
depends on a setting reads the variable instead of a copy of the value.

| PGT | Pebble | Variable used by |
|---|---|---|
| `##ID-CASE UPPERCASE` | `{% set idCase = "UPPERCASE" %}` | informational; the case is a fixed filter (see Identifiers) |
| `##ID-SEPARATOR '_'` | `{% set idSeparator = "_" %}` | identifiers |
| `##ID-SYMBOL-PREFIX 'Sym'` | `{% set idSymbolPrefix = "Sym" %}` | symbol identifiers |
| `##ID-RULE-PREFIX 'Prod'` | `{% set idRulePrefix = "Prod" %}` | rule identifiers |
| `##ID-USE-RULE-BODY False` | `{% set idUseRuleBody = "False" %}` | informational; decides the shape of rule identifiers |
| `##DELIMITER ','` | `{% set delimiter = "," %}` | `%Delimiter%`, `%Symbol-List%`, `%Nesting-List%`, `%Chars.List%`, `%Chars.RangeList%` |
| `##RANGE-CHARS '-'` | `{% set rangeChars = "-" %}` | `%Chars.RangeList%` |
| `##TRUE-VALUE 'Yes'` | `{% set trueValue = "Yes" %}` | `%CaseSensitive%` |
| `##FALSE-VALUE 'No'` | `{% set falseValue = "No" %}` | `%CaseSensitive%` |
| `##UNSET-VALUE '-'` | `{% set unsetValue = "-" %}` | `%Group%`, `%Group.Padded%` |

Prefix values are stored as identifier text (punctuation spelled out), as GOLD builds them.

Rules for the `set` tags:

- A setting that is read before the template sets it (or never sets it) gets its GOLD default as a `set` at the top:
  `idSeparator ""`, `delimiter ""`, `rangeChars ".."`, `trueValue "True"`, `falseValue "False"`, `unsetValue ""`.
- A directive inside a loop is also defined at the top, because Pebble may drop a variable set inside a loop.
- Known difference: a setting changed *inside* a loop body takes effect at its line, so text above it sees the old
  value on every pass, where GOLD shows the new value from the second pass on.
- `ID-CASE` and `ID-USE-RULE-BODY` choose the *shape* of the expression (filter, parts), so they are decided from the
  settings in effect where the loop starts.

## Blocks

Loop blocks become `{% for %}`; the other blocks only decide which variables are in scope.

| PGT block | Pebble |
|---|---|
| `##PARAMETERS` / `##PROPERTIES` | no tag (scope only) |
| `##SYMBOL-TABLE`, `##RULE-TABLE` / `##PRODUCTION-TABLE`, `##CHAR-SET-TABLE`, `##GROUP-TABLE`, `##DFA-TABLE`, `##LALR-TABLE` | no tag (scope only) |
| `##SYMBOLS` | `{% for symbol in symbols %}` |
| `##RULES` / `##PRODUCTIONS` | `{% for rule in rules %}` |
| `##RULE-SYMBOLS` / `##PRODUCTION-SYMBOLS` | `{% for ruleSymbol in rule.symbols %}` |
| `##CHAR-SETS` | `{% for charSet in charSets %}` |
| `##CHARS` | `{% for code in charSet.chars %}` |
| `##DFA-STATES` | `{% for dfaState in dfaStates %}` |
| `##DFA-EDGES` | `{% for edge in dfaState.edges %}` |
| `##LALR-STATES` | `{% for lalrState in lalrStates %}` |
| `##LALR-ACTIONS` | `{% for lalrAction in lalrState.actions %}` |
| `##GROUPS` | `{% for group in groups %}` |
| `##NESTED-GROUPS` | `{% for nested in group.nestedGroups %}` |

Each `##END-...` becomes `{% endfor %}` for loops and nothing for the others.

## Variables

Variables are looked up from the innermost block outwards. `%X.XML%` of any variable becomes `(expr) | XmlEscape`.

### Parameters

| PGT | Pebble |
|---|---|
| `%Name%` `%Version%` `%Author%` `%About%` | `grammar.name` `grammar.version` `grammar.author` `grammar.about` |
| `%CaseSensitive%` | `grammar.caseSensitive ? trueValue : falseValue` |
| `%StartSymbol%` | `grammar.startSymbol` |
| `%CharacterSet%` `%CharacterMapping%` | `grammar.characterSet` `grammar.characterMapping` |
| `%GeneratedBy%` `%GeneratedDate%` | `grammar.generatedBy` `grammar.generatedDate` |
| `%OutputFile%` `%OutputFileBase%` | `output.file` `output.fileBase` |
| `%OutputFilePath%` `%OutputPath%` | `output.filePath` `output.path` |

The output variables work everywhere, as in GOLD.

### Table headers

| PGT | Pebble |
|---|---|
| `%Count%` in `SYMBOL-TABLE` / `RULE-TABLE` / `CHAR-SET-TABLE` / `GROUP-TABLE` | `symbols \| length` / `rules \| length` / `charSets \| length` / `groups \| length` |
| `%Count%` in `DFA-TABLE` / `LALR-TABLE` | `dfaStates \| length` / `lalrStates \| length` |
| `%InitialState%` in `DFA-TABLE` / `LALR-TABLE` | `grammar.initialDfaState` / `grammar.initialLalrState` |

### Symbols (`symbol`)

| PGT | Pebble |
|---|---|
| `%Index%` `%Value%` | `symbol.index` |
| `%Value.Padded%` | `symbol.paddedIndex` |
| `%Name%` | `symbol.name` |
| `%Kind%` | `symbol.legacyKind` |
| `%Type%` | `symbol.kind` |
| `%Description%` | `symbol.description` |
| `%Group%` | `symbol.group \| default(unsetValue)` |
| `%Group.Padded%` | `symbol.paddedGroup \| default(unsetValue)` |
| `%ID%` | see Identifiers |
| `%ID.Padded%` | the `%ID%` expression `~ symbol.idPadding` |
| `%Delimiter%` | `loop.last ? " " : delimiter` |

### Rules (`rule`)

| PGT | Pebble |
|---|---|
| `%Index%` `%Value%` | `rule.index` |
| `%Value.Padded%` | `rule.paddedIndex` |
| `%Description%` | `rule.description` |
| `%Name%` | `rule.name` |
| `%NonTerminalIndex%` | `rule.nonterminalIndex` |
| `%Symbol-Count%` | `rule.symbolCount` |
| `%Symbol-List%` | `rule.symbolIndices \| join(delimiter)` |
| `%ID%` | see Identifiers |
| `%ID.Padded%` | the `%ID%` expression `~ rule.idPaddings[idSeparator \| length]` (or `~ rule.idHeadPadding` when `##ID-USE-RULE-BODY False`) |

`%SymbolIndex%` in `RULE-SYMBOLS` becomes `ruleSymbol.index`.

### Character sets, DFA, LALR, groups

| PGT | Pebble |
|---|---|
| `%Index%`, `%Char-Count%` (`CHAR-SETS`) | `charSet.index`, `charSet.charCount` |
| `%Chars.List%` | `charSet.chars \| join(delimiter)` |
| `%Chars.RangeList%` | `(charSet.rangeParts \| join(delimiter)) \| replace({".." : rangeChars})` |
| `%Chars.XML%` | `charSet.charsXml` |
| `%UnicodeIndex%` (`CHARS`) | `code` |
| `%Index%`, `%AcceptIndex%`, `%EdgeCount%` (`DFA-STATES`) | `dfaState.index`, `.acceptIndex`, `.edgeCount` |
| `%CharSetIndex%`, `%Target%` (`DFA-EDGES`) | `edge.charSetIndex`, `edge.target` |
| `%Index%`, `%ActionCount%` (`LALR-STATES`) | `lalrState.index`, `.actionCount` |
| `%SymbolIndex%`, `%Action%`, `%ActionName%`, `%Value%` (`LALR-ACTIONS`) | `lalrAction.symbolIndex`, `.action`, `.actionName`, `.value` |
| `%Index%`, `%Name%`, `%Container%`, `%Start%`, `%End%`, `%Advance%`, `%Ending%`, `%NestingCount%` (`GROUPS`) | the same fields on `group` |
| `%NestingList%` | `group.nesting \| join(delimiter)` |
| `%NestedIndex%`, `%NestedName%`, `%Index%` (`NESTED-GROUPS`) | `nested.position`, `nested.name`, `nested.index` |

### Identifiers (`%ID%`)

Built like `IdentifierGenerator` builds them, from the model's identifier fields:

```
{{ (idSymbolPrefix | Uppercase) ~ idSeparator ~ (symbol.identifier | Uppercase) ~ (symbol.idOrdinal > 1 ? symbol.idOrdinal : "") }}
{{ (idRulePrefix | Uppercase) ~ idSeparator ~ (rule.idParts | Uppercase | join(idSeparator)) ~ (rule.idOrdinal > 1 ? rule.idOrdinal : "") }}
```

- **Case filter** (from `##ID-CASE`): `UPPERCASE` is `Uppercase`; `LOWERCASE` and `CAMELCASE` are `Lowercase`;
  `PROPERCASE` / `PASCALCASE` are `Capitalized`; anything else adds no filter. It also applies to the prefix.
- **Prefix and separator** are written only when the prefix is not empty (GOLD adds the separator after a prefix, not
  without one). The separator is also the join of the rule parts.
- **Rule body**: `##ID-USE-RULE-BODY False` uses `rule.idHead` and `rule.idHeadOrdinal` instead of `rule.idParts` and
  `rule.idOrdinal`.
- **Ordinal**: appended with no separator, only from 2, to keep repeated names apart.

## Text and other syntax

| PGT | Pebble |
|---|---|
| `%Col:n%` | `{{ col(n) }}` |
| `%%` | a literal `%` |
| `%Unknown%` | nothing (a warning is reported, as GOLD writes nothing) |
| `{{`, `{%`, `{#` in the text | `{{ "{" }}` followed by the rest, so Pebble does not read a tag |

The percent sign is read as GOLD reads it: a name runs to the next `%` or to the end of the line, *including its line
break*. Pebble drops the newline after a tag, so a line ending in a `{{ ... }}` gets its terminator written twice and
exactly one survives.

## Warnings

The converter reports a warning for a `%Name%` that is not a variable. Padding is no longer a warning: `ID.Padded`,
`Value.Padded` and `Group.Padded` are converted exactly.
