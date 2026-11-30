package com.goldparser.cli.inspect;

import com.goldparser.cli.Command;
import com.goldparser.cli.ExitCodes;
import com.goldparser.inspect.InspectedTable;
import com.goldparser.inspect.diff.TableDiffer;
import com.goldparser.inspect.report.TableReport;
import com.goldparser.inspect.tree.TreeNode;
import com.goldparser.inspect.tree.TreeRenderer;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * {@code inspect}: shows every record of a GOLD table file (.cgt or .egt, told apart by the header) as a tree, or
 * only the differences to a second file. The work is done by the {@code com.goldparser.inspect} package; this class
 * connects it to the command line.
 */
public final class InspectCommand implements Command {
    @Override
    public String name() {
        return "inspect";
    }

    @Override
    public String description() {
        return "Show every record of a CGT|EGT file as a tree, check it, or compare two files";
    }

    @Override
    public String help() {
        return InspectHelp.text();
    }

    @Override
    public int execute(List<String> args, PrintStream out, PrintStream err) throws IOException {
        InspectRequest request = InspectRequestParser.parse(args);
        InspectedTable first;
        InspectedTable second = null;
        try {
            first = InspectedTable.load(request.input());
            if (request.compareTo().isPresent()) {
                second = InspectedTable.load(request.compareTo().get());
            }
        } catch (IOException e) {
            err.println("error: " + e.getMessage());
            return ExitCodes.USAGE;
        }
        TreeNode root = new TreeNode(headline(request));
        boolean problems;
        if (second == null) {
            new TableReport(first, request.selection(), request.options()).appendTo(root);
            problems = first.error().isPresent();
        } else {
            problems = new TableDiffer(request.selection(), request.matchMode(), request.options().byName())
                    .diff(first, second, root);
        }
        write(new TreeRenderer(request.style()).render(root), request.output(), out);
        return problems ? ExitCodes.FAILURE : ExitCodes.OK;
    }

    private static String headline(InspectRequest r) {
        String a = r.input().getFileName().toString();
        if (r.compareTo().isEmpty()) {
            return r.noFilename() ? "GOLD Parser table" : "File: " + a;
        }
        return r.noFilename() ? "Differences between A and B"
                : "Differences: A = " + a + ", B = " + r.compareTo().get().getFileName();
    }

    private static void write(String text, java.util.Optional<Path> file, PrintStream out) throws IOException {
        if (file.isPresent()) {
            Files.writeString(file.get(), text, StandardCharsets.UTF_8);
        } else {
            out.write(text.getBytes(StandardCharsets.UTF_8));
            out.flush();
        }
    }
}
