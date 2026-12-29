package net.minestom.server.utils;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.ComponentLike;
import net.kyori.adventure.text.TranslatableComponent;
import net.kyori.adventure.text.serializer.ansi.ANSIComponentSerializer;
import net.kyori.adventure.translation.GlobalTranslator;
import net.kyori.adventure.translation.Translator;
import net.minestom.server.adventure.MinestomAdventure;
import net.minestom.server.component.DataComponents;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import net.minestom.server.network.packet.server.play.SetSlotPacket;
import net.minestom.server.network.packet.server.play.SystemChatPacket;
import net.minestom.server.network.packet.server.play.UpdateScorePacket;
import net.minestom.server.property.ServerProperties;
import net.minestom.server.scoreboard.Sidebar;
import net.minestom.testing.Env;
import net.minestom.testing.EnvTest;
import org.jetbrains.annotations.NotNullByDefault;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.text.MessageFormat;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

@EnvTest //TODO(server-properties) Remove assumptions
@NotNullByDefault
public class TranslationIntegrationTest {

    private static final Translator TRANSLATOR1 = new Translator() {
        @Override
        public Key name() {
            return Key.key("test.reg1");
        }

        @Override
        public @Nullable MessageFormat translate(String key, Locale locale) {
            if (!"test.key".equals(key)) return null;
            return new MessageFormat("This is a test message", MinestomAdventure.getDefaultLocale());
        }
    };
    private static final Translator TRANSLATOR2 = new Translator() {
        @Override
        public Key name() {
            return Key.key("test.reg2");
        }

        @Override
        public boolean canTranslate(String key, Locale locale) {
            return "test.complex".equals(key);
        }

        @Override
        public @Nullable Component translate(TranslatableComponent component, Locale locale) {
            if (!component.key().equals("test.complex")) return null;
            if (component.arguments().size() != 1) return null;

            // We are translating components with exactly 1 argument
            var argumentValue = component.arguments().getFirst().value();
            if (!(argumentValue instanceof ComponentLike argumentComponentLike)) return null;

            final Component myNewComponent = Component.text("Complex ").append(argumentComponentLike); // get your component here
            return myNewComponent
                    .append(component.children()) // ensure it has the original components children as well
                    .applyFallbackStyle(component.style()); // apply a "fallback" style
        }

        @Override
        public @Nullable MessageFormat translate(String key, Locale locale) {
            if (!"test.key".equals(key)) return null;
            return new MessageFormat("This is a test message", MinestomAdventure.getDefaultLocale());
        }
    };

    static boolean oldTranslation;

    @BeforeAll
    static void translatorAdd() {
        oldTranslation = ServerProperties.AUTOMATIC_COMPONENT_TRANSLATION.get();
        ServerProperties.AUTOMATIC_COMPONENT_TRANSLATION.set(true);
        GlobalTranslator.translator().addSource(TRANSLATOR1);
        GlobalTranslator.translator().addSource(TRANSLATOR2);
    }

    @AfterAll
    static void translatorRemove() {
        GlobalTranslator.translator().removeSource(TRANSLATOR1);
        GlobalTranslator.translator().removeSource(TRANSLATOR2);
        ServerProperties.AUTOMATIC_COMPONENT_TRANSLATION.set(oldTranslation);
    }

    @Test
    void testArgumentsAndChildren() {
        Assumptions.assumeTrue(ServerProperties.AUTOMATIC_COMPONENT_TRANSLATION.get());

        final var suffix = Component.text(" some suffix");

        final var baseMessage = Component.translatable("test.complex").arguments(Component.text("argumentValue"));
        final var message = baseMessage.append(suffix);

        final var message2 = Component.empty().append(baseMessage, suffix);

        final var serializer = ANSIComponentSerializer.ansi();
        assertEquals("Complex argumentValue some suffix", serializer.serialize(message2));
        assertEquals("Complex argumentValue some suffix", serializer.serialize(message));
    }

    @Test
    public void testTranslationEnabled(final Env env) {
        Assumptions.assumeTrue(ServerProperties.AUTOMATIC_COMPONENT_TRANSLATION.get());
        final var instance = env.createFlatInstance();
        final var connection = env.createConnection();
        final var player = connection.connect(instance, new Pos(0, 40, 0));
        final var collector = connection.trackIncoming(SystemChatPacket.class);

        final var message = Component.translatable("test.key");
        final var packet = new SystemChatPacket(message, false);
        PacketSendingUtils.sendGroupedPacket(List.of(player), packet);

        // the message should not be changed if translations are enabled.
        // the translation of the message itself will be proceeded in PlayerConnectionImpl class
        collector.assertSingle(received -> assertNotEquals(message, received.message()));
    }

    @Test
    public void testTranslationDisabled(final Env env) {
        ServerProperties.AUTOMATIC_COMPONENT_TRANSLATION.set(false);
        Assumptions.assumeFalse(ServerProperties.AUTOMATIC_COMPONENT_TRANSLATION.get());
        final var instance = env.createFlatInstance();
        final var connection = env.createConnection();
        final var player = connection.connect(instance, new Pos(0, 40, 0));
        final var collector = connection.trackIncoming(SystemChatPacket.class);

        final var message = Component.translatable("test.key");
        final var packet = new SystemChatPacket(message, false);
        PacketSendingUtils.sendGroupedPacket(List.of(player), packet);

        collector.assertSingle(received -> assertEquals(message, received.message()));
        ServerProperties.AUTOMATIC_COMPONENT_TRANSLATION.set(true);
    }

    @Test
    public void testItemStackTranslation(final Env env) {
        Assumptions.assumeTrue(ServerProperties.AUTOMATIC_COMPONENT_TRANSLATION.get());
        final var instance = env.createFlatInstance();
        final var connection = env.createConnection();
        final var player = connection.connect(instance, new Pos(0, 40, 0));
        final var collector = connection.trackIncoming(SetSlotPacket.class);

        final var message = Component.translatable("test.key");
        final var itemStack = ItemStack.of(Material.STONE)
                .with(DataComponents.ITEM_NAME, message)
                .with(DataComponents.CUSTOM_NAME, message);
        final var packet = new SetSlotPacket((byte) 0x01, 1, (short) 1, itemStack);
        PacketSendingUtils.sendGroupedPacket(List.of(player), packet);

        collector.assertSingle(received -> {
            assertNotEquals(message, received.itemStack().get(DataComponents.ITEM_NAME));
            assertNotEquals(message, received.itemStack().get(DataComponents.CUSTOM_NAME));
        });
    }

    @Test
    public void testUpdateScorePacketTranslations(final Env env) {
        Assumptions.assumeTrue(ServerProperties.AUTOMATIC_COMPONENT_TRANSLATION.get());
        final var instance = env.createFlatInstance();
        final var connection = env.createConnection();
        final var player = connection.connect(instance, new Pos(0, 40, 0));
        final var collector = connection.trackIncoming(UpdateScorePacket.class);

        final var message = Component.translatable("test.key");
        final var numberFormat = Sidebar.NumberFormat.fixed(message);
        final var packet = new UpdateScorePacket(
                "",
                "",
                0,
                message,
                numberFormat
        );
        PacketSendingUtils.sendGroupedPacket(List.of(player), packet);

        collector.assertSingle(received -> {
            assertNotEquals(message, received.displayName());
            assertNotEquals(message, Objects.requireNonNull(received.numberFormat()).content());
        });

    }
}
