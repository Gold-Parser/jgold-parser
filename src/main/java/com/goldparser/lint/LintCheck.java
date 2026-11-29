package com.goldparser.lint;

import java.util.Arrays;
import java.util.Optional;

/** The checks of {@code lint}, in the order their findings are produced. */
public enum LintCheck {
    /** A terminal that no rule uses. */
    UNUSED_TERMINAL("unused-terminal", "a terminal that no rule uses"),
    /** A non-terminal that cannot be reached from the start symbol. */
    UNREACHABLE("unreachable", "a non-terminal that cannot be reached from the start symbol"),
    /** A non-terminal that derives no sentence. */
    NON_PRODUCTIVE("non-productive", "a non-terminal that derives no sentence (recursion without a base case)"),
    /** A non-terminal that can derive itself as its own first symbol. */
    LEFT_RECURSION("left-recursion", "a non-terminal that can derive itself as its own first symbol, directly or\n"
            + "                    through other non-terminals (direct left recursion is normal for LALR)"),
    /** A rule the parser table never reduces. */
    NEVER_REDUCED("never-reduced", "a rule the parser table never reduces (usually hidden by a conflict)"),
    /** An LALR conflict. */
    CONFLICT("conflict", "an LALR shift/reduce or reduce/reduce conflict, with the shortest input that\n"
            + "                    triggers it and the two competing actions (needs a .grm, not a .cgt)");

    private final String id;
    private final String description;

    LintCheck(String id, String description) {
        this.id = id;
        this.description = description;
    }

    /** @return the name used on the command line and as the diagnostic code */
    public String id() {
        return id;
    }

    /** @return a one-line (or two-line, pre-indented) description for the help text */
    public String description() {
        return description;
    }

    /**
     * @param id a check name
     * @return the check, if the name is known
     */
    public static Optional<LintCheck> byId(String id) {
        return Arrays.stream(values()).filter(c -> c.id.equals(id)).findFirst();
    }
}
