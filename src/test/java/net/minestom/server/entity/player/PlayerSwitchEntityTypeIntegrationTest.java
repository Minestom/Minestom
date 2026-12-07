package net.minestom.server.entity.player;

import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.EntityType;
import net.minestom.server.entity.Player;
import net.minestom.server.entity.damage.DamageType;
import net.minestom.testing.Env;
import net.minestom.testing.EnvTest;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

@EnvTest
public class PlayerSwitchEntityTypeIntegrationTest {

    @Test
    public void damageAfterSwitchEntityType(Env env) {
        var instance = env.createFlatInstance();
        Player player = env.createPlayer(instance, new Pos(0, 42, 0));
        player.switchEntityType(EntityType.ZOMBIE);

        float health = player.getHealth();
        assertDoesNotThrow(() -> player.damage(DamageType.OUT_OF_WORLD, 1));
        assertEquals(health - 1, player.getHealth());
    }
}
