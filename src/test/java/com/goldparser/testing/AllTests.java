package com.goldparser.testing;

import com.goldparser.cli.CompileCommandJsonDiagnosticsTest;
import com.goldparser.cli.FmtCommandTest;
import com.goldparser.cli.LintCommandTest;
import com.goldparser.cli.CompileCommandErrorReportTest;
import com.goldparser.cli.CompileCommandDotTest;
import com.goldparser.cli.GoldCommandTest;
import com.goldparser.cli.LexCommandTest;
import com.goldparser.cli.ParseCommandTest;
import com.goldparser.format.TextFileSourceTest;
import com.goldparser.cli.CompileCommandMultipleErrorsTest;
import com.goldparser.cli.CompileCommandConflictReportTest;
import com.goldparser.cli.CompileCommandSemanticErrorReportTest;
import com.goldparser.cli.CompileCommandMissingTokenReportTest;
import com.goldparser.decompile.Cgt2GrmTest;
import com.goldparser.diagnostic.DiagnosticModelTest;
import com.goldparser.diagnostic.JsonDiagnosticRendererTest;
import com.goldparser.diagnostic.ParseDiagnosticsTest;
import com.goldparser.diagnostic.TextDiagnosticRendererTest;
import com.goldparser.engine.ExpectedTerminalsMessageTest;
import com.goldparser.engine.ParserErrorLimitTest;
import com.goldparser.engine.ParserErrorRecoveryTest;
import com.goldparser.engine.TokenSpanTest;
import com.goldparser.grammar.GrammarErrorPositionTest;
import com.goldparser.grammar.GrammarMultipleErrorsTest;
import com.goldparser.lsp.JsonTest;
import com.goldparser.lsp.LspCommandTest;
import com.goldparser.lsp.LspFeatureTest;
import com.goldparser.lsp.LspServerTest;

/** Runs every feature test file. Each file also runs on its own through its own {@code main}. */
public final class AllTests {
    private AllTests() { }

    /** @param args unused */
    public static void main(String[] args) {
        int failures = TokenSpanTest.run()
                + ExpectedTerminalsMessageTest.run()
                + ParserErrorRecoveryTest.run()
                + ParserErrorLimitTest.run()
                + DiagnosticModelTest.run()
                + ParseDiagnosticsTest.run()
                + TextDiagnosticRendererTest.run()
                + JsonDiagnosticRendererTest.run()
                + GrammarErrorPositionTest.run()
                + GrammarMultipleErrorsTest.run()
                + CompileCommandErrorReportTest.run()
                + CompileCommandDotTest.run()
                + GoldCommandTest.run()
                + ParseCommandTest.run()
                + LexCommandTest.run()
                + TextFileSourceTest.run()
                + Cgt2GrmTest.run()
                + CompileCommandMultipleErrorsTest.run()
                + CompileCommandConflictReportTest.run()
                + CompileCommandSemanticErrorReportTest.run()
                + CompileCommandMissingTokenReportTest.run()
                + CompileCommandJsonDiagnosticsTest.run()
                + LintCommandTest.run()
                + FmtCommandTest.run()
                + JsonTest.run()
                + LspFeatureTest.run()
                + LspServerTest.run()
                + LspCommandTest.run();
        System.out.println(failures == 0 ? "ALL FEATURE TESTS PASSED" : failures + " FEATURE TEST(S) FAILED");
        MiniTest.exit(failures);
    }
}
