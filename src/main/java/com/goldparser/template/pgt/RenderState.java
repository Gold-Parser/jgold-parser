package com.goldparser.template.pgt;

/**
 * The generation settings while a template is rendered. As in GOLD Builder they are global: a {@code ##TAG value}
 * line takes effect from where it is met and stays in effect after the block that contains it ends.
 */
final class RenderState {
    private RenderSettings settings = RenderSettings.defaults();

    /** @return the settings in effect now */
    RenderSettings settings() {
        return settings;
    }

    /** Applies a directive; it stays in effect for the rest of the template. */
    void apply(Setting setting, String value) {
        settings = settings.with(setting, value);
    }
}
