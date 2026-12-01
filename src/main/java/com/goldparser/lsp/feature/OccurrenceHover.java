package com.goldparser.lsp.feature;

import com.goldparser.lsp.analysis.Analysis;
import com.goldparser.lsp.analysis.NameKind;
import com.goldparser.lsp.analysis.Occurrence;

/** The hover text for names of one kind. */
interface OccurrenceHover {
    /** @return the kind of name this explains */
    NameKind kind();

    /** @return markdown about the name */
    String markdown(Analysis analysis, Occurrence name);
}
