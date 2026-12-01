"use strict";

const fs = require("fs");
const os = require("os");
const path = require("path");

const JAR_PATTERN = /^gold-parser-generator.*\.jar$/;

/** Expands `~` and `${workspaceFolder}` in a path setting. */
function expand(value, workspaceFolders) {
  if (!value) {
    return "";
  }
  const folder = workspaceFolders.length > 0 ? workspaceFolders[0] : "";
  let result = value.replace(/\$\{workspaceFolder\}/g, folder);
  if (result === "~" || result.startsWith("~/") || result.startsWith("~\\")) {
    result = path.join(os.homedir(), result.slice(1));
  }
  return result;
}

/** The newest jar named like the tool's jar in `<folder>/target`, or undefined. */
function findBuiltJar(folder) {
  const target = path.join(folder, "target");
  try {
    const jars = fs.readdirSync(target).filter((n) => JAR_PATTERN.test(n)).sort();
    return jars.length > 0 ? path.join(target, jars[jars.length - 1]) : undefined;
  } catch (e) {
    return undefined;
  }
}

/** The jar to run: the setting, else a built jar in a workspace folder. Returns {jar} or {error}. */
function resolveJar(setting, workspaceFolders) {
  const configured = expand(setting, workspaceFolders);
  if (configured) {
    if (!fs.existsSync(configured)) {
      return { error: `The jar file set in gold.server.jarPath does not exist: ${configured}` };
    }
    return { jar: configured };
  }
  for (const folder of workspaceFolders) {
    const jar = findBuiltJar(folder);
    if (jar) {
      return { jar };
    }
  }
  return {
    error: "Set gold.server.jarPath to gold-parser-generator-1.0.0.jar (build it with 'mvn package').",
  };
}

/** The java executable: the setting, else JAVA_HOME, else the PATH. */
function resolveJava(setting, workspaceFolders, env) {
  const configured = expand(setting, workspaceFolders);
  if (configured) {
    return configured;
  }
  if (env.JAVA_HOME) {
    const exe = process.platform === "win32" ? "java.exe" : "java";
    const candidate = path.join(env.JAVA_HOME, "bin", exe);
    if (fs.existsSync(candidate)) {
      return candidate;
    }
  }
  return "java";
}

/**
 * The command line that starts the server.
 * @param {object} config values of the gold.server.* settings
 * @param {string[]} workspaceFolders paths of the open folders
 * @param {object} env the environment variables
 * @returns {{command: string, args: string[]} | {error: string}}
 */
function buildServerCommand(config, workspaceFolders, env) {
  const jar = resolveJar(config.jarPath, workspaceFolders);
  if (jar.error) {
    return { error: jar.error };
  }
  const args = [...(config.jvmArgs || []), "-jar", jar.jar, "lsp"];
  if (config.verbose) {
    args.push("--verbose");
  }
  const logDir = expand(config.logDir, workspaceFolders);
  if (logDir) {
    args.push("--log-dir", logDir);
  }
  args.push(...(config.args || []));
  return { command: resolveJava(config.javaPath, workspaceFolders, env), args };
}

module.exports = { buildServerCommand, expand, resolveJar, resolveJava };
