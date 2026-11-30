package com.goldparser.inspect;

import com.goldparser.inspect.entry.EntryDecoder;
import com.goldparser.inspect.entry.TableEntry;
import com.goldparser.inspect.table.Tables;
import com.goldparser.io.RawTableFile;
import com.goldparser.io.TableFormat;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

/**
 * A table file read for inspection: its header, every record decoded in file order, the lookup tables made from
 * them, and where reading stopped if the file is damaged.
 */
public final class InspectedTable {
    private final RawTableFile file;
    private final List<TableEntry> entries;
    private final Tables tables;

    private InspectedTable(RawTableFile file, List<TableEntry> entries, Tables tables) {
        this.file = file;
        this.entries = entries;
        this.tables = tables;
    }

    /**
     * @param bytes the content of a table file
     * @return the inspected table
     * @throws IOException if the content is not a GOLD table file
     */
    public static InspectedTable of(byte[] bytes) throws IOException {
        RawTableFile file = RawTableFile.parse(bytes);
        if (!TableFormat.isGoldHeader(file.header())) {
            throw new IOException("not a GOLD Parser table file (header \"" + file.header() + "\")");
        }
        List<TableEntry> entries = EntryDecoder.forFormat(file.format()).decodeAll(file.records());
        Tables.Builder builder = Tables.builder();
        entries.forEach(e -> e.registerIn(builder));
        return new InspectedTable(file, entries, builder.build());
    }

    /**
     * @param path a table file
     * @return the inspected table
     * @throws IOException if the file is missing, unreadable or not a GOLD table file
     */
    public static InspectedTable load(Path path) throws IOException {
        if (!Files.isRegularFile(path)) {
            throw new IOException("File not found: " + path);
        }
        try {
            return of(Files.readAllBytes(path));
        } catch (IOException e) {
            throw new IOException(path + ": " + e.getMessage(), e);
        }
    }

    /** @return the header string */
    public String header() { return file.header(); }

    /** @return the file format */
    public TableFormat format() { return file.format(); }

    /** @return the records, decoded, in file order */
    public List<TableEntry> entries() { return entries; }

    /** @return the lookup tables */
    public Tables tables() { return tables; }

    /** @return where and why reading stopped early, if it did */
    public Optional<String> error() { return file.error(); }
}
