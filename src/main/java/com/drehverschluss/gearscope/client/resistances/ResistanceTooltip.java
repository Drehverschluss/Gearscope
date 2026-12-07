package com.drehverschluss.gearscope.client.resistances;

import com.drehverschluss.gearscope.client.GearscopeStyle;
import com.drehverschluss.gearscope.client.attributes.AttributeNameIcons;
import com.drehverschluss.gearscope.client.attributes.RowIcon;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner;
import net.minecraft.client.gui.screens.inventory.tooltip.DefaultTooltipPositioner;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.Holder;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;

/**
 * The tooltip of a resistance row: header (icon, name, total), description, the members of a group, one line per
 * source (icon, slot, name, value), the remaining damage after each source and the bypass note. All lines share one
 * width, so values are right-aligned and separators span the whole tooltip.
 */
public final class ResistanceTooltip {
    /** Keeps the tooltip's frame (4 px outside its content) on the screen at the right edge; vanilla only checks the content. */
    public static final ClientTooltipPositioner POSITIONER = (screenWidth, screenHeight, mouseX, mouseY, width, height) ->
            DefaultTooltipPositioner.INSTANCE.positionTooltip(screenWidth - 4, screenHeight, mouseX, mouseY, width, height);

    // Header and source lines never wrap: wide enough for gem names such as "Perfect Gem of the Combatant".
    private static final int MAX_WIDTH = 280;
    // Texts and group members wrap: the bypass note in German and the five schools of Spell Power fit into one line.
    private static final int MAX_TEXT_WIDTH = 244;
    // Like the modifier lines of Apothic's attribute tooltip (AttributeModifierComponent): 9 px icon, text at 12,
    // 10 px per line; items are 8 px, half a pixel inside.
    private static final int ICON_SIZE = 9;
    private static final int ITEM_SIZE = 8;
    private static final int TEXT_INDENT = 12;
    private static final int LINE_HEIGHT = 10;

    private static final int SLOT_GAP = 6;
    private static final int MAX_SLOT_WIDTH = 90;
    private static final int VALUE_GAP = 10;
    private static final int MEMBER_GAP = 8;
    private static final int SEPARATOR_HEIGHT = 6;
    private static final int SEPARATOR_LINE_Y = 2;
    private static final float NOT_COUNTED_BRIGHTNESS = 0.4F;
    private static final int WHITE = 0xFFFFFFFF;
    private static final String ELLIPSIS = "…";
    private static final String ARROW = " → ";

    /** Resolves icons like the attribute and resistance lists do; null if there is none. */
    public interface Icons {
        /** @param parent group or parent row of {@code row}, or null; a group's icon is the fallback for its members */
        @Nullable
        RowIcon row(Resistances.Row row, @Nullable Resistances.Row parent);

        @Nullable
        RowIcon attribute(Holder<Attribute> attribute);
    }

    private final Font font;
    private final Icons icons;
    private final List<Line> lines = new ArrayList<>();

    private ResistanceTooltip(Font font, Icons icons) {
        this.font = font;
        this.icons = icons;
    }

    public static List<ClientTooltipComponent> build(Resistances.VisibleRow visible, AttributesInResists attributesMode, Font font,
            Icons icons) {
        ResistanceTooltip tooltip = new ResistanceTooltip(font, icons);
        tooltip.addHeader(visible);
        tooltip.addDescription(visible.row());
        if (!visible.members().isEmpty()) {
            tooltip.addMembers(visible);
        }
        if (visible.hasValue()) {
            tooltip.addSources(visible.row().sources(), attributesMode);
        }

        int width = 0;
        for (Line line : tooltip.lines) {
            width = Math.max(width, line.naturalWidth());
        }
        width = Math.min(width, MAX_WIDTH);
        for (Line line : tooltip.lines) {
            line.width = width;
        }
        return List.copyOf(tooltip.lines);
    }

    // --- Building ---

    private void addHeader(Resistances.VisibleRow visible) {
        Resistances.Row row = visible.row();
        MutableComponent name = Component.empty();
        if (visible.parent() != null) {
            name.append(visible.parent().name().copy().append(" › ").withStyle(ChatFormatting.GRAY));
        }
        name.append(row.name().copy().withStyle(ChatFormatting.GOLD));
        RowIcon icon = this.icons.row(row, visible.parent());
        Component value = visible.hasValue() ? colored(Resistances.totalText(row.reduction()), row.reduction()) : null;
        this.lines.add(new EntryLine(this.font, icon, ItemStack.EMPTY, false, null, 0, name, value, icon != null ? TEXT_INDENT : 0));
    }

