package com.goldparser.lsp;

import static com.goldparser.testing.MiniTest.check;
import static com.goldparser.testing.MiniTest.eq;

import com.goldparser.lsp.json.Json;
import com.goldparser.lsp.json.JsonObject;
import com.goldparser.testing.MiniTest;
import java.util.List;

/** The language server's JSON codec. */
public final class JsonTest {
    private JsonTest() { }

    /** @return the number of failed tests */
    public static int run() {
        MiniTest t = new MiniTest("lsp json");
        t.test("objects, arrays, numbers, booleans and null are read", () -> {
            JsonObject o = Json.parseObject("{\"a\": [1, 2.5, true, null], \"b\": {\"c\": \"x\"}, \"n\": -7}");
            eq("x", o.object("b").string("c").orElseThrow());
            eq(-7, o.integer("n").orElseThrow());
            eq(java.util.Arrays.asList(1L, 2.5, true, null), o.get("a"));
        });
        t.test("string escapes are decoded and written back", () -> {
            JsonObject o = Json.parseObject("{\"s\": \"a\\n\\\"b\\\"\\u0041\\\\\"}");
            eq("a\n\"b\"A\\", o.string("s").orElseThrow());
            eq("{\"s\":\"a\\n\\\"b\\\"A\\\\\"}", Json.write(o));
        });
        t.test("control characters are escaped when writing", () -> eq("\"\\u0001\"", Json.write("\u0001")));
        t.test("a built object keeps its order and writes null members", () ->
                eq("{\"z\":1,\"a\":null,\"l\":[true,\"x\"]}", Json.write(Json.object("z", 1, "a", null, "l",
                        List.of(true, "x")))));
        t.test("invalid JSON is an IllegalArgumentException", () -> {
            for (String bad : new String[] {"{", "[1,", "{\"a\" 1}", "tru", "\"abc", "{} x", ""}) {
                try {
                    Json.parse(bad);
                    check(false, "accepted " + bad);
                } catch (IllegalArgumentException expected) {
                    // fine
                }
            }
        });
        return t.finish();
    }

    /** @param args unused */
    public static void main(String[] args) {
        MiniTest.exit(run());
    }
}
