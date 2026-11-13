package com.goldparser.template.pgt;

import com.goldparser.template.TemplateException;
import java.util.List;

/**
 * Produces text from a parsed template by walking its tree. Text lines get their variables substituted; a loop
 * block repeats its body once per table item; a setting directive inside a block applies to the whole block
 * (at the top level it applies from that point on).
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
        renderNodes(template.body(), Scope.root(), RenderSettings.defaults(), out);
        return out.toString();
    }

    private void renderNodes(List<PgtTemplate.Node> nodes, Scope scope, RenderSettings settings, StringBuilder out) {
        RenderSettings current = settings;
        for (PgtTemplate.Node node : nodes) {
            if (node instanceof PgtTemplate.Text) {
                out.append(scope.substitute(((PgtTemplate.Text) node).content())).append(lineSeparator);
            } else if (node instanceof PgtTemplate.SettingDirective) {
                PgtTemplate.SettingDirective d = (PgtTemplate.SettingDirective) node;
                current = current.with(d.setting(), d.value());
            } else {
                renderBlock((PgtTemplate.Block) node, scope, current, out);
            }
        }
    }

    private void renderBlock(PgtTemplate.Block block, Scope parent, RenderSettings settings, StringBuilder out) {
        RenderSettings local = settings;
        for (PgtTemplate.Node child : block.children()) {
            if (child instanceof PgtTemplate.SettingDirective) {
                PgtTemplate.SettingDirective d = (PgtTemplate.SettingDirective) child;
                local = local.with(d.setting(), d.value());
            }
        }
        try {
            if (block.kind().isLoop()) {
                for (Scope item : scopes.itemScopes(block.kind(), parent, local)) {
                    renderNodes(block.children(), item, local, out);
                }
            } else {
                renderNodes(block.children(), scopes.blockScope(block.kind(), parent, local), local, out);
            }
        } catch (IllegalStateException e) {
            throw new TemplateException(e.getMessage());
        }
    }
}
