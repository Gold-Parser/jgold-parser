package com.goldparser.io;

import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * A GOLD table file read as far as it can be read, without interpreting the records. Unlike the
 * {@link SerializationStrategy} implementations, which reject a damaged file as a whole, this keeps the records
 * before the damage and reports where reading stopped.
 */
public final class RawTableFile {
    private final String header;
    private final TableFormat format;
    private final List<RawRecord> records;
    private final String error;

    private RawTableFile(String header, List<RawRecord> records, String error) {
        this.header = header;
        this.format = TableFormat.fromHeader(header);
        this.records = List.copyOf(records);
        this.error = error;
    }

    /**
     * @param bytes the content of a file
     * @return what could be read of it; a file without a GOLD header has no records
     */
    public static RawTableFile parse(byte[] bytes) {
        ByteBuffer bb = GoldRecords.buffer(bytes);
        String header = readHeader(bb);
        List<RawRecord> records = new ArrayList<>();
        if (!TableFormat.isGoldHeader(header)) {
            return new RawTableFile(header, records, null);
        }
        TableFormat format = TableFormat.fromHeader(header);
        while (bb.hasRemaining()) {
            int offset = bb.position();
            try {
                records.add(readRecord(bb, records.size() + 1, offset, format));
            } catch (BufferUnderflowException e) {
                return new RawTableFile(header, records, damage(records, offset, "the file ends inside the record"));
            } catch (IllegalStateException e) {
                return new RawTableFile(header, records, damage(records, offset, e.getMessage()));
            }
        }
        return new RawTableFile(header, records, null);
    }

    private static String damage(List<RawRecord> records, int offset, String what) {
        return "record " + (records.size() + 1) + " at byte " + offset + ": " + what;
    }

    private static String readHeader(ByteBuffer bb) {
        try {
            return GoldRecords.readString(bb);
        } catch (BufferUnderflowException e) {
            return "";
        }
    }

    private static RawRecord readRecord(ByteBuffer bb, int number, int offset, TableFormat format) {
        if ((bb.get() & 0xFF) != 'M') {
            throw new IllegalStateException("expected record marker 'M'");
        }
        int count = (bb.getShort() & 0xFFFF) - 1;
        if (count < 0 || bb.get() != 'b') {
            throw new IllegalStateException("a record must start with a byte holding its type");
        }
        char type = (char) (bb.get() & 0xFF);
        List<RawField> fields = new ArrayList<>(count);
        for (int k = 0; k < count; k++) {
            fields.add(readField(bb, format));
        }
        return new RawRecord(number, offset, type, fields);
    }

    private static RawField readField(ByteBuffer bb, TableFormat format) {
        int kind = bb.get() & 0xFF;
        return switch (kind) {
            case 'E' -> new RawField('E', null);
            case 'b' -> new RawField('b', bb.get() & 0xFF);
            case 'B' -> new RawField('B', bb.get() != 0);
            case 'I' -> new RawField('I', format.unsignedIntegers() ? bb.getShort() & 0xFFFF : (int) bb.getShort());
            case 'S' -> new RawField('S', GoldRecords.readString(bb));
            default -> throw new IllegalStateException("unknown field type '" + (char) kind + "'");
        };
    }

    /** @return the header string, empty when the file is too short to have one */
    public String header() {
        return header;
    }

    /** @return the format the header announces */
    public TableFormat format() {
        return format;
    }

    /** @return the records read, in file order */
    public List<RawRecord> records() {
        return records;
    }

    /** @return where and why reading stopped early, if it did */
    public Optional<String> error() {
        return Optional.ofNullable(error);
    }
}
