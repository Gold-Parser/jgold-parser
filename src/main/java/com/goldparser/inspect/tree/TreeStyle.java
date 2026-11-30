package com.goldparser.inspect.tree;

/** The characters a tree is drawn with. */
public enum TreeStyle {
    /** Box-drawing characters. */
    UNICODE("├─ ", "└─ ", "│  ", "   "),
    /** Plain ASCII, for terminals and files that cannot show box-drawing characters. */
    ASCII("|-- ", "`-- ", "|   ", "    ");

    private final String branch;
    private final String lastBranch;
    private final String pipe;
    private final String blank;

    TreeStyle(String branch, String lastBranch, String pipe, String blank) {
        this.branch = branch;
        this.lastBranch = lastBranch;
        this.pipe = pipe;
        this.blank = blank;
    }

    String branch(boolean last) {
        return last ? lastBranch : branch;
    }

    String continuation(boolean last) {
        return last ? blank : pipe;
    }
}
