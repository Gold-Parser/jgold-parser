package com.goldparser.cli.inspect;

import com.goldparser.inspect.entry.MatchMode;
import com.goldparser.inspect.report.ReportOptions;
import com.goldparser.inspect.select.Selection;
import com.goldparser.inspect.tree.TreeStyle;
import java.nio.file.Path;
import java.util.Optional;

/**
 * What an {@code inspect} command line asks for.
 *
 * @param input      the file to inspect (A when comparing)
 * @param compareTo  the file to compare with (B), if any
 * @param output     the file to write instead of standard output, if any
 * @param noFilename leave the file names out of the first line
 * @param style      how to draw the tree
 * @param matchMode  how to pair records when comparing
 * @param selection  what to show
 * @param options    the layout of the report
 */
record InspectRequest(Path input, Optional<Path> compareTo, Optional<Path> output, boolean noFilename,
                      TreeStyle style, MatchMode matchMode, Selection selection, ReportOptions options) { }
