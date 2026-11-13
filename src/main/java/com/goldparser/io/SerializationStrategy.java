package com.goldparser.io;

import com.goldparser.model.CompiledGrammar;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

/**
 * Strategy for storing {@link CompiledGrammar}s. Add a format by implementing this interface and registering it
 * with a {@link SerializationRegistry}; no existing code changes (Open/Closed).
 */
public interface SerializationStrategy extends GrammarWriter, GrammarReader {

    /** @return a short format name, e.g. "cgt" or "json" */
    String formatName();

    /** @return file extension without dot */
    String fileExtension();

    /** @return the serialized form of {@code grammar} */
    default byte[] toBytes(CompiledGrammar grammar) {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            write(grammar, out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    /** @return the grammar stored in {@code bytes} */
    default CompiledGrammar fromBytes(byte[] bytes) {
        try {
            return read(new ByteArrayInputStream(bytes));
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }
}
