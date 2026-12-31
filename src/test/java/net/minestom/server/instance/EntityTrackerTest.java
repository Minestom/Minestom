package net.minestom.server.instance;

import net.minestom.server.coordinate.Vec;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.EntityType;
import net.minestom.server.entity.ExperienceOrb;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

public class EntityTrackerTest {
    @Test
    public void register() {
        var ent1 = new Entity(EntityType.ZOMBIE);
        var updater = new EntityTracker.Update<>() {
            @Override
            public void add(Entity entity) {
                assertNotSame(ent1, entity);
                fail("No other entity should be registered yet");
            }

            @Override
            public void remove(Entity entity) {
                assertNotSame(ent1, entity);
                fail("No other entity should be registered yet");
            }
        };
        EntityTracker tracker = EntityTracker.newTracker();
        var chunkEntities = tracker.chunkEntities(Vec.ZERO, EntityTracker.Target.ENTITIES);
        assertTrue(chunkEntities.isEmpty());

        tracker.register(ent1, Vec.ZERO, EntityTracker.Target.ENTITIES, updater);
        assertEquals(1, chunkEntities.size());

        tracker.unregister(ent1, EntityTracker.Target.ENTITIES, updater);
        assertEquals(0, chunkEntities.size());
    }

    @Test
    public void move() {
        var ent1 = new Entity(EntityType.ZOMBIE);
        var updater = new EntityTracker.Update<>() {
            @Override
            public void add(Entity entity) {
                fail("No other entity should be registered yet");
            }

            @Override
            public void remove(Entity entity) {
                fail("No other entity should be registered yet");
            }
        };

        EntityTracker tracker = EntityTracker.newTracker();

        tracker.register(ent1, Vec.ZERO, EntityTracker.Target.ENTITIES, updater);
        assertEquals(1, tracker.chunkEntities(Vec.ZERO, EntityTracker.Target.ENTITIES).size());

        tracker.move(ent1, new Vec(32, 0, 32), EntityTracker.Target.ENTITIES, updater);
        assertEquals(0, tracker.chunkEntities(Vec.ZERO, EntityTracker.Target.ENTITIES).size());
        assertEquals(1, tracker.chunkEntities(new Vec(32, 0, 32), EntityTracker.Target.ENTITIES).size());
    }

    @Test
    public void tracking() {
        var ent1 = new Entity(EntityType.ZOMBIE);
        var ent2 = new Entity(EntityType.ZOMBIE);

        EntityTracker tracker = EntityTracker.newTracker();
        tracker.register(ent1, Vec.ZERO, EntityTracker.Target.ENTITIES, new EntityTracker.Update<>() {
            @Override
            public void add(Entity entity) {
                fail("No other entity should be registered yet");
            }

            @Override
            public void remove(Entity entity) {
                fail("No other entity should be registered yet");
            }
        });

        tracker.register(ent2, Vec.ZERO, EntityTracker.Target.ENTITIES, new EntityTracker.Update<>() {
            @Override
            public void add(Entity entity) {
                assertNotSame(ent2, entity);
                assertSame(ent1, entity);
            }

            @Override
            public void remove(Entity entity) {
                fail("No other entity should be removed yet");
            }
        });

        tracker.move(ent1, new Vec(Integer.MAX_VALUE, 0, 0), EntityTracker.Target.ENTITIES, new EntityTracker.Update<>() {
            @Override
            public void add(Entity entity) {
                assertNotSame(ent1, entity);
                fail("No other entity should be added");
            }

            @Override
            public void remove(Entity entity) {
                assertNotSame(ent1, entity);
                assertSame(ent2, entity);
            }
        });

        tracker.move(ent1, Vec.ZERO, EntityTracker.Target.ENTITIES, new EntityTracker.Update<>() {
            @Override
            public void add(Entity entity) {
                assertNotSame(ent1, entity);
                assertSame(ent2, entity);
            }

            @Override
            public void remove(Entity entity) {
                fail("no entity to remove");
            }
        });
    }

    @Test
    public void nearby() {
        var ent1 = new Entity(EntityType.ZOMBIE);
        var ent2 = new Entity(EntityType.ZOMBIE);
        var ent3 = new Entity(EntityType.ZOMBIE);
        var updater = new EntityTracker.Update<>() {
            @Override
            public void add(Entity entity) {
                // Empty
            }

            @Override
            public void remove(Entity entity) {
                // Empty
            }
        };

        EntityTracker tracker = EntityTracker.newTracker();
        tracker.register(ent2, new Vec(5, 0, 0), EntityTracker.Target.ENTITIES, updater);
        tracker.register(ent3, new Vec(50, 0, 0), EntityTracker.Target.ENTITIES, updater);

        tracker.nearbyEntities(Vec.ZERO, 4, EntityTracker.Target.ENTITIES, _ -> fail("No entity should be nearby"));

        tracker.register(ent1, Vec.ZERO, EntityTracker.Target.ENTITIES, updater);

        Set<Entity> entities = new HashSet<>();

        entities.add(ent1);
        tracker.nearbyEntities(Vec.ZERO, 4, EntityTracker.Target.ENTITIES, entity -> assertTrue(entities.remove(entity)));
        assertEquals(0, entities.size());

        entities.add(ent1);
        tracker.nearbyEntities(Vec.ZERO, 4.99, EntityTracker.Target.ENTITIES, entity -> assertTrue(entities.remove(entity)));
        assertEquals(0, entities.size());

        entities.add(ent1);
        entities.add(ent2);
        tracker.nearbyEntities(Vec.ZERO, 5, EntityTracker.Target.ENTITIES, entity -> assertTrue(entities.remove(entity)));
        assertEquals(0, entities.size());

        entities.add(ent1);
        entities.add(ent2);
        entities.add(ent3);
        tracker.nearbyEntities(Vec.ZERO, 50, EntityTracker.Target.ENTITIES, entity -> assertTrue(entities.remove(entity)));
        assertEquals(0, entities.size());

        // Chunk border
        tracker.move(ent1, new Vec(16, 0, 0), EntityTracker.Target.ENTITIES, updater);
        entities.add(ent1);
        tracker.nearbyEntities(new Vec(15, 0, 0), 2, EntityTracker.Target.ENTITIES, entity -> assertTrue(entities.remove(entity)));
        assertEquals(0, entities.size());
    }

