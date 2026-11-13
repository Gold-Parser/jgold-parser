package com.goldparser.io;

import com.goldparser.model.CompiledGrammar;
import java.io.IOException;
import java.io.OutputStream;

/** Write half of a table format (Interface Segregation). */
public interface GrammarWriter {
    /**
     * @param grammar the grammar to store
     * @param out     destination (not closed)
     * @throws IOException on I/O failure
     */
    void write(CompiledGrammar grammar, OutputStream out) throws IOException;
}
