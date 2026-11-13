package com.goldparser.grammar;

import com.goldparser.model.AdvanceMode;
import com.goldparser.model.EndingMode;
import java.util.List;

/**
 * A lexical group declared in a grammar definition (all symbols referenced by terminal name).
 *
 * @param name      group name ("Comment Block", "Comment Line", ...)
 * @param container name of the container terminal
 * @param start     name of the start terminal
 * @param end       name of the end terminal (the NewLine terminal for line groups)
 * @param line      whether this is a line group
 * @param advance   advance mode
 * @param ending    ending mode
 * @param nesting   names of groups allowed to nest ({@code "*"} stands for all groups)
 */
public record GroupDef(String name, String container, String start, String end, boolean line,
                       AdvanceMode advance, EndingMode ending, List<String> nesting) {
    /** Marker meaning "every group may nest". */
    public static final String ALL = "*";

    public GroupDef {
        nesting = List.copyOf(nesting);
    }
}
