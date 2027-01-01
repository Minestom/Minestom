package net.minestom.server.instance.light;

import net.minestom.server.MinecraftServer;
import net.minestom.server.instance.Instance;
import net.minestom.server.instance.InstanceContainer;
import net.minestom.server.instance.LightingChunk;
import net.minestom.server.instance.block.Block;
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

import java.util.Random;
import java.util.concurrent.TimeUnit;

/**
 * Lighting of a whole world, through the public API.
 */
@Warmup(iterations = 5, time = 1)
@Measurement(iterations = 5, time = 1)
@Fork(1)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.MICROSECONDS)
@State(Scope.Benchmark)
public class RelightBenchmark {
    private static final int RADIUS = 4;

    private Instance instance;
    private boolean toggle;

    @Setup
    public void setup() {
        MinecraftServer.init();
        InstanceContainer container = MinecraftServer.getInstanceManager().createInstanceContainer();
        container.setChunkSupplier(LightingChunk::new);
        container.setGenerator(unit -> {
            final var start = unit.absoluteStart();
            final Random random = new Random(start.blockX() * 31L + start.blockZ());
            for (int x = 0; x < 16; x++) {
                for (int z = 0; z < 16; z++) {
                    final int globalX = start.blockX() + x, globalZ = start.blockZ() + z;
                    final int height = 70 + (int) (8 * Math.sin(globalX / 9.0) + 8 * Math.cos(globalZ / 11.0));
                    for (int y = -64; y < height; y++) {
                        final double cave = Math.sin(globalX / 6.0) + Math.sin(y / 5.0) + Math.sin(globalZ / 7.0);
                        if (cave > 1.2) {
                            if (random.nextInt(200) == 0)
                                unit.modifier().setBlock(globalX, y, globalZ, Block.GLOWSTONE);
                            continue;
                        }
                        final Block block = random.nextInt(50) == 0 ? Block.STONE_SLAB : Block.STONE;
                        unit.modifier().setBlock(globalX, y, globalZ, block);
                    }
                    if (random.nextInt(8) == 0)
                        unit.modifier().setBlock(globalX, height + 5, globalZ, Block.OAK_LEAVES);
                }
            }
        });
        for (int x = -RADIUS; x < RADIUS; x++) {
            for (int z = -RADIUS; z < RADIUS; z++) {
                container.loadChunk(x, z).join();
            }
        }
        this.instance = container;
        LightingChunk.relight(instance, instance.getChunks());
    }

    @Benchmark
    public Object relightWorld() {
        return LightingChunk.relight(instance, instance.getChunks());
    }

    @Benchmark
    public int torchUpdate() {
        toggle = !toggle;
        instance.setBlock(8, 92, 8, toggle ? Block.TORCH : Block.AIR);
        return instance.getBlockLight(8, 91, 8) + instance.getSkyLight(8, 91, 8);
    }

    @Benchmark
    public int undergroundUpdate() {
        toggle = !toggle;
        instance.setBlock(8, 20, 8, toggle ? Block.GLOWSTONE : Block.STONE);
        return instance.getBlockLight(8, 21, 8) + instance.getSkyLight(8, 21, 8);
    }

    @Benchmark
    public int roofUpdate() {
        toggle = !toggle;
        instance.setBlock(8, 92, 8, toggle ? Block.STONE : Block.AIR);
        return instance.getBlockLight(8, 91, 8) + instance.getSkyLight(8, 91, 8);
    }
}
