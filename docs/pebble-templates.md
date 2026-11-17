# Pebble templates

`gold-parser-generator skeleton <grammar.cgt> <template>.peb` renders a [Pebble](https://pebbletemplates.io) template
with the model below. The part of the file name before `.peb` is the extension of the generated file
(`Constants.java.peb` writes `<grammar>.java`; `notes.peb` writes `<grammar>.txt`).

## Filters

| Filter | `"Add Exp"` | Notes |
|---|---|---|
| `ProperCase` | `Add Exp` | words capitalized, separated by one space |
| `Uppercase` | `ADD EXP` | the text itself, not split into words |
| `Lowercase` | `add exp` | the text itself, not split into words |
| `PascalCase` | `AddExp` | |
| `CamelCase` | `addExp` | |
| `KebabCase` | `add-exp` | |
| `KebabUpperCase` | `ADD-EXP` | |
| `SnakeCase` | `add_exp` | |
| `SnakeUpperCase` | `ADD_EXP` | |
| `Capitalized` | `Addexp` | first letter upper, the rest lower, no word splitting (GOLD's Propercase for identifiers) |
| `XmlEscape` | | escapes `& < > " '` |

Words are found at spaces and punctuation and at case changes: `addExp`, `add_exp` and `HTTPServer` become
`[add, Exp]`, `[add, exp]` and `[HTTP, Server]`. A name without letters or digits is spelled out as one word: `+` is
`Plus`, `<=` is `Lteq`. A filter applied to a list converts each element and returns a list.

## Model

| Variable | Fields |
|---|---|
| `grammar` | `name`, `version`, `author`, `about`, `caseSensitive`, `startSymbol`, `startSymbolName`, `initialDfaState`, `initialLalrState`, `characterSet`, `characterMapping`, `generatedBy`, `generatedDate` |
| `output` | `file`, `fileBase`, `filePath`, `path` |
| `symbols` | `index`, `name`, `identifier`, `idOrdinal`, `kind` (0 nonterminal, 1 terminal, 2 noise, 3 EOF, 4 group start, 5 group end, 7 error), `legacyKind` (as `kind`, but 6 for the start symbol of a `Comment Line` group), `kindName`, `group` (index of the symbol's group, or null), `description`, `paddedIndex`, `paddedGroup`, `terminal`, `nonTerminal` |
| `rules` (also `productions`) | `index`, `description`, `head` (a symbol), `nonterminalIndex`, `symbolCount`, `symbols`, `terminals` (the content terminals of the body), `idHead`, `idParts`, `idOrdinal`, `idHeadOrdinal`, `name` (`<Head>`), `symbolIndices`, `paddedIndex` |
| `charSets` | `index`, `charCount`, `chars`, `ranges` (`lo`, `hi`, `count`), `rangeParts` (`97..98`: two or more consecutive characters are a range), `charsXml` |
| `dfaStates` | `index`, `acceptIndex`, `edgeCount`, `edges` (`charSetIndex`, `target`) |
| `lalrStates` | `index`, `actionCount`, `actions` (`symbolIndex`, `action`, `actionName`, `value`) |
| `groups` | `index`, `name`, `container`, `start`, `end`, `advance`, `advanceName`, `ending`, `endingName`, `nestingCount`, `nesting`, `nestedGroups` (`position`, `index`, `name`) |

`identifier` is the name the way GOLD turns it into identifier text: spaces are dropped and punctuation spelled out (`Add Exp` is
`AddExp`, `+` is `Plus`, `<=` is `LtEq`). `idOrdinal` is 1 for the first symbol with the same identifier (ignoring case), 2 for
the next, and so on; append it, when it is 2 or more, to keep constant names unique.

For rules, `idHead` is the head as identifier text (hyphens dropped) and `idParts` is `idHead` followed by the identifier text
of each content terminal in the body. `idOrdinal` counts rules with the same `idParts`, `idHeadOrdinal` rules with the same
`idHead`. Constant names:

```
{% for r in rules %}
  static final int RULE_{{ r.idParts | Uppercase | join("_") }}{{ r.idOrdinal > 1 ? r.idOrdinal : "" }} = {{ r.index }};
{% endfor %}
```

The filters `Uppercase`, `Lowercase` and `Capitalized` reproduce GOLD's `##ID-CASE Uppercase`, `Lowercase` and `Propercase`
(`CamelCase` is all lower case in GOLD, too, because the case is applied after spaces are removed).

## Column positioning

`{{ col(n) }}` pads the current output line with spaces up to column `n` (nothing if the line is already past it); it is
GOLD's `%Col:n%`. The padding is added after the template has been rendered, so it counts everything written before it on the
line, including values. (The blank line after the `{{ ... }}` at the end of the line is the usual Pebble requirement
to keep a newline there.)

```
{% for s in symbols %}
  {{ s.name }}{{ col(24) }}// {{ s.description }}

{% endfor %}
```

`paddedIndex` and `paddedGroup` are the index and group padded on the left to the width of the largest symbol index, as GOLD's
`Value.Padded` and `Group.Padded` do.

## Behaviour to know

* Output is not HTML-escaped; an undefined variable is an error naming the template and line.
* Pebble drops the newline after a tag, including `{{ ... }}`. A line that ends with `{{ ... }}` needs a second newline
  to keep one.
* `grammar.generatedDate` uses the format `yyyy-MM-dd HH:mm:ss`.

## Converting GOLD program templates

`gold-parser-generator pgt2pebble <template.pgt> [-o file]` writes a Pebble template that produces the same output as
the `.pgt` original, except that `%ID.Padded%` is not padded (a warning is printed; `%Value.Padded%` and `%Group.Padded%` are
converted exactly), and that a variable name GOLD would not know is dropped, as GOLD drops it (also reported). The default output name is
`<template>.<generated extension>.peb`.
