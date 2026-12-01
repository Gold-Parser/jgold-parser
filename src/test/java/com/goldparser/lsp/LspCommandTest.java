package com.goldparser.lsp;

import static com.goldparser.lsp.LspTestSupport.frame;
import static com.goldparser.lsp.LspTestSupport.notification;
import static com.goldparser.lsp.LspTestSupport.request;
import static com.goldparser.testing.MiniTest.check;
import static com.goldparser.testing.MiniTest.eq;

import com.goldparser.cli.CommandRegistry;
import com.goldparser.cli.LspCommand;
import com.goldparser.cli.UsageException;
import com.goldparser.lsp.json.Json;
import com.goldparser.lsp.json.JsonObject;
import com.goldparser.lsp.rpc.MessageReader;
import com.goldparser.testing.MiniTest;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.net.InetAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The {@code lsp} command: options, transports, verbose output and log files. */
public final class LspCommandTest {
    private LspCommandTest() { }

    private static byte[] session() throws Exception {
        ByteArrayOutputStream all = new ByteArrayOutputStream();
        all.write(frame(request(1, "initialize", Json.object("capabilities", Json.object()))));
        all.write(frame(notification("initialized", Json.object())));
        all.write(frame(request(2, "shutdown", null)));
        all.write(frame(notification("exit", Json.object())));
        return all.toByteArray();
    }

    private static void usageError(String... args) {
        try {
            new LspCommand().execute(List.of(args), new PrintStream(new ByteArrayOutputStream()),
                    new PrintStream(new ByteArrayOutputStream()));
            check(false, "accepted " + String.join(" ", args));
        } catch (UsageException expected) {
            // fine
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    /** @return the number of failed tests */
    public static int run() {
        MiniTest t = new MiniTest("lsp command");
        t.test("the command is registered and described", () -> {
            check(CommandRegistry.withDefaults().find("lsp").isPresent(), "registered");
            String help = new LspCommand().help();
            for (String o : List.of("--stdio", "--port", "--host", "--verbose", "--log-file", "--log-dir")) {
                check(help.contains(o), o);
            }
        });
        t.test("wrong options are usage errors", () -> {
            usageError("--host", "0.0.0.0");
            usageError("--stdio", "--port", "5");
            usageError("--port", "abc");
            usageError("--port", "70000");
            usageError("--log-file", "a.log", "--log-dir", "d");
            usageError("extra");
            usageError("--nope");
        });
        t.test("standard input / output: only protocol messages on stdout, exit code 0 after shutdown", () -> {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ByteArrayOutputStream err = new ByteArrayOutputStream();
            int code = new LspCommand(new ByteArrayInputStream(session())).execute(List.of("--stdio"),
                    new PrintStream(out), new PrintStream(err));
            eq(0, code);
            List<JsonObject> replies = LspTestSupport.unframe(out.toByteArray());
            eq(2, replies.size());
            eq("", err.toString());
        });
        t.test("a session that ends without shutdown gives exit code 1", () -> {
            byte[] input = frame(request(1, "initialize", Json.object()));
            int code = new LspCommand(new ByteArrayInputStream(input)).execute(List.of(),
                    new PrintStream(new ByteArrayOutputStream()), new PrintStream(new ByteArrayOutputStream()));
            eq(1, code);
        });
        t.test("--verbose prints the banner and traces every message to standard error", () -> {
            ByteArrayOutputStream err = new ByteArrayOutputStream();
            new LspCommand(new ByteArrayInputStream(session())).execute(List.of("-v"),
                    new PrintStream(new ByteArrayOutputStream()), new PrintStream(err));
            String text = err.toString(StandardCharsets.UTF_8);
            for (String expected : List.of("Java:", "OS:", "Process id:", "Working directory:", "Transport:         stdio",
                    "Host:", "Port:", "<- initialize (id 1)", "-> response (id 1)", "<- exit")) {
                check(text.contains(expected), expected + " in:\n" + text);
            }
        });
        t.test("--log-file and --log-dir write the traces to a file, even without --verbose", () -> {
            Path dir = Files.createTempDirectory("lsp-log");
            Path file = dir.resolve("sub").resolve("server.log");
            new LspCommand(new ByteArrayInputStream(session())).execute(List.of("--log-file", file.toString()),
                    new PrintStream(new ByteArrayOutputStream()), new PrintStream(new ByteArrayOutputStream()));
            String content = Files.readString(file);
            check(content.contains("<- initialize (id 1)") && content.contains("Transport:"), content);
            Path logs = dir.resolve("logs");
            new LspCommand(new ByteArrayInputStream(session())).execute(List.of("--log-dir", logs.toString()),
                    new PrintStream(new ByteArrayOutputStream()), new PrintStream(new ByteArrayOutputStream()));
            try (var files = Files.list(logs)) {
                List<Path> created = files.toList();
                eq(1, created.size());
                check(created.get(0).getFileName().toString().matches("gold-lsp-\\d{8}-\\d{6}-\\d+\\.log"),
                        created.get(0).toString());
                check(Files.readString(created.get(0)).contains("<- shutdown"), "trace in the file");
            }
        });
        t.test("--port 0 listens on a free local port and serves one client", () -> {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            AtomicInteger code = new AtomicInteger(-1);
            Thread server = new Thread(() -> {
                try {
                    code.set(new LspCommand().execute(List.of("--port", "0"), new PrintStream(out, true),
                            new PrintStream(new ByteArrayOutputStream())));
                } catch (Exception e) {
                    code.set(-2);
                }
            });
            server.setDaemon(true);
            server.start();
            Pattern listening = Pattern.compile("Listening on 127\\.0\\.0\\.1:(\\d+)");
            Matcher m = listening.matcher("");
            for (int i = 0; i < 100 && !m.reset(out.toString()).find(); i++) {
                Thread.sleep(50);
            }
            check(m.find(0), "announced: " + out);
            try (Socket socket = new Socket(InetAddress.getByName("127.0.0.1"), Integer.parseInt(m.group(1)))) {
                socket.getOutputStream().write(session());
                socket.getOutputStream().flush();
                MessageReader reader = new MessageReader(socket.getInputStream());
                check(Json.parseObject(reader.read().orElseThrow()).has("result"), "initialize answered");
            }
            server.join(5000);
            eq(0, code.get());
        });
        return t.finish();
    }

    /** @param args unused */
    public static void main(String[] args) {
        MiniTest.exit(run());
    }
}
