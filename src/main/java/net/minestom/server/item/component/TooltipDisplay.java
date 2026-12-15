package net.minestom.server.item.component;

import net.minestom.server.codec.Codec;
import net.minestom.server.codec.StructCodec;
import net.minestom.server.component.DataComponent;
import net.minestom.server.network.NetworkBuffer;
import net.minestom.server.network.NetworkBufferTemplate;

import java.util.HashSet;
import java.util.Set;

/**
 * Controls how the client shows the tooltip of an item.
 *
 * @param splitLines       whether long tooltip lines wrap onto several lines
 * @param hideTooltip      whether the tooltip is hidden entirely
 * @param hiddenComponents the components left out of the tooltip
 */
public record TooltipDisplay(boolean splitLines, boolean hideTooltip, Set<DataComponent<?>> hiddenComponents) {
    public static final TooltipDisplay EMPTY = new TooltipDisplay(true, false, Set.of());

    public static final NetworkBuffer.Type<TooltipDisplay> NETWORK_TYPE = NetworkBufferTemplate.template(
            NetworkBuffer.BOOLEAN, TooltipDisplay::splitLines,
            NetworkBuffer.BOOLEAN, TooltipDisplay::hideTooltip,
            DataComponent.NETWORK_TYPE.set(Short.MAX_VALUE), TooltipDisplay::hiddenComponents,
            TooltipDisplay::new);
    public static final Codec<TooltipDisplay> CODEC = StructCodec.struct(
            "split_lines", Codec.BOOLEAN.optional(true), TooltipDisplay::splitLines,
            "hide_tooltip", Codec.BOOLEAN.optional(false), TooltipDisplay::hideTooltip,
            "hidden_components", DataComponent.CODEC.set(Short.MAX_VALUE).optional(Set.of()), TooltipDisplay::hiddenComponents,
            TooltipDisplay::new);

    public TooltipDisplay {
        hiddenComponents = Set.copyOf(hiddenComponents);
    }

    /**
     * Creates a tooltip display that wraps long lines.
     *
     * @deprecated use {@link #TooltipDisplay(boolean, boolean, Set)}
     */
    @Deprecated
    public TooltipDisplay(boolean hideTooltip, Set<DataComponent<?>> hiddenComponents) {
        this(true, hideTooltip, hiddenComponents);
    }

    /**
     * Returns a copy of this display with line wrapping turned on or off.
     *
     * @param split whether long tooltip lines wrap onto several lines
     * @return the new display
     */
    public TooltipDisplay withSplitLines(boolean split) {
        return new TooltipDisplay(split, hideTooltip, hiddenComponents);
    }

    public TooltipDisplay withHideTooltip(boolean hide) {
        return new TooltipDisplay(splitLines, hide, hiddenComponents);
    }

    public TooltipDisplay with(DataComponent<?> component) {
        if (!hiddenComponents.contains(component))
            return new TooltipDisplay(splitLines, hideTooltip, hiddenComponents);

        var newHiddenComponents = new HashSet<>(hiddenComponents);
        newHiddenComponents.remove(component);
        return new TooltipDisplay(splitLines, hideTooltip, newHiddenComponents);
    }

    public TooltipDisplay without(DataComponent<?> component) {
        if (hiddenComponents.contains(component))
            return new TooltipDisplay(splitLines, hideTooltip, hiddenComponents);

        var newHiddenComponents = new HashSet<>(hiddenComponents);
        newHiddenComponents.add(component);
        return new TooltipDisplay(splitLines, hideTooltip, newHiddenComponents);
    }
}
