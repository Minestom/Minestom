package net.minestom.server.registry;

import net.kyori.adventure.key.Key;
import net.minestom.server.instance.block.banner.BannerPattern;
import net.minestom.server.utils.Either;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class HolderTest {

    @Test
    void testKeyHolder() {
        final RegistryKey<BannerPattern> declared = RegistryKey.of("minestom:declared");
        final BannerPattern pattern = BannerPattern.create(Key.key("minestom:declared"), "minestom.declared");
        final Registry<BannerPattern> registry = DynamicRegistry.fromMap(BuiltinRegistries.BANNER_PATTERN.key(),
                Map.entry(declared.key(), pattern));

        final Holder<BannerPattern> holder = declared;
        assertSame(pattern, holder.resolve(registry));
        assertSame(declared, holder.asKey());
        assertNull(holder.asValue());
        assertFalse(holder.isDirect());
        assertEquals(Either.left(declared), holder.unwrap());

        final Holder<BannerPattern> missing = RegistryKey.of("minestom:missing");
        assertNull(missing.resolve(registry));
    }

    @Test
    void testDirectHolder() {
        final BannerPattern pattern = BannerPattern.create(Key.key("minestom:inline"), "minestom.inline");
        final Registry<BannerPattern> registry = DynamicRegistry.fromMap(BuiltinRegistries.BANNER_PATTERN.key());

        final Holder<BannerPattern> holder = pattern;
        assertSame(pattern, holder.resolve(registry));
        assertNull(holder.asKey());
        assertSame(pattern, holder.asValue());
        assertTrue(holder.isDirect());
        assertEquals(Either.right(pattern), holder.unwrap());
    }

}
