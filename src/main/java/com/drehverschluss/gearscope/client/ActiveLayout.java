package com.drehverschluss.gearscope.client;

import com.drehverschluss.gearscope.client.style.GearscopeStyles;
import com.drehverschluss.gearscope.client.style.StyleDefinition;
import com.drehverschluss.gearscope.core.GearscopeLayout;
import com.google.gson.JsonObject;
import java.util.IdentityHashMap;
import java.util.Map;
import javax.annotation.Nullable;

/**
 * The positions of the Gearscope screen on the client: the built-in defaults, then layout.json (from the topmost resource
 * pack), then the "layout" of a style. Installed as {@link GearscopeLayout#current()} for the active style; one layout
 * per style is built when first needed and kept until the next resource reload.
 */
public final class ActiveLayout {
    @Nullable
    private static volatile JsonObject layoutJson;
    private static final Map<StyleDefinition, GearscopeLayout> BY_STYLE = new IdentityHashMap<>();
    // The active style is asked for many times per frame; remember the last answer.
    @Nullable
    private static volatile StyleDefinition lastStyle;
    private static volatile GearscopeLayout lastLayout = GearscopeLayout.DEFAULT;

    private ActiveLayout() {
    }

    /** The layout of the active style. */
    public static GearscopeLayout current() {
        StyleDefinition style = GearscopeStyles.active();
        if (style == lastStyle) {
            return lastLayout;
        }
        GearscopeLayout layout = forStyle(style);
        lastLayout = layout;
        lastStyle = style;
        return layout;
    }

    /** The layout a style shows (for the previews in the settings screen and for the active style). */
    public static synchronized GearscopeLayout forStyle(StyleDefinition style) {
        return BY_STYLE.computeIfAbsent(style, ActiveLayout::build);
    }

    /** Called after every resource reload with the new layout.json (null if there is none). */
    static synchronized void setLayoutJson(@Nullable JsonObject json) {
        layoutJson = json;
        BY_STYLE.clear();
        lastStyle = null;
    }

    private static GearscopeLayout build(StyleDefinition style) {
        GearscopeLayout.Builder builder = new GearscopeLayout.Builder();
        JsonObject json = layoutJson;
        if (json != null) {
            LayoutLoader.applyQuietly(json, LayoutLoader.LOCATION, false, builder);
        }
        if (style.layout() != null) {
            LayoutLoader.applyQuietly(style.layout(), style.id(), true, builder);
        }
        return builder.build();
    }
}
