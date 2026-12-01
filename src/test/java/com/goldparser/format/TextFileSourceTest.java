package com.goldparser.format;

import static com.goldparser.testing.MiniTest.eq;

import com.goldparser.grammar.MetaLanguageParser;
import com.goldparser.testing.MiniTest;
import java.nio.charset.StandardCharsets;

/** Grammar sources are read like GOLD reads them: BOMs, UTF-16 and legacy ANSI text. */
public final class TextFileSourceTest {
    private TextFileSourceTest() { }

    private static final String GRAMMAR = "\"Name\" = 'X'\nA = 'a'\n<S> ::= A\n";

    /** @return the number of failed tests */
    public static int run() {
        MiniTest t = new MiniTest("decodeSource");
        t.test("a UTF-8 byte-order mark is dropped", () -> {
            byte[] body = GRAMMAR.getBytes(StandardCharsets.UTF_8);
            byte[] all = new byte[body.length + 3];
            all[0] = (byte) 0xEF; all[1] = (byte) 0xBB; all[2] = (byte) 0xBF;
            System.arraycopy(body, 0, all, 3, body.length);
            eq(GRAMMAR, TextFile.decodeSource(all));
            new MetaLanguageParser().parse(TextFile.decodeSource(all));
        });
        t.test("UTF-16 with a byte-order mark is decoded", () -> {
            eq(GRAMMAR, TextFile.decodeSource(("﻿" + GRAMMAR).getBytes(StandardCharsets.UTF_16BE)));
            byte[] le = GRAMMAR.getBytes(StandardCharsets.UTF_16LE);
            byte[] all = new byte[le.length + 2];
            all[0] = (byte) 0xFF; all[1] = (byte) 0xFE;
            System.arraycopy(le, 0, all, 2, le.length);
            eq(GRAMMAR, TextFile.decodeSource(all));
        });
        t.test("invalid UTF-8 falls back to Windows-1252", () -> {
            eq("café", TextFile.decodeSource(new byte[] {'c', 'a', 'f', (byte) 0xE9}));
        });
        t.test("no-break spaces separate tokens", () -> {
            new MetaLanguageParser().parse("A = 'a'\n<S>  ::= A\n");
        });
        return t.finish();
    }
}
