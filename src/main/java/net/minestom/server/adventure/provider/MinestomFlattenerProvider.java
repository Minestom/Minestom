package net.minestom.server.adventure.provider;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TranslatableComponent;
import net.kyori.adventure.text.flattener.ComponentFlattener;
import net.minestom.server.adventure.MinestomAdventure;
import net.minestom.server.property.ServerProperties;

import java.util.List;

final class MinestomFlattenerProvider {
    static final ComponentFlattener INSTANCE;
    static {
        final ComponentFlattener.Builder builder = ComponentFlattener.basic().toBuilder();

        // handle server-side translations if needed
        builder.complexMapper(TranslatableComponent.class, (component, consumer) -> {
            if (ServerProperties.AUTOMATIC_COMPONENT_TRANSLATION.get()) {
                // We clear the children before translating.
                // The flattener handles children itself and expects us to only handle the raw component.
                final Component translated = MinestomAdventure.COMPONENT_TRANSLATOR.apply(component.children(List.of()), MinestomAdventure.getDefaultLocale());

                // In case the translated component is also a translatable component, we just leave the key to avoid infinite recursion
                if (translated instanceof TranslatableComponent translatable) {
                    consumer.accept(Component.text(translatable.key()));
                } else {
                    consumer.accept(translated);
                }
            }
        });

        INSTANCE = builder.build();
    }
}