    @Test
    public void nearbySingleChunk() {
        var ent1 = new Entity(EntityType.ZOMBIE);
        var ent2 = new Entity(EntityType.ZOMBIE);
        var ent3 = new Entity(EntityType.ZOMBIE);
        var updater = new EntityTracker.Update<>() {
            @Override
            public void add(Entity entity) {
                // Empty
            }

            @Override
            public void remove(Entity entity) {
                // Empty
            }
        };

        EntityTracker tracker = EntityTracker.newTracker();
        tracker.register(ent1, new Vec(5, 0, 5), EntityTracker.Target.ENTITIES, updater);
        tracker.register(ent2, new Vec(8, 0, 8), EntityTracker.Target.ENTITIES, updater);
        tracker.register(ent3, new Vec(17, 0, 17), EntityTracker.Target.ENTITIES, updater);

        Set<Entity> entities = new HashSet<>();

        entities.add(ent1);
        entities.add(ent2);
        tracker.nearbyEntities(Vec.ZERO, 16, EntityTracker.Target.ENTITIES, entities::add);
        assertEquals(Set.of(ent1, ent2), entities);
        entities.clear();

        entities.add(ent1);
        entities.add(ent2);
        tracker.nearbyEntities(new Vec(8, 0, 8), 5, EntityTracker.Target.ENTITIES, entity -> assertTrue(entities.remove(entity)));
        assertEquals(0, entities.size());

        entities.add(ent2);
        tracker.nearbyEntities(new Vec(8, 0, 8), 1, EntityTracker.Target.ENTITIES, entity -> assertTrue(entities.remove(entity)));
        assertEquals(0, entities.size());
    }

    @Test
    public void collectionView() {
        var ent1 = new Entity(EntityType.ZOMBIE);
        var updater = new EntityTracker.Update<>() {
            @Override
            public void add(Entity entity) {
                assertNotSame(ent1, entity);
                fail("No other entity should be registered yet");
            }

            @Override
            public void remove(Entity entity) {
                assertNotSame(ent1, entity);
                fail("No other entity should be registered yet");
            }
        };

        EntityTracker tracker = EntityTracker.newTracker();
        var entities = tracker.entities();
        var chunkEntities = tracker.chunkEntities(Vec.ZERO, EntityTracker.Target.ENTITIES);

        assertTrue(entities.isEmpty());
        assertTrue(chunkEntities.isEmpty());
        tracker.register(ent1, Vec.ZERO, EntityTracker.Target.ENTITIES, updater);
        assertEquals(1, entities.size());
        assertEquals(1, chunkEntities.size());

        assertThrows(Exception.class, () -> entities.add(new Entity(EntityType.ZOMBIE)));
        assertThrows(Exception.class, () -> chunkEntities.add(new Entity(EntityType.ZOMBIE)));
    }

    @Test
    public void nearbyEntitiesMatchesBruteForce() {
        var tracker = EntityTracker.newTracker();
        Map<ExperienceOrb, Vec> orbs = new HashMap<>();
        for (int x = -160; x < 160; x += 20) {
            for (int z = -160; z < 160; z += 23) {
                var position = new Vec(x, 0, z);
                var orb = new ExperienceOrb((short) 1);
                tracker.register(orb, position, EntityTracker.Target.ENTITIES, null);
                tracker.register(new Entity(EntityType.ZOMBIE), position, EntityTracker.Target.ENTITIES, null);
                orbs.put(orb, position);
            }
        }

        var point = new Vec(3, 0, -9);
        // The last range covers enough chunks to scan the target set instead
        for (double range : new double[]{10, 40, 100, 200}) {
            Set<ExperienceOrb> expected = new HashSet<>();
            orbs.forEach((orb, position) -> {
                if (point.distanceSquared(position) <= range * range) expected.add(orb);
            });
            Set<ExperienceOrb> found = new HashSet<>();
            tracker.nearbyEntities(point, range, EntityTracker.Target.EXPERIENCE_ORBS, orb -> assertTrue(found.add(orb)));
            assertEquals(expected, found, "range " + range);
        }
    }
}
