package com.goldparser.cli.inspect;

import com.goldparser.cli.Arguments;
import com.goldparser.cli.UsageException;
import com.goldparser.inspect.entry.MatchMode;
import com.goldparser.inspect.report.ReportOptions;
import com.goldparser.inspect.select.Facet;
import com.goldparser.inspect.select.Selection;
import com.goldparser.inspect.tree.TreeStyle;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;

/** Reads the command line of {@code inspect}. */
final class InspectRequestParser {
    private static final Map<Facet, List<String>> FACET_OPTIONS = Map.ofEntries(
            Map.entry(Facet.PARAMETERS, List.of("-p", "--parameters")),
            Map.entry(Facet.SYMBOLS, List.of("-s", "--symbols")),
            Map.entry(Facet.TERMINALS, List.of("-t", "--terminals")),
            Map.entry(Facet.NONTERMINALS, List.of("-n", "--nonterminals")),
            Map.entry(Facet.GROUPS, List.of("-g", "--groups")),
            Map.entry(Facet.RULES, List.of("-r", "--rules")),
            Map.entry(Facet.DFA, List.of("-d", "--dfa")),
            Map.entry(Facet.LALR, List.of("-l", "--lalr")),
            Map.entry(Facet.FLAGS, List.of("-f", "--flags")),
            Map.entry(Facet.CHECK, List.of("-c", "--check")),
            Map.entry(Facet.ALL, List.of("-a", "--all")),
            Map.entry(Facet.SUMMARY, List.of("--summary")));
    private static final Set<String> VALUE_OPTIONS = Set.of("-o", "--out", "--diff", "--state");
    private static final Set<String> FLAG_OPTIONS = Set.of("--no-filename", "--group", "--raw", "--no-resolve",
            "--ascii", "--diff-index", "--full", "--check-all");

    private InspectRequestParser() { }

    static InspectRequest parse(List<String> args) {
        Set<String> flags = new java.util.HashSet<>(FLAG_OPTIONS);
        FACET_OPTIONS.values().forEach(flags::addAll);
        Arguments a = Arguments.parse(args, VALUE_OPTIONS, flags);
        if (a.flag("--diff-index") && a.value("--diff").isEmpty()) {
            throw new UsageException("--diff-index needs --diff");
        }
        ReportOptions options = new ReportOptions(a.flag("--group"), a.flag("--raw"), !a.flag("--no-resolve"),
                a.flag("--full"), a.flag("--check-all"));
        return new InspectRequest(Path.of(a.singlePositional("CGT or EGT file")),
                a.value("--diff").map(Path::of), a.value("-o", "--out").map(Path::of), a.flag("--no-filename"),
                a.flag("--ascii") ? TreeStyle.ASCII : TreeStyle.UNICODE,
                a.flag("--diff-index") ? MatchMode.BY_INDEX : MatchMode.BY_NAME,
                new Selection(chosenFacets(a), stateNumber(a)), options);
    }

    private static Set<Facet> chosenFacets(Arguments a) {
        Set<Facet> chosen = EnumSet.noneOf(Facet.class);
        FACET_OPTIONS.forEach((facet, names) -> {
            if (a.flag(names.toArray(String[]::new))) {
                chosen.add(facet);
            }
        });
        return chosen;
    }

    private static OptionalInt stateNumber(Arguments a) {
        return a.value("--state").map(text -> {
            try {
                return OptionalInt.of(Integer.parseInt(text.trim()));
            } catch (NumberFormatException e) {
                throw new UsageException("--state needs a state number");
            }
        }).orElse(OptionalInt.empty());
    }
}
