package com.goldparser.template.pgt;

import com.goldparser.template.TemplateException;
import java.util.List;

/**
 * Produces text from a parsed template by walking its tree. Text lines get their variables substituted; a loop
 * block repeats its body once per table item. Settings are global and sequential, as in GOLD Builder: a
 * {@code ##TAG value} line applies from where it is met until another one changes it, whichever block it is in;
 * constant names and padding widths are fixed when a loop starts, while the delimiter is read each time it is used.
 */
final class PgtRenderer {
    private final ScopeFactory scopes;
    private final String lineSeparator;

    PgtRenderer(ScopeFactory scopes, String lineSeparator) {
        this.scopes = scopes;
        this.lineSeparator = lineSeparator;
    }

    String render(PgtTemplate template) {
        StringBuilder out = new StringBuilder();
        renderNodes(template.body(), scopes.root(), new RenderState(), out);
        return out.toString();
    }

    private void renderNodes(List<PgtTemplate.Node> nodes, Scope scope, RenderState state, StringBuilder out) {
        for (PgtTemplate.Node node : nodes) {
            if (node instanceof PgtTemplate.Text) {
                out.append(scope.substitute(((PgtTemplate.Text) node).content() + lineSeparator));
            } else if (node instanceof PgtTemplate.SettingDirective) {
                PgtTemplate.SettingDirective d = (PgtTemplate.SettingDirective) node;
                state.apply(d.setting(), d.value());
            } else {
                renderBlock((PgtTemplate.Block) node, scope, state, out);
            }
        }
    }

    private void renderBlock(PgtTemplate.Block block, Scope parent, RenderState state, StringBuilder out) {
        try {
            if (block.kind().isLoop()) {
                for (Scope item : scopes.itemScopes(block.kind(), parent, state)) {
                    renderNodes(block.children(), item, state, out);
                }
            } else {
                renderNodes(block.children(), scopes.blockScope(block.kind(), parent, state), state, out);
            }
        } catch (IllegalStateException e) {
            throw new TemplateException(e.getMessage());
        }
    }
}
