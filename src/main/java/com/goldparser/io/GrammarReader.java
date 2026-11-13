package com.goldparser.io;

import com.goldparser.model.CompiledGrammar;
import java.io.IOException;
import java.io.InputStream;

/** Read half of a table format. */
public interface GrammarReader {
    /**
     * @param in source (not closed)
     * @return the loaded grammar
     * @throws IOException on I/O failure or malformed content
     */
    CompiledGrammar read(InputStream in) throws IOException;
}
