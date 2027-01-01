package net.minestom.server.instance.light;

import it.unimi.dsi.fastutil.shorts.ShortArrayFIFOQueue;
import net.minestom.server.instance.block.Block;
import net.minestom.server.instance.palette.Palette;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.Warmup;
import org.openjdk.jmh.infra.Blackhole;

import java.util.concurrent.TimeUnit;

@Warmup(iterations = 5, time = 1000, timeUnit = TimeUnit.MILLISECONDS)
@Measurement(iterations = 10, time = 1000, timeUnit = TimeUnit.MILLISECONDS)
@Fork(3)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@State(Scope.Benchmark)
public class LightComputeBenchmark {

    private Palette airPalette;
    private Palette stonePalette;
    private Palette glowstonePalette;
    private Palette mixedGlowstonePalette;
    private Palette mixedStonePalette;

    @Setup
    public void setup() {
        airPalette = Palette.blocks();
        airPalette.fill(Block.AIR.stateId());

        stonePalette = Palette.blocks();
        stonePalette.fill(Block.STONE.stateId());

        glowstonePalette = Palette.blocks();
        glowstonePalette.fill(Block.GLOWSTONE.stateId());

        mixedStonePalette = Palette.blocks();
        mixedStonePalette.fill(Block.STONE.stateId());
        for (int x = 0; x < 16; x += 2) {
            for (int y = 0; y < 16; y += 2) {
                for (int z = 0; z < 16; z += 2) {
                    mixedStonePalette.set(x, y, z, Block.AIR.stateId());
                }
            }
        }

        mixedGlowstonePalette = Palette.blocks();
        mixedGlowstonePalette.fill(Block.GLOWSTONE.stateId());
        for (int x = 0; x < 16; x += 2) {
            for (int y = 0; y < 16; y += 2) {
                for (int z = 0; z < 16; z += 2) {
                    mixedGlowstonePalette.set(x, y, z, Block.AIR.stateId());
                }
            }
        }
    }

    @Benchmark
    public void buildInternalQueue_air(Blackhole blackhole) {
        var queue = BlockLight.buildInternalQueue(airPalette);
        blackhole.consume(queue);
    }

    @Benchmark
    public void buildInternalQueue_stone(Blackhole blackhole) {
        var queue = BlockLight.buildInternalQueue(stonePalette);
        blackhole.consume(queue);
    }

    @Benchmark
    public void buildInternalQueue_glowstone(Blackhole blackhole) {
        var queue = BlockLight.buildInternalQueue(glowstonePalette);
        blackhole.consume(queue);
    }

    @Benchmark
    public void buildInternalQueue_mixedStone(Blackhole blackhole) {
        var queue = BlockLight.buildInternalQueue(mixedStonePalette);
        blackhole.consume(queue);
    }

    @Benchmark
    public void buildInternalQueue_mixedGlowStone(Blackhole blackhole) {
        var queue = BlockLight.buildInternalQueue(mixedGlowstonePalette);
        blackhole.consume(queue);
    }

    @Benchmark
    public void compute_air(Blackhole blackhole) {
        var queue = new ShortArrayFIFOQueue();
        queue.enqueue((short) ((8 | (8 << 4) | (8 << 8)) | (15 << 12)));
        blackhole.consume(LightCompute.compute(airPalette, queue));
    }
}
