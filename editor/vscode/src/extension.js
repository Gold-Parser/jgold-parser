"use strict";

const vscode = require("vscode");
const { LanguageClient, TransportKind } = require("vscode-languageclient/node");
const { buildServerCommand } = require("./serverOptions");

const OUTPUT_NAME = "GOLD Grammar";
let client;
let output;

function settings() {
  return vscode.workspace.getConfiguration("gold.server");
}

function workspaceFolders() {
  return (vscode.workspace.workspaceFolders || []).map((f) => f.uri.fsPath);
}

async function offerSettings(message) {
  const open = "Open Settings";
  const choice = await vscode.window.showErrorMessage(`GOLD Grammar: ${message}`, open);
  if (choice === open) {
    await vscode.commands.executeCommand("workbench.action.openSettings", "gold.server");
  }
}

async function startServer() {
  const config = settings();
  const command = buildServerCommand({
    jarPath: config.get("jarPath"),
    javaPath: config.get("javaPath"),
    jvmArgs: config.get("jvmArgs"),
    verbose: config.get("verbose"),
    logDir: config.get("logDir"),
    args: config.get("args"),
  }, workspaceFolders(), process.env);
  if (command.error) {
    output.appendLine(command.error);
    await offerSettings(command.error);
    return;
  }
  output.appendLine(`Starting: ${command.command} ${command.args.join(" ")}`);
  const run = { command: command.command, args: command.args, transport: TransportKind.stdio };
  client = new LanguageClient("gold", OUTPUT_NAME, { run, debug: run }, {
    documentSelector: [{ scheme: "file", language: "grm" }, { scheme: "untitled", language: "grm" }],
    outputChannel: output,
  });
  try {
    await client.start();
  } catch (e) {
    client = undefined;
    output.appendLine(`The server did not start: ${e}`);
    await offerSettings("the language server did not start; check the java and jar paths (see the output panel).");
  }
}

async function stopServer() {
  if (client) {
    const old = client;
    client = undefined;
    try {
      await old.stop();
    } catch (e) {
      output.appendLine(`Stopping the server failed: ${e}`);
    }
  }
}

async function restartServer() {
  await stopServer();
  await startServer();
}

async function activate(context) {
  output = vscode.window.createOutputChannel(OUTPUT_NAME);
  context.subscriptions.push(
    output,
    vscode.commands.registerCommand("gold.restartServer", restartServer),
    vscode.commands.registerCommand("gold.showServerLog", () => output.show(true)),
    vscode.workspace.onDidChangeConfiguration(async (e) => {
      if (e.affectsConfiguration("gold.server")) {
        const restart = "Restart";
        const choice = await vscode.window.showInformationMessage(
          "GOLD Grammar: the server settings changed.", restart);
        if (choice === restart) {
          await restartServer();
        }
      }
    }),
  );
  await startServer();
}

async function deactivate() {
  await stopServer();
}

module.exports = { activate, deactivate };
