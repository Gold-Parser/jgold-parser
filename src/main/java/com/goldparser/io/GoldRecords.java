package com.goldparser.io;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * The record encoding shared by GOLD's CGT and EGT files. A record is {@code 'M'}, a 16-bit entry count and that
 * many typed entries: {@code 'E'} empty, {@code 'b'} byte, {@code 'B'} boolean, {@code 'I'} 16-bit integer and
 * {@code 'S'} UTF-16LE string ending in a null. By convention the first entry is a byte holding the record's type
 * letter. The formats differ only in whether integers are signed (CGT) or unsigned (EGT).
 */
final class GoldRecords {
    /** Marker for an {@code 'E'} entry. */
    static final Object EMPTY = new Object();

    private GoldRecords() { }

    /**
     * One record read from a file.
     *
     * @param type   the record type letter
     * @param values the entries after the type: Integer, Boolean, String or {@link #EMPTY}
     */
    record Rec(char type, List<Object> values) {
        int size() { return values.size(); }
        int i(int k) { return (Integer) values.get(k); }
        String s(int k) { return (String) values.get(k); }
        boolean b(int k) { return (Boolean) values.get(k); }
        boolean isInteger(int k) { return values.get(k) instanceof Integer; }
    }

    static void write(ByteArrayOutputStream out, char type, List<Object> values, boolean unsigned) {
        out.write('M');
        writeShort(out, values.size() + 1);
        out.write('b');
        out.write(type);
        for (Object v : values) {
            if (v == EMPTY) {
                out.write('E');
            } else if (v instanceof Boolean) {
                out.write('B');
                out.write((Boolean) v ? 1 : 0);
            } else if (v instanceof Integer) {
                int i = (Integer) v;
                int min = unsigned ? 0 : Short.MIN_VALUE;
                int max = unsigned ? 0xFFFF : Short.MAX_VALUE;
                if (i < min || i > max) {
                    throw new IllegalArgumentException("Value " + i + " does not fit the file format's 16-bit "
                            + (unsigned ? "unsigned" : "signed") + " integers");
                }
                out.write('I');
                writeShort(out, i);
            } else {
                out.write('S');
                writeString(out, (String) v);
            }
        }
    }

    static void writeShort(ByteArrayOutputStream out, int v) {
        out.write(v & 0xFF);
        out.write((v >> 8) & 0xFF);
    }

    static void writeString(ByteArrayOutputStream out, String s) {
        out.writeBytes((s + '\0').getBytes(StandardCharsets.UTF_16LE));
    }

    static String readString(ByteBuffer bb) {
        StringBuilder sb = new StringBuilder();
        for (char c = bb.getChar(); c != 0; c = bb.getChar()) {
            sb.append(c);
        }
        return sb.toString();
    }

    /** @return a little-endian view of {@code bytes} */
    static ByteBuffer buffer(byte[] bytes) {
        return ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
    }

    /**
     * Reads every record that follows the header.
     *
     * @throws IOException on malformed content
     */
    static List<Rec> readAll(ByteBuffer bb, boolean unsigned) throws IOException {
        List<Rec> recs = new ArrayList<>();
        while (bb.hasRemaining()) {
            if ((bb.get() & 0xFF) != 'M') {
                throw new IOException("Expected record marker 'M' at byte " + (bb.position() - 1));
            }
            int count = (bb.getShort() & 0xFFFF) - 1;
            if (count < 0 || bb.get() != 'b') {
                throw new IOException("Record must start with a byte type code");
            }
            char type = (char) (bb.get() & 0xFF);
            List<Object> vals = new ArrayList<>(count);
            for (int k = 0; k < count; k++) {
                int t = bb.get() & 0xFF;
                switch (t) {
                    case 'E': vals.add(EMPTY); break;
                    case 'b': vals.add(bb.get() & 0xFF); break;
                    case 'B': vals.add(bb.get() != 0); break;
                    case 'I': vals.add(unsigned ? bb.getShort() & 0xFFFF : (int) bb.getShort()); break;
                    case 'S': vals.add(readString(bb)); break;
                    default: throw new IOException("Unknown value type '" + (char) t + "'");
                }
            }
            recs.add(new Rec(type, vals));
        }
        return recs;
    }
}
