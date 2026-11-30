package com.goldparser.inspect.report;

import com.goldparser.inspect.tree.TreeNode;
import com.goldparser.io.RawField;
import com.goldparser.io.RawRecord;

/** Builds the node that lists the raw fields of a record. */
final class RawFieldsNode {
    private RawFieldsNode() { }

    static TreeNode of(RawRecord record) {
        TreeNode node = new TreeNode("raw '" + record.type() + "' at byte " + record.offset() + " ("
                + record.size() + " fields)");
        for (int k = 0; k < record.size(); k++) {
            RawField f = record.fields().get(k);
            node.add("[" + k + "] " + f.kind() + " " + f.describe());
        }
        return node;
    }
}
