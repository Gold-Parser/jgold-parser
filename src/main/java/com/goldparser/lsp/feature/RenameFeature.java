package com.goldparser.lsp.feature;

import com.goldparser.grammar.MetaScanner;
import com.goldparser.grammar.MetaToken;
import com.goldparser.lsp.analysis.Document;
import com.goldparser.lsp.analysis.GrammarIndex;
import com.goldparser.lsp.analysis.NameKey;
import com.goldparser.lsp.analysis.NameKind;
import com.goldparser.lsp.analysis.Occurrence;
import com.goldparser.lsp.json.Json;
import com.goldparser.lsp.protocol.LspJson;
import com.goldparser.lsp.rpc.ErrorCodes;
import com.goldparser.lsp.rpc.RpcException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** {@code textDocument/prepareRename} and {@code textDocument/rename} for nonterminals, sets and terminals. */
public final class RenameFeature {
    private RenameFeature() { }

    /**
     * @param doc    the document
     * @param offset the cursor
     * @return {@code {range, placeholder}} for the name under the cursor, or {@code null} if it cannot be renamed
     */
    public static Map<String, Object> prepare(Document doc, int offset) {
        return renameable(doc, offset)
                .map(o -> Json.object("range", LspJson.range(doc.analysis().lines(), o.nameSpan()),
                        "placeholder", o.name()))
                .orElse(null);
    }

    /**
     * @param doc     the document
     * @param offset  the cursor
     * @param newName the new name
     * @return a {@code WorkspaceEdit} changing every definition and use of the name
     * @throws RpcException if the name cannot be renamed or the new name is not valid
     */
    public static Map<String, Object> rename(Document doc, int offset, String newName) {
        Occurrence at = renameable(doc, offset).orElseThrow(
                () -> new RpcException(ErrorCodes.REQUEST_FAILED, "There is no name to rename here"));
        GrammarIndex index = doc.analysis().index();
        String name = newName.strip();
        validate(at.kind(), name);
        String newKey = NameKey.of(name);
        if (!newKey.equals(at.key()) && !index.declarations(at.kind(), newKey).isEmpty()) {
            throw new RpcException(ErrorCodes.REQUEST_FAILED, "'" + name + "' is already defined");
        }
        List<Object> edits = new ArrayList<>();
        for (Occurrence o : index.occurrencesOf(at.kind(), at.key())) {
            if (!o.literal()) {
                edits.add(LspJson.textEdit(doc.analysis().lines(), o.nameSpan(), name));
            }
        }
        return Json.object("changes", Json.object(doc.uri(), edits));
    }

    /** The name under the cursor, unless it is built in, a literal, a parameter, or part of a lexical group. */
    private static Optional<Occurrence> renameable(Document doc, int offset) {
        GrammarIndex index = doc.analysis().index();
        return index.occurrenceAt(offset).filter(o -> {
            if (o.kind() == NameKind.PARAMETER || o.literal()) {
                return false;
            }
            List<Occurrence> declarations = index.declarations(o.kind(), o.key());
            if (declarations.isEmpty()) {
                return false;   // predefined set or implicit literal
            }
            boolean group = o.kind() == NameKind.TERMINAL
                    && (GrammarIndex.isGroupTerminal(o.key()) || declarations.stream()
                            .anyMatch(d -> !d.key().equals(o.key())));
            return !group;
        });
    }

    private static void validate(NameKind kind, String name) {
        if (name.isEmpty()) {
            throw new RpcException(ErrorCodes.INVALID_PARAMS, "The new name is empty");
        }
        if (name.indexOf('\n') >= 0 || name.indexOf('\r') >= 0) {
            throw new RpcException(ErrorCodes.INVALID_PARAMS, "A name cannot contain a line break");
        }
        boolean ok = switch (kind) {
            case NONTERMINAL -> name.indexOf('<') < 0 && name.indexOf('>') < 0;
            case SET -> name.indexOf('{') < 0 && name.indexOf('}') < 0 && name.charAt(0) != '#'
                    && name.charAt(0) != '&';
            case TERMINAL -> isTerminalName(name);
            case PARAMETER -> false;
        };
        if (!ok) {
            throw new RpcException(ErrorCodes.INVALID_PARAMS, "'" + name + "' is not a valid name here");
        }
    }

    /** A terminal name is one or more words, each a single identifier token for the meta-language scanner. */
    private static boolean isTerminalName(String name) {
        MetaScanner.Result r = MetaScanner.scan(name);
        return r.problems().isEmpty() && !r.tokens().isEmpty()
                && r.tokens().stream().allMatch(t -> t.kind() == MetaToken.Kind.IDENT)
                && !GrammarIndex.isGroupTerminal(NameKey.of(name));
    }
}
