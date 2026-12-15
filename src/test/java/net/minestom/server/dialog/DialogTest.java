package net.minestom.server.dialog;

import net.kyori.adventure.text.Component;
import net.minestom.server.registry.HolderSet;
import net.minestom.server.registry.RegistryKey;
import net.minestom.server.registry.TagKey;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class DialogTest {
    private static final DialogMetadata METADATA = new DialogMetadata(Component.text("title"), null,
            true, false, DialogAfterAction.CLOSE, List.of(), List.of());

    @Test
    void dialogListCopyKeepsTagReference() {
        final TagKey<Dialog> tag = TagKey.of("minecraft:pause_screen_additions");
        final Dialog.DialogList list = new Dialog.DialogList(METADATA, tag, null, 2, 150);
        assertEquals(tag, list.copyWithOperator(DialogTest::translate).dialogs());
    }

    @Test
    void dialogListCopyTranslatesDirectDialogsOnly() {
        final RegistryKey<Dialog> reference = RegistryKey.of("minestom:reference");
        final Dialog.Notice notice = new Dialog.Notice(METADATA, Dialog.Notice.DEFAULT_ACTION);
        final Dialog.DialogList list = new Dialog.DialogList(METADATA, HolderSet.direct(reference, notice), null, 2, 150);
        assertEquals(HolderSet.direct(reference, notice.copyWithOperator(DialogTest::translate)),
                list.copyWithOperator(DialogTest::translate).dialogs());
    }

    private static Component translate(Component component) {
        return Component.text("translated ").append(component);
    }
}
