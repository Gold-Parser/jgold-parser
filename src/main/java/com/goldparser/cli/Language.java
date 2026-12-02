package com.goldparser.cli;

import com.goldparser.diagnostic.Diagnostic;
import com.goldparser.model.CompiledGrammar;
import java.nio.file.Path;
import java.util.List;

/**
 * A language ready to parse with.
 *
 * @param file     where it was loaded from
 * @param grammar  its compiled tables
 * @param warnings what the grammar compiler warned about; empty for a table file
 * @param source   the grammar text the warnings refer to; empty for a table file
 */
record Language(Path file, CompiledGrammar grammar, List<Diagnostic> warnings, String source) { }
