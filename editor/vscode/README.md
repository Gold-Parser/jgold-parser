# GOLD Grammar for Visual Studio Code

Language support for GOLD Parser grammar files (`.grm`). The extension starts the language server of
`gold-parser-generator` (`java -jar gold-parser-generator-1.0.0.jar lsp`) and connects VS Code to it:

* squiggles for syntax errors, undefined symbols and lint warnings, with quick fixes
* go to definition, find references, rename
* completion, hover (rules, FIRST/FOLLOW, set contents, character codes, parameter help)
* outline, workspace symbols, format document
* semantic highlighting (plus a basic TextMate grammar, comment and bracket settings)

## Requirements

* JDK 21 or later (`java` on the `PATH`, `JAVA_HOME`, or the `gold.server.javaPath` setting)
* the jar of the tool: build it in the repository root with `mvn package`. The jar must stay next to its `lib` folder
  (`target/lib`).

## Settings

| Setting | Default | Meaning |
|---|---|---|
| `gold.server.jarPath` | empty | Path of `gold-parser-generator-1.0.0.jar`. `${workspaceFolder}` and `~` work. When empty, `target/gold-parser-generator*.jar` in the open folders is used (so opening the repository just works). |
| `gold.server.javaPath` | empty | The `java` executable. When empty: `JAVA_HOME/bin/java`, else `java` from the `PATH`. |
| `gold.server.jvmArgs` | `[]` | Extra JVM arguments, e.g. `["-Xmx512m"]`. |
| `gold.server.verbose` | `false` | Starts the server with `--verbose` (banner and every message in the log). |
| `gold.server.logDir` | empty | Directory for the server's own log files (`--log-dir`). |
| `gold.server.args` | `[]` | Extra arguments for the `lsp` command. |
| `gold.trace.server` | `off` | Traces the JSON messages between VS Code and the server. |

Example `settings.json`:

```json
{
  "gold.server.jarPath": "~/tools/gold/gold-parser-generator-1.0.0.jar",
  "gold.server.javaPath": "/usr/lib/jvm/java-21/bin/java",
  "gold.server.verbose": true,
  "gold.server.logDir": "~/.cache/gold-lsp"
}
```

Changing a `gold.server.*` setting offers to restart the server.

## Commands

* **GOLD: Restart Language Server**
* **GOLD: Show Language Server Log** (the "GOLD Grammar" output channel, with the command line that was started)

## Colours

Override the semantic token colours in `settings.json`:

```json
"editor.semanticTokenColorCustomizations": {
  "[*]": { "rules": { "type:grm": "#4EC9B0", "enumMember:grm": "#9CDCFE", "struct:grm": "#DCDCAA" } }
}
```

## Install and develop

```bash
cd editor/vscode
npm install                 # downloads vscode-languageclient
npm test                    # unit test of the command-line building (no VS Code needed)
npx vsce package            # creates gold-grammar-1.0.0.vsix
code --install-extension gold-grammar-1.0.0.vsix
```

To try it without packaging, open this folder in VS Code and press `F5` (the "Run Extension" launch configuration).

## Troubleshooting

* *"Set gold.server.jarPath ..."*: the jar was not found. Build it with `mvn package` or set the path.
* *The server did not start*: open the "GOLD Grammar" output channel; it shows the exact command. Run that command in a
  terminal to see Java's message (usually a Java version below 21, or a jar without its `lib` folder).
* No highlighting: the file must be in the **GOLD Grammar** language (status bar, bottom right).
