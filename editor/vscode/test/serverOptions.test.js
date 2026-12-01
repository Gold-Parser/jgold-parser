"use strict";

// Run with: node test/serverOptions.test.js
const assert = require("assert");
const fs = require("fs");
const os = require("os");
const path = require("path");
const { buildServerCommand, expand } = require("../src/serverOptions");

const dir = fs.mkdtempSync(path.join(os.tmpdir(), "gold-ext-"));
const jar = path.join(dir, "gold-parser-generator-1.0.0.jar");
fs.writeFileSync(jar, "");
fs.mkdirSync(path.join(dir, "ws", "target"), { recursive: true });
const built = path.join(dir, "ws", "target", "gold-parser-generator-1.0.0.jar");
fs.writeFileSync(built, "");

// the configured jar, java from the PATH, default arguments
let r = buildServerCommand({ jarPath: jar }, [], {});
assert.deepStrictEqual(r, { command: "java", args: ["-jar", jar, "lsp"] });

// every option
r = buildServerCommand({ jarPath: jar, javaPath: "/jdk/bin/java", jvmArgs: ["-Xmx1g"], verbose: true,
  logDir: "${workspaceFolder}/logs", args: ["--host", "x"] }, ["/w"], {});
assert.deepStrictEqual(r, { command: "/jdk/bin/java",
  args: ["-Xmx1g", "-jar", jar, "lsp", "--verbose", "--log-dir", "/w/logs", "--host", "x"] });

// a missing jar is an error; an empty setting looks in target/ of the workspace
assert.ok(buildServerCommand({ jarPath: path.join(dir, "nope.jar") }, [], {}).error);
assert.strictEqual(buildServerCommand({}, [path.join(dir, "ws")], {}).args[1], built);
assert.ok(buildServerCommand({}, [path.join(dir, "empty")], {}).error.includes("gold.server.jarPath"));

// JAVA_HOME is used when it has a java
fs.mkdirSync(path.join(dir, "jh", "bin"), { recursive: true });
const exe = path.join(dir, "jh", "bin", process.platform === "win32" ? "java.exe" : "java");
fs.writeFileSync(exe, "");
assert.strictEqual(buildServerCommand({ jarPath: jar }, [], { JAVA_HOME: path.join(dir, "jh") }).command, exe);

// path expansion
assert.strictEqual(expand("~/x", []), path.join(os.homedir(), "/x"));
assert.strictEqual(expand("", []), "");
console.log("serverOptions: all tests passed");