    private void addDescription(Resistances.Row row) {
        Component description = null;
        if (I18n.exists(row.definition().descKey())) {
            description = Component.translatable(row.definition().descKey());
        } else if (row.definition().automatic()) {
            description = Component.translatable("gearscope.resist.school.desc", row.name());
        }
        if (description != null) {
            this.addText(description.copy().withStyle(ChatFormatting.YELLOW, ChatFormatting.ITALIC), 0);
        }
    }

    private void addMembers(Resistances.VisibleRow visible) {
        List<Member> members = new ArrayList<>();
        int x = 0;
        int y = 0;
        int width = 0;
        for (Resistances.Row member : visible.members()) {
            RowIcon icon = this.icons.row(member, visible.row());
            FormattedCharSequence name = member.name().copy().withStyle(ChatFormatting.GRAY).getVisualOrderText();
            int memberWidth = (icon != null ? TEXT_INDENT : 0) + this.font.width(name);
            if (x > 0 && x + memberWidth > MAX_TEXT_WIDTH) {
                x = 0;
                y += LINE_HEIGHT;
            }
            members.add(new Member(icon, name, x, y));
            width = Math.max(width, x + memberWidth);
            x += memberWidth + MEMBER_GAP;
        }
        this.lines.add(new MembersLine(members, width, y + LINE_HEIGHT));
    }

    private void addSources(List<Resistances.Source> sources, AttributesInResists attributesMode) {
        this.lines.add(new SeparatorLine());
        if (sources.isEmpty()) {
            this.addText(Component.translatable("gearscope.resist.tooltip.no_sources").withStyle(ChatFormatting.DARK_GRAY), 0);
            return;
        }

        int slotWidth = 0;
        boolean anyItem = false;
        for (Resistances.Source source : sources) {
            if (source.item() != null) {
                anyItem = true;
                slotWidth = Math.max(slotWidth, this.font.width(source.item().slot()));
            }
        }
        slotWidth = Math.min(slotWidth, MAX_SLOT_WIDTH);

        // Damage factors of the counted lines, in the order they are listed.
        List<Double> counted = new ArrayList<>();
        double attributeProduct = 1.0;
        boolean attributesCombined = false;
        for (Resistances.Source source : sources) {
            if (source.item() != null) {
                this.addItemSource(source, source.item(), slotWidth);
            } else if (attributesMode == AttributesInResists.OFF) {
                attributeProduct *= source.factor();
                attributesCombined = true;
                continue;
            } else {
                this.addAttributeSource(source);
            }
            if (source.counted()) {
                counted.add(source.factor());
            }
        }
        if (attributesCombined) {
            this.lines.add(new EntryLine(this.font, null, ItemStack.EMPTY, false, null, 0,
                    Component.translatable("gearscope.resist.tooltip.attributes"), sourceValue(attributeProduct), TEXT_INDENT));
            counted.add(attributeProduct);
        }

        if (counted.size() >= 2 || anyItem) {
            this.lines.add(new SeparatorLine());
        }
        if (counted.size() >= 2) {
            this.addText(Component.translatable("gearscope.resist.tooltip.chain", remainingDamage(counted)).withStyle(ChatFormatting.GRAY), 0);
        }
        if (anyItem) {
            this.addText(Component.translatable("gearscope.resist.tooltip.bypass").withStyle(ChatFormatting.DARK_GRAY), 0);
        }
    }

    private void addItemSource(Resistances.Source source, Resistances.ItemOrigin item, int slotWidth) {
        if (source.counted()) {
            this.lines.add(new EntryLine(this.font, null, item.stack(), false, item.slot().copy().withStyle(ChatFormatting.GRAY), slotWidth,
                    item.name(), sourceValue(source.factor()), TEXT_INDENT));
            return;
        }
        Component value = Component.literal(Resistances.sourceText(1.0 - source.factor())).withStyle(ChatFormatting.DARK_GRAY);
        this.lines.add(new EntryLine(this.font, null, item.stack(), true, darkened(item.slot()), slotWidth, darkened(item.name()), value,
                TEXT_INDENT));
        this.addText(Component.translatable("gearscope.resist.tooltip.not_counted").withStyle(ChatFormatting.DARK_GRAY), TEXT_INDENT);
    }

