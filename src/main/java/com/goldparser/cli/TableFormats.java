package com.goldparser.cli;

import com.goldparser.io.EgtSerializationStrategy;
import com.goldparser.io.SerializationRegistry;
import com.goldparser.io.SerializationStrategy;
import com.goldparser.model.CompiledGrammar;

/** Helpers for the commands that pick a compiled-table format by name ({@code --format}). */
final class TableFormats {
    private TableFormats() { }

    /**
     * @param formats the available formats
     * @param name    a format name or extension such as {@code cgt}, {@code egt} or {@code json}
     * @return the format of that name
     * @throws UsageException if there is none
     */
    static SerializationStrategy named(SerializationRegistry formats, String name) {
        return formats.forExtension(name).orElseThrow(() -> new UsageException(
                "Unknown format '" + name + "' (use " + String.join(", ", formats.supportedExtensions()) + ")"));
    }

    /** @return {@code format}, writing GOLD's property records when it is {@code .egt} and {@code gold} is on */
    static SerializationStrategy forGold(SerializationStrategy format, boolean gold) {
        return gold && format instanceof EgtSerializationStrategy egt ? egt.withGoldProperties() : format;
    }

    /** @return {@code grammar} as it reads back from {@code format}: what a table file of that format holds */
    static CompiledGrammar throughFormat(CompiledGrammar grammar, SerializationStrategy format) {
        return format.fromBytes(format.toBytes(grammar));
    }
}
