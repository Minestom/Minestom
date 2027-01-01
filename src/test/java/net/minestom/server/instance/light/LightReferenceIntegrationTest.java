package net.minestom.server.instance.light;

import net.minestom.server.instance.Instance;
import net.minestom.server.instance.LightingChunk;
import net.minestom.server.instance.block.Block;
import net.minestom.server.instance.block.BlockFace;
import net.minestom.server.utils.Direction;
import net.minestom.testing.Env;
import net.minestom.testing.EnvTest;
import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.List;
import java.util.Random;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Compares the lighting engine against a naive flood fill of the whole world.
 */
@EnvTest
public class LightReferenceIntegrationTest {
    private static final int MIN = -32, MAX = 48; // 5x5 chunks
    private static final int SIZE = MAX - MIN;
    private static final int MIN_Y = -64, MAX_Y = 320, HEIGHT = MAX_Y - MIN_Y;
    private static final Block[] BLOCKS = {
            Block.STONE, Block.STONE, Block.STONE, Block.GLOWSTONE, Block.TORCH, Block.STONE_SLAB,
            Block.STONE_SLAB.withProperty("type", "top"), Block.OAK_STAIRS, Block.OAK_LEAVES,
            Block.WATER, Block.TINTED_GLASS, Block.WHITE_CARPET, Block.LAVA
    };

    @Test
    public void randomWorld(Env env) {
        for (long seed = 1; seed <= 3; seed++) randomWorld(env, seed);
    }

    private static void randomWorld(Env env, long seed) {
        var instance = createInstance(env);
        var random = new Random(seed);
        scatter(instance, random, 6000);
        LightingChunk.relight(instance, instance.getChunks());
        assertMatchesReference(instance, "full relight");
    }

    @Test
    public void lazyUpdates(Env env) {
        for (long seed = 1; seed <= 3; seed++) lazyUpdates(env, seed);
    }

    private static void lazyUpdates(Env env, long seed) {
        var instance = createInstance(env);
        var random = new Random(seed);
        scatter(instance, random, 3000);
        assertMatchesReference(instance, "first light");
        for (int i = 0; i < 4; i++) {
            scatter(instance, random, 5);
            // Dig and build above everything else, changing the height of columns
            int x = random.nextInt(MIN, MAX), z = random.nextInt(MIN, MAX);
            instance.setBlock(x, random.nextInt(130, 300), z, Block.STONE);
            assertMatchesReference(instance, "update " + i);
        }
    }

    @Test
    public void roofOverLitArea(Env env) {
        var instance = createInstance(env);
        assertMatchesReference(instance, "open");
        fill(instance, 200, Block.STONE);
        assertMatchesReference(instance, "roof");
        assertEquals(0, instance.getSkyLight(8, 88, 8));
        instance.setBlock(8, 200, 8, Block.AIR);
        assertMatchesReference(instance, "hole");
        assertEquals(15, instance.getSkyLight(8, 88, 8));
        instance.setBlock(8, 200, 8, Block.STONE);
        assertMatchesReference(instance, "closed hole");
    }

    @Test
    public void singleChunkRelight(Env env) {
        var instance = createInstance(env);
        // Light source in the west, its light must survive a relight of the chunk two to the east
        instance.setBlock(-1, 60, 8, Block.GLOWSTONE);
        instance.setBlock(17, 60, 8, Block.GLOWSTONE);
        LightingChunk.relight(instance, instance.getChunks());
        instance.setBlock(17, 60, 8, Block.AIR);
        LightingChunk.relight(instance, List.of(instance.getChunk(1, 0)));
        assertMatchesReference(instance, "single chunk");
    }

    @Test
    public void concurrentUpdates(Env env) {
        var instance = createInstance(env);
        fill(instance, 100, Block.STONE);
        assertMatchesReference(instance, "first light");
        // Keeps computing light while blocks are changing
        final AtomicBoolean done = new AtomicBoolean();
        final Runnable reader = () -> {
            final Random random = new Random();
            while (!done.get()) {
                final int x = random.nextInt(MIN, MAX), y = random.nextInt(41, 100), z = random.nextInt(MIN, MAX);
                instance.getBlockLight(x, y, z);
                instance.getSkyLight(x, y, z);
            }
        };
        final var readers = Stream.generate(() -> CompletableFuture.runAsync(reader)).limit(4).toList();
        try {
            final Random random = new Random(1);
            for (int i = 0; i < 3000; i++) {
                final int x = random.nextInt(0, 16), z = random.nextInt(0, 16);
                instance.setBlock(x, 60, z, Block.GLOWSTONE);
                instance.setBlock(x, 100, z, Block.AIR);
                instance.getBlockLight(x, 61, z);
                instance.getSkyLight(x, 61, z);
                instance.setBlock(x, 60, z, Block.AIR);
                instance.setBlock(x, 100, z, Block.STONE);
                // Closed and without any light source again
                for (int y = 46; y < 76; y += 3) {
                    for (int offset = -12; offset <= 12; offset += 3) {
                        assertEquals(0, instance.getBlockLight(x + offset, y, z), "block light left in update " + i);
                        assertEquals(0, instance.getSkyLight(x, y, z + offset), "sky light left in update " + i);
                    }
                }
            }
        } finally {
            done.set(true);
            readers.forEach(CompletableFuture::join);
        }
        assertMatchesReference(instance, "after all updates");
    }

