package com.goldparser.cli;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Minimal option parser: positional arguments, {@code --flag}, {@code --option value} and
 * {@code --option=value}. Unknown options are usage errors.
 */
public final class Arguments {
    private final List<String> positionals = new ArrayList<>();
    private final Map<String, String> values = new HashMap<>();
    private final Set<String> flags = new HashSet<>();

    private Arguments() { }

    /**
     * @param raw          the raw arguments
     * @param valueOptions options that take a value, e.g. {@code "-o", "--output"}
     * @param flagOptions  options that do not, e.g. {@code "-v", "--verbose"}
     * @return the parsed arguments
     * @throws UsageException on an unknown option or a missing value
     */
    public static Arguments parse(List<String> raw, Set<String> valueOptions, Set<String> flagOptions) {
        Arguments result = new Arguments();
        for (int i = 0; i < raw.size(); i++) {
            String arg = raw.get(i);
            if (!arg.startsWith("-") || arg.equals("-")) {
                result.positionals.add(arg);
                continue;
            }
            int eq = arg.indexOf('=');
            String name = eq < 0 ? arg : arg.substring(0, eq);
            if (flagOptions.contains(name) && eq < 0) {
                result.flags.add(name);
            } else if (valueOptions.contains(name)) {
                if (eq >= 0) {
                    result.values.put(name, arg.substring(eq + 1));
                } else if (i + 1 < raw.size()) {
                    result.values.put(name, raw.get(++i));
                } else {
                    throw new UsageException("Option " + name + " requires a value");
                }
            } else {
                throw new UsageException("Unknown option: " + arg);
            }
        }
        return result;
    }

    /** @return the positional arguments, in order */
    public List<String> positionals() {
        return List.copyOf(positionals);
    }

    /**
     * @param names every spelling of the option, e.g. {@code "-o", "--output"}
     * @return its value, if given
     */
    public Optional<String> value(String... names) {
        for (String n : names) {
            if (values.containsKey(n)) {
                return Optional.of(values.get(n));
            }
        }
        return Optional.empty();
    }

    /**
     * @param names every spelling of the flag
     * @return whether it was given
     */
    public boolean flag(String... names) {
        for (String n : names) {
            if (flags.contains(n)) {
                return true;
            }
        }
        return false;
    }

    /**
     * @param names descriptions of the expected positional arguments, in order, for error messages
     * @return the positional arguments
     * @throws UsageException if there are fewer or more than expected
     */
    public List<String> requirePositionals(String... names) {
        if (positionals.size() < names.length) {
            throw new UsageException("Missing " + names[positionals.size()]);
        }
        if (positionals.size() > names.length) {
            throw new UsageException("Unexpected argument: " + positionals.get(names.length));
        }
        return List.copyOf(positionals);
    }

    /**
     * @param what description of the expected argument, for the error message
     * @return the single positional argument
     * @throws UsageException if there is not exactly one
     */
    public String singlePositional(String what) {
        if (positionals.size() != 1) {
            throw new UsageException(positionals.isEmpty()
                    ? "Missing " + what
                    : "Expected exactly one " + what + " but got " + positionals.size());
        }
        return positionals.get(0);
    }
}