    private void addAttributeSource(Resistances.Source source) {
        MutableComponent name = Component.empty().withStyle(ChatFormatting.WHITE);
        for (Resistances.AttributeValue attribute : source.attributes()) {
            if (!name.getSiblings().isEmpty()) {
                name.append(", ");
            }
            // The icon column shows the icon, so a glyph an icon pack put into the name is dropped.
            AttributeNameIcons.split(Component.translatable(attribute.attribute().value().getDescriptionId())).name().visit((style, part) -> {
                name.append(Component.literal(part).withStyle(style));
                return Optional.empty();
            }, Style.EMPTY);
            name.append(" " + Resistances.valueText(attribute.value()));
        }
        Component label = source.allDamage()
                ? Component.translatable("gearscope.resist.tooltip.all_damage", name).withStyle(ChatFormatting.GRAY) : name;
        RowIcon icon = source.attributes().isEmpty() ? null : this.icons.attribute(source.attributes().get(0).attribute());
        this.lines.add(new EntryLine(this.font, icon, ItemStack.EMPTY, false, null, 0, label, sourceValue(source.factor()), TEXT_INDENT));
    }

    private void addText(Component text, int indent) {
        for (FormattedCharSequence line : this.font.split(text, MAX_TEXT_WIDTH - indent)) {
            this.lines.add(new TextLine(line, indent, this.font.width(line)));
        }
    }

    /** "80 → 72 → 66.2": what is left of 100 damage after each factor; rounded like the total in the header. */
    private static Component remainingDamage(List<Double> factors) {
        MutableComponent result = Component.empty();
        double product = 1.0;
        for (int i = 0; i < factors.size(); i++) {
            product *= factors.get(i);
            MutableComponent value = Component.literal(Resistances.remainingText(1.0 - product));
            if (i > 0) {
                result.append(ARROW);
            }
            result.append(i == factors.size() - 1 ? value.withStyle(ChatFormatting.WHITE) : value);
        }
        return result;
    }

    private static Component sourceValue(double factor) {
        return colored(Resistances.sourceText(1.0 - factor), 1.0 - factor);
    }

    private static Component colored(String text, double reduction) {
        long displayed = Math.round(reduction * 1000.0);
        int color = displayed > 0 ? GearscopeStyle.TOOLTIP_BETTER : displayed < 0 ? GearscopeStyle.TOOLTIP_WORSE : WHITE;
        return Component.literal(text).withColor(color & 0xFFFFFF);
    }

    /** The text in dark grey, without its own colors and formatting codes (fonts are kept). */
    private static Component darkened(Component text) {
        MutableComponent result = Component.empty();
        text.visit((style, part) -> {
            result.append(Component.literal(ChatFormatting.stripFormatting(part))
                    .withStyle(Style.EMPTY.withFont(style.getFont()).withColor(ChatFormatting.DARK_GRAY)));
            return Optional.empty();
        }, Style.EMPTY);
        return result;
    }

    /** The text, shortened with an ellipsis (in the style of the cut part) if it is wider than {@code width}. */
    private static FormattedCharSequence fitted(Font font, Component text, int width) {
        if (font.width(text) <= width) {
            return text.getVisualOrderText();
        }
        FormattedText cut = font.substrByWidth(text, Math.max(0, width - font.width(ELLIPSIS)));
        Style[] last = {text.getStyle()};
        cut.visit((style, part) -> {
            last[0] = style;
            return Optional.empty();
        }, Style.EMPTY);
        return Language.getInstance().getVisualOrder(FormattedText.composite(cut, FormattedText.of(ELLIPSIS, last[0])));
    }

    // --- Lines ---

    private abstract static class Line implements ClientTooltipComponent {
        /** Common width of all lines, set once every line is known. */
        protected int width;

        abstract int naturalWidth();

        @Override
        public int getWidth(Font font) {
            return this.width;
        }

        @Override
        public int getHeight() {
            return LINE_HEIGHT;
        }

        static void drawText(Font font, FormattedCharSequence text, int x, int y, Matrix4f matrix, MultiBufferSource.BufferSource bufferSource) {
            font.drawInBatch(text, x, y, WHITE, true, matrix, bufferSource, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
        }
    }

    private static final class TextLine extends Line {
        private final FormattedCharSequence text;
        private final int indent;
        private final int textWidth;

        TextLine(FormattedCharSequence text, int indent, int textWidth) {
            this.text = text;
            this.indent = indent;
            this.textWidth = textWidth;
        }

        @Override
        int naturalWidth() {
            return this.indent + this.textWidth;
        }

        @Override
        public void renderText(Font font, int x, int y, Matrix4f matrix, MultiBufferSource.BufferSource bufferSource) {
            drawText(font, this.text, x + this.indent, y, matrix, bufferSource);
        }
    }

    private static final class SeparatorLine extends Line {
        @Override
        int naturalWidth() {
            return 0;
        }

