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
| `XmlEscape` | | escapes `& < > " '` |

Words are found at spaces and punctuation and at case changes: `addExp`, `add_exp` and `HTTPServer` become
`[add, Exp]`, `[add, exp]` and `[HTTP, Server]`. A name without letters or digits is spelled out as one word: `+` is
`Plus`, `<=` is `Lteq`. A filter applied to a list converts each element and returns a list.

## Model

| Variable | Fields |
|---|---|
| `grammar` | `name`, `version`, `author`, `about`, `caseSensitive`, `startSymbol`, `startSymbolName`, `initialDfaState`, `initialLalrState`, `characterSet`, `characterMapping`, `generatedBy`, `generatedDate` |
| `output` | `file`, `fileBase`, `filePath`, `path` |
| `symbols` | `index`, `name`, `kind` (0 nonterminal, 1 terminal, 2 noise, 3 EOF, 4 group start, 5 group end, 7 error), `kindName`, `description`, `terminal`, `nonTerminal` |
| `rules` (also `productions`) | `index`, `description`, `head` (a symbol), `nonterminalIndex`, `symbolCount`, `symbols`, `terminals`, `idParts`, `idOrdinal` |
| `charSets` | `index`, `charCount`, `chars`, `ranges` (`lo`, `hi`, `count`), `rangeParts`, `charsXml` |
| `dfaStates` | `index`, `acceptIndex`, `edgeCount`, `edges` (`charSetIndex`, `target`) |
| `lalrStates` | `index`, `actionCount`, `actions` (`symbolIndex`, `action`, `actionName`, `value`) |
| `groups` | `index`, `name`, `container`, `start`, `end`, `advance`, `advanceName`, `ending`, `endingName`, `nestingCount`, `nesting` |

`idParts` is the head name followed by the names of the terminals in the rule body; `idOrdinal` is 1 for the first rule
with those parts, 2 for the next, and so on. Together they give constant names:

```
{% for r in rules %}
  static final int RULE_{{ r.idParts | PascalCase | Uppercase | join("_") }}{{ r.idOrdinal > 1 ? "_" ~ r.idOrdinal : "" }} = {{ r.index }};
{% endfor %}
```

## Behaviour to know

* Output is not HTML-escaped; an undefined variable is an error naming the template and line.
* Pebble drops the newline after a tag, including `{{ ... }}`. A line that ends with `{{ ... }}` needs a second newline
  to keep one.
* `grammar.generatedDate` uses the format `yyyy-MM-dd HH:mm:ss`.

## Converting GOLD program templates

`gold-parser-generator pgt2pebble <template.pgt> [-o file]` writes a Pebble template that produces the same output as
the `.pgt` original, except that `.Padded` values are not padded (a warning is printed). The default output name is
`<template>.<generated extension>.peb`.
