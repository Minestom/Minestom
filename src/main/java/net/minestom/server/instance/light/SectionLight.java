package net.minestom.server.instance.light;

import it.unimi.dsi.fastutil.shorts.ShortArrayFIFOQueue;
import net.minestom.server.instance.palette.Palette;
import org.jetbrains.annotations.Nullable;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static net.minestom.server.instance.light.LightCompute.CONTENT_FULLY_LIT;
import static net.minestom.server.instance.light.LightCompute.EMPTY_CONTENT;
import static net.minestom.server.instance.light.LightCompute.UNSET_CONTENT;

abstract sealed class SectionLight implements Light permits BlockLight, SkyLight {
    // Never modified once visible here, packets hold on to it
    private volatile byte[] content = EMPTY_CONTENT;
    // Result of the ongoing calculation. Levels only ever increase, so neighbors may read it at any time:
    // they are visited again if they missed something.
    private volatile byte @Nullable [] pending;

    private enum State {VALID, INVALID, CALCULATING}

    private final AtomicReference<State> state = new AtomicReference<>(State.VALID);
    private final AtomicBoolean needsSend = new AtomicBoolean(false);

    /**
     * Computes the light originating from this section.
     */
    abstract byte[] computeInternal(Palette blockPalette, int sectionY, int[] heightmap);

    @Override
    public final void calculateInternal(Palette blockPalette, int sectionY, int[] heightmap) {
        this.pending = computeInternal(blockPalette, sectionY, heightmap);
    }

    @Override
    public final int calculateExternal(Palette blockPalette, @Nullable Light[] neighbors, @Nullable Palette[] neighborPalettes) {
        // Changed again in the meantime, will be computed from scratch
        if (state.get() == State.INVALID) return 0;
        byte[] light = latest();
        if (light == CONTENT_FULLY_LIT) return 0;
        final ShortArrayFIFOQueue queue = LightCompute.buildExternalQueue(blockPalette, light, neighbors, neighborPalettes);
        if (queue.isEmpty()) return 0;
        if (pending == null || light == EMPTY_CONTENT) {
            light = light.clone();
            this.pending = light;
        }
        return LightCompute.propagate(blockPalette, light, queue);
    }

    @Override
    public final void publish() {
        final byte[] pending = this.pending;
        if (pending != null) {
            this.content = pending;
            this.pending = null;
            this.needsSend.set(true);
        }
        // Stays invalid if blocks changed during the calculation
        state.compareAndSet(State.CALCULATING, State.VALID);
    }

    final byte[] latest() {
        final byte[] pending = this.pending;
        return pending != null ? pending : content;
    }

    @Override
    public final void invalidate() {
        this.needsSend.set(true);
        state.set(State.INVALID);
    }

    @Override
    public final boolean requiresUpdate() {
        return state.get() != State.VALID;
    }

    @Override
    public final boolean startUpdate() {
        return state.compareAndSet(State.INVALID, State.CALCULATING);
    }

    @Override
    public final boolean requiresSend() {
        return needsSend.getAndSet(false);
    }

    @Override
    public final void set(byte[] copyArray) {
        this.content = LightCompute.lazyArray(copyArray);
        state.set(State.VALID);
        this.needsSend.set(true);
    }

    @Override
    public final byte[] array() {
        final byte[] content = this.content;
        return content == EMPTY_CONTENT ? UNSET_CONTENT : content;
    }

    @Override
    public final int getLevel(int x, int y, int z) {
        return LightCompute.getLight(content, x, y, z);
    }
}
