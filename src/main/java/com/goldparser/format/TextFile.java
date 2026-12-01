package com.goldparser.format;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;

/**
 * A text file's content together with what is needed to write it back the way it was: its charset and whether it
 * starts with a byte-order mark. UTF-8 (with or without a mark) and UTF-16 with a mark are recognised.
 *
 * @param text    the decoded text, without the byte-order mark
 * @param charset how the text was encoded
 * @param bom     the byte-order mark the file started with, empty if none
 */
public record TextFile(String text, Charset charset, byte[] bom) {
    private static final byte[] UTF8_BOM = {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};
    private static final byte[] LE_BOM = {(byte) 0xFF, (byte) 0xFE};
    private static final byte[] BE_BOM = {(byte) 0xFE, (byte) 0xFF};

    /**
     * @param bytes the file content
     * @return the decoded file
     * @throws IllegalArgumentException if the bytes are not valid in the encoding they announce (UTF-8 if none)
     */
    public static TextFile decode(byte[] bytes) {
        Charset cs = StandardCharsets.UTF_8;
        byte[] bom = new byte[0];
        if (startsWith(bytes, UTF8_BOM)) {
            bom = UTF8_BOM;
        } else if (startsWith(bytes, LE_BOM)) {
            cs = StandardCharsets.UTF_16LE;
            bom = LE_BOM;
        } else if (startsWith(bytes, BE_BOM)) {
            cs = StandardCharsets.UTF_16BE;
            bom = BE_BOM;
        }
        try {
            String text = cs.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes, bom.length, bytes.length - bom.length)).toString();
            return new TextFile(text, cs, bom);
        } catch (CharacterCodingException e) {
            throw new IllegalArgumentException("not valid " + cs.name() + " text", e);
        }
    }

    /**
     * Decodes grammar source the way GOLD reads it: a UTF-8 or UTF-16 byte-order mark selects the encoding and is
     * dropped; without one the bytes are UTF-8 if valid, otherwise a legacy single-byte code page (Windows-1252).
     *
     * @param bytes the file content
     * @return the text, never failing on invalid UTF-8
     */
    public static String decodeSource(byte[] bytes) {
        if (startsWith(bytes, UTF8_BOM) || startsWith(bytes, LE_BOM) || startsWith(bytes, BE_BOM)) {
            return decode(bytes).text();
        }
        try {
            return decode(bytes).text();
        } catch (IllegalArgumentException e) {
            return new String(bytes, Charset.forName("windows-1252"));
        }
    }

    /**
     * @param file a grammar source file
     * @return its text, see {@link #decodeSource(byte[])}
     * @throws java.io.IOException if the file cannot be read
     */
    public static String readSource(java.nio.file.Path file) throws java.io.IOException {
        return decodeSource(java.nio.file.Files.readAllBytes(file));
    }

    /** @return the bytes of {@code newText} in this file's encoding, with its byte-order mark */
    public byte[] encode(String newText) {
        byte[] body = newText.getBytes(charset);
        byte[] out = new byte[bom.length + body.length];
        System.arraycopy(bom, 0, out, 0, bom.length);
        System.arraycopy(body, 0, out, bom.length, body.length);
        return out;
    }

    private static boolean startsWith(byte[] bytes, byte[] prefix) {
        if (bytes.length < prefix.length) {
            return false;
        }
        for (int i = 0; i < prefix.length; i++) {
            if (bytes[i] != prefix[i]) {
                return false;
            }
        }
        return true;
    }
}