    private static Instance createInstance(Env env) {
        var instance = env.createFlatInstance();
        instance.setChunkSupplier(LightingChunk::new);
        for (int x = MIN >> 4; x < MAX >> 4; x++) {
            for (int z = MIN >> 4; z < MAX >> 4; z++) instance.loadChunk(x, z).join();
        }
        return instance;
    }

    private static void fill(Instance instance, int y, Block block) {
        for (int x = MIN; x < MAX; x++) {
            for (int z = MIN; z < MAX; z++) instance.setBlock(x, y, z, block);
        }
    }

    private static void scatter(Instance instance, Random random, int count) {
        for (int i = 0; i < count; i++) {
            // Small plates, so that there is actual shade
            final Block block = random.nextInt(4) == 0 ? Block.AIR : BLOCKS[random.nextInt(BLOCKS.length)];
            final int x = random.nextInt(MIN, MAX - 3), y = random.nextInt(20, 120), z = random.nextInt(MIN, MAX - 3);
            for (int dx = 0; dx < 3; dx++) {
                for (int dz = 0; dz < 3; dz++) instance.setBlock(x + dx, y, z + dz, block);
            }
        }
    }

    private static void assertMatchesReference(Instance instance, String stage) {
        final Block[] blocks = new Block[SIZE * SIZE * HEIGHT];
        for (int i = 0; i < blocks.length; i++) {
            blocks[i] = instance.getBlock(x(i), y(i), z(i), Block.Getter.Condition.TYPE);
        }
        final byte[] block = new byte[blocks.length], sky = new byte[blocks.length];
        for (int i = 0; i < blocks.length; i++) block[i] = (byte) blocks[i].lightEmission();
        for (int x = MIN; x < MAX; x++) {
            for (int z = MIN; z < MAX; z++) {
                Block above = Block.AIR;
                for (int y = MAX_Y - 1; y >= MIN_Y; y--) {
                    final Block current = blocks[index(x, y, z)];
                    if (current.lightBlocked() != 0 || LightCompute.shapeOccludes(above, current, BlockFace.BOTTOM))
                        break;
                    sky[index(x, y, z)] = 15;
                    above = current;
                }
            }
        }
        flood(blocks, block);
        flood(blocks, sky);

        int wrong = 0;
        String first = "";
        for (int i = 0; i < blocks.length; i++) {
            final int x = x(i), y = y(i), z = z(i);
            final int actualBlock = instance.getBlockLight(x, y, z), actualSky = instance.getSkyLight(x, y, z);
            if (actualBlock == block[i] && actualSky == sky[i]) continue;
            if (wrong++ == 0) {
                first = "%d,%d,%d block %d (expected %d) sky %d (expected %d)"
                        .formatted(x, y, z, actualBlock, block[i], actualSky, sky[i]);
            }
        }
        assertEquals(0, wrong, stage + ": wrong light, first at " + first);
    }

    private static void flood(Block[] blocks, byte[] light) {
        final ArrayDeque<Integer> queue = new ArrayDeque<>();
        for (int i = 0; i < light.length; i++) if (light[i] > 1) queue.add(i);
        while (!queue.isEmpty()) {
            final int from = queue.poll();
            for (Direction direction : Direction.values()) {
                final int x = x(from) + direction.normalX(), y = y(from) + direction.normalY(), z = z(from) + direction.normalZ();
                if (x < MIN || x >= MAX || z < MIN || z >= MAX || y < MIN_Y || y >= MAX_Y) continue;
                final int to = index(x, y, z);
                final int level = light[from] - Math.max(1, blocks[to].lightBlocked());
                if (level <= light[to]) continue;
                if (LightCompute.shapeOccludes(blocks[from], blocks[to], BlockFace.fromDirection(direction))) continue;
                light[to] = (byte) level;
                queue.add(to);
            }
        }
    }

    private static int index(int x, int y, int z) {
        return ((y - MIN_Y) * SIZE + z - MIN) * SIZE + x - MIN;
    }

    private static int x(int index) {
        return index % SIZE + MIN;
    }

    private static int z(int index) {
        return index / SIZE % SIZE + MIN;
    }

    private static int y(int index) {
        return index / (SIZE * SIZE) + MIN_Y;
    }
}
