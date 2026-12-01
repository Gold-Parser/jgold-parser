package com.goldparser.lsp.feature;

import com.goldparser.diagnostic.Diagnostic;
import com.goldparser.lsp.analysis.Analysis;
import java.util.List;

/** Knows how to fix one kind of problem. */
interface QuickFix {
    /** @return the fixes for the problem, none if this kind does not apply to it */
    List<Fix> fixes(Analysis analysis, Diagnostic problem);
}
