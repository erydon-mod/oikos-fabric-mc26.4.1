package com.oliver.oikos.client;

import com.oliver.oikos.options.FamilyUi;
import net.minecraft.client.StringSplitter;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SwitchNameFieldTest {
    // The surrounding pack deliberately measures every character as one pixel.
    private static SwitchNameField field(int width) {
        var font = new net.minecraft.network.chat.FontDescription.Resource(Identifier.fromNamespaceAndPath("oikos", "cinzel"));
        var renderer = new Font(org.mockito.Mockito.mock(Font.Provider.class)) {
            private final StringSplitter metrics = new StringSplitter((ch, style) ->
                    style.getFont().equals(font) ? (ch == 'W' ? 8 : 4) : 1);

            @Override public StringSplitter getSplitter() { return metrics; }
            // EditBox also asks Font directly for the width of candidate text on insertion.
            @Override public int width(String text) { return (int) Math.ceil(metrics.stringWidth(text)); }
            @Override public int width(net.minecraft.network.chat.FormattedText text) {
                return (int) Math.ceil(metrics.stringWidth(text));
            }
            @Override public String plainSubstrByWidth(String text, int width) {
                return metrics.plainHeadByWidth(text, width, Style.EMPTY);
            }
            @Override public String plainSubstrByWidth(String text, int width, boolean backwards) {
                return backwards ? metrics.plainTailByWidth(text, width, Style.EMPTY)
                        : plainSubstrByWidth(text, width);
            }
        };
        return new SwitchNameField(renderer, 12, 20, width, FamilyUi.text("Switch"), FamilyUi.text("Name"));
    }

    @Test void clickUsesTheDisplayedCinzelWidths() {
        var field = field(100);
        field.setValue("West hall");
        field.onClick(new net.minecraft.client.input.MouseButtonEvent(12 + 7, 23, new net.minecraft.client.input.MouseButtonInfo(0, 0)), false);
        assertEquals(0, field.getCursorPosition());
        field.onClick(new net.minecraft.client.input.MouseButtonEvent(12 + 13, 23, new net.minecraft.client.input.MouseButtonInfo(0, 0)), false);
        assertEquals(2, field.getCursorPosition());
    }

    @Test void horizontalScrollAndSelectionUseTheSameFont() {
        var field = field(17);
        field.setValue("ABCDEF");
        field.onClick(new net.minecraft.client.input.MouseButtonEvent(12, 23, new net.minecraft.client.input.MouseButtonInfo(0, 0)), false);
        assertEquals(2, field.getCursorPosition());
        field.setHighlightPos(5);
        assertEquals("CDE", field.getHighlighted());
        field.insertText("W");
        assertEquals("ABWF", field.getValue());
        field.moveCursorToStart(false);
        field.onClick(new net.minecraft.client.input.MouseButtonEvent(12 + 8, 23, new net.minecraft.client.input.MouseButtonInfo(0, 0)), false);
        assertEquals(2, field.getCursorPosition());
    }
}