        @Override
        public int getHeight() {
            return SEPARATOR_HEIGHT;
        }

        @Override
        public void renderImage(Font font, int x, int y, GuiGraphics guiGraphics) {
            guiGraphics.fill(x, y + SEPARATOR_LINE_Y, x + this.width, y + SEPARATOR_LINE_Y + 1, GearscopeStyle.TOOLTIP_SEPARATOR);
        }
    }

    /** Header or source: icon (or the real item), optional slot column, name, right-aligned value. Never wraps. */
    private static final class EntryLine extends Line {
        @Nullable
        private final RowIcon icon;
        private final ItemStack stack;
        private final boolean dimmed;
        @Nullable
        private final FormattedCharSequence slot;
        private final Component name;
        private final int nameWidth;
        @Nullable
        private final Component value;
        private final int valueWidth;
        private final int textX;
        private final int nameX;
        // The name cut to the common width, which is only known after building.
        @Nullable
        private FormattedCharSequence fittedName;

        EntryLine(Font font, @Nullable RowIcon icon, ItemStack stack, boolean dimmed, @Nullable Component slot, int slotWidth, Component name,
                @Nullable Component value, int textX) {
            this.icon = icon;
            this.stack = stack;
            this.dimmed = dimmed;
            this.slot = slot != null ? fitted(font, slot, slotWidth) : null;
            this.name = name;
            this.nameWidth = font.width(name);
            this.value = value;
            this.valueWidth = value != null ? font.width(value) : 0;
            this.textX = textX;
            this.nameX = textX + (slot != null ? slotWidth + SLOT_GAP : 0);
        }

        /** Space taken by the value and the gap before it. */
        private int valueSpace() {
            return this.value != null ? VALUE_GAP + this.valueWidth : 0;
        }

        @Override
        int naturalWidth() {
            return this.nameX + this.nameWidth + this.valueSpace();
        }

        @Override
        public void renderText(Font font, int x, int y, Matrix4f matrix, MultiBufferSource.BufferSource bufferSource) {
            if (this.fittedName == null) {
                this.fittedName = fitted(font, this.name, this.width - this.nameX - this.valueSpace());
            }
            if (this.slot != null) {
                drawText(font, this.slot, x + this.textX, y, matrix, bufferSource);
            }
            drawText(font, this.fittedName, x + this.nameX, y, matrix, bufferSource);
            if (this.value != null) {
                drawText(font, this.value.getVisualOrderText(), x + this.width - this.valueWidth, y, matrix, bufferSource);
            }
        }

        @Override
        public void renderImage(Font font, int x, int y, GuiGraphics guiGraphics) {
            if (this.icon != null) {
                this.icon.draw(guiGraphics, font, x, y, ICON_SIZE, y, WHITE);
            } else if (!this.stack.isEmpty()) {
                if (this.dimmed) {
                    guiGraphics.setColor(NOT_COUNTED_BRIGHTNESS, NOT_COUNTED_BRIGHTNESS, NOT_COUNTED_BRIGHTNESS, 1.0F);
                }
                RowIcon.drawItem(guiGraphics, this.stack, x + 0.5F, y + 0.5F, ITEM_SIZE);
                if (this.dimmed) {
                    guiGraphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);
                }
            }
        }
    }

    private record Member(@Nullable RowIcon icon, FormattedCharSequence name, int x, int y) {
    }

    /** The members of a group, icon and name side by side, wrapped. */
    private static final class MembersLine extends Line {
        private final List<Member> members;
        private final int contentWidth;
        private final int height;

        MembersLine(List<Member> members, int contentWidth, int height) {
            this.members = members;
            this.contentWidth = contentWidth;
            this.height = height;
        }

        @Override
        int naturalWidth() {
            return this.contentWidth;
        }

        @Override
        public int getHeight() {
            return this.height;
        }

        @Override
        public void renderText(Font font, int x, int y, Matrix4f matrix, MultiBufferSource.BufferSource bufferSource) {
            for (Member member : this.members) {
                int textX = x + member.x() + (member.icon() != null ? TEXT_INDENT : 0);
                drawText(font, member.name(), textX, y + member.y(), matrix, bufferSource);
            }
        }

        @Override
        public void renderImage(Font font, int x, int y, GuiGraphics guiGraphics) {
            for (Member member : this.members) {
                if (member.icon() != null) {
                    member.icon().draw(guiGraphics, font, x + member.x(), y + member.y(), ICON_SIZE, y + member.y(), WHITE);
                }
            }
        }
    }
}
