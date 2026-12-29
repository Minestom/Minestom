package net.minestom.server.entity;

import net.minestom.server.coordinate.Pos;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.network.packet.server.play.SetPassengersPacket;
import net.minestom.server.network.packet.server.play.SpawnEntityPacket;
import net.minestom.testing.Env;
import net.minestom.testing.EnvTest;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@EnvTest
public class PassengerIntegrationTest {

    @Test
    public void passenger(Env env) {
        var instance = env.createFlatInstance();
        var vehicle = new Entity(EntityType.ZOMBIE);
        var passenger = new Entity(EntityType.ZOMBIE);

        vehicle.setInstance(instance, new Pos(0, 40, 0)).join();
        passenger.setInstance(instance, new Pos(0, 40, 0)).join();

        assertEquals(0, vehicle.getPassengers().size());
        assertNull(passenger.getVehicle());

        vehicle.addPassenger(passenger);
        assertEquals(1, vehicle.getPassengers().size());
        assertEquals(vehicle, passenger.getVehicle());
    }

    @Test
    public void passengerTeleport(Env env) {
        var instance = env.createFlatInstance();
        var vehicle = new Entity(EntityType.ZOMBIE);
        var passenger = new Entity(EntityType.ZOMBIE);

        vehicle.setInstance(instance, new Pos(0, 40, 0)).join();
        passenger.setInstance(instance, new Pos(0, 40, 5000)).join();

        assertEquals(0, vehicle.getPassengers().size());
        assertNull(passenger.getVehicle());

        vehicle.addPassenger(passenger);
        assertEquals(1, vehicle.getPassengers().size());
        assertEquals(vehicle, passenger.getVehicle());

        assertTrue(passenger.getDistance(vehicle) < 3);
    }

    @Test
    public void passengerPacketOrder(Env env) {
        var instance = env.createFlatInstance();
        var vehicle = new Entity(EntityType.ZOMBIE);
        vehicle.setInstance(instance, new Pos(0, 40, 0)).join();
        // Add 3 passengers to vehicle to test Entity#updateNewViewer recursion
        var passenger1 = new Entity(EntityType.ZOMBIE);
        var passenger2 = new Entity(EntityType.ZOMBIE);
        var passenger3 = new Entity(EntityType.ZOMBIE);
        vehicle.addPassenger(passenger1);
        passenger1.addPassenger(passenger2);
        passenger2.addPassenger(passenger3);

        var connection = env.createConnection();
        var spawnTracker = connection.trackIncoming(SpawnEntityPacket.class);
        var passengerTracker = connection.trackIncoming(SetPassengersPacket.class);

        connection.connect(instance, new Pos(0, 40, 0));

        int startingId = passenger3.getEntityId();
        passengerTracker.assertCount(3);
        var passengerPackets = passengerTracker.collect();
        for (int i = 0; i < passengerPackets.size(); i++) {
            // Passenger packet order will be sent backwards down the chain of passenger vehicles
            assertEquals(startingId - i, passengerPackets.get(i).passengersId().getFirst());
        }

        // Ensure spawn packets are never sent more than once per entity
        startingId = vehicle.getEntityId();
        spawnTracker.assertCount(4);
        var spawnPackets = spawnTracker.collect();
        for (int i = 0; i < spawnPackets.size(); i++) {
            // If the passenger spawn packets are sent in order we know that
            // Entity#updateNewViewer ran as it should
            assertEquals(startingId + i, spawnPackets.get(i).entityId());
        }
    }

    @Test
    public void passengerShownAgainOnVisibleVehicle(Env env) {
        var instance = env.createFlatInstance();
        var horse = new Entity(EntityType.HORSE);
        var rider = new Entity(EntityType.ZOMBIE);
        horse.setInstance(instance, new Pos(0, 40, 0)).join();
        horse.addPassenger(rider);

        var connection = env.createConnection();
        var player = connection.connect(instance, new Pos(0, 40, 0));
        rider.setAutoViewable(false);
        assertTrue(horse.isViewer(player));
        assertFalse(rider.isViewer(player));

        var spawns = connection.trackIncoming(SpawnEntityPacket.class);
        var mounts = connection.trackIncoming(SetPassengersPacket.class);
        rider.setAutoViewable(true);

        spawns.assertSingle(packet -> assertEquals(rider.getEntityId(), packet.entityId()));
        mounts.assertSingle(packet -> {
            assertEquals(horse.getEntityId(), packet.vehicleEntityId());
            assertEquals(List.of(rider.getEntityId()), packet.passengersId());
        });
    }

    @Test
    public void passengerSeenBeforeVehicle(Env env) {
        var instance = env.createFlatInstance();
        var horse = new Entity(EntityType.HORSE);
        var rider = new Entity(EntityType.ZOMBIE);
        horse.setInstance(instance, new Pos(0, 40, 0)).join();
        horse.addPassenger(rider);
        horse.updateViewableRule(_ -> false);

        var connection = env.createConnection();
        var passengerTracker = connection.trackIncoming(SetPassengersPacket.class);
        var player = connection.connect(instance, new Pos(0, 40, 0));
        assertTrue(rider.isViewer(player));
        assertFalse(horse.isViewer(player));

        horse.updateViewableRule(null);
        assertTrue(horse.isViewer(player));
        passengerTracker.assertSingle(packet -> {
            assertEquals(horse.getEntityId(), packet.vehicleEntityId());
            assertEquals(List.of(rider.getEntityId()), packet.passengersId());
        });
    }

    @Test
    public void passengersOnCamelsAtDifferentHeights(Env env) {
        var instance = env.createFlatInstance();
        var camel1 = new Entity(EntityType.CAMEL);
        var camel2 = new Entity(EntityType.CAMEL);
        var rider1 = new Entity(EntityType.ZOMBIE);
        var rider2 = new Entity(EntityType.ZOMBIE);

        camel1.setInstance(instance, new Pos(0, 42, 0)).join();
        camel2.setInstance(instance, new Pos(0, 42, 0)).join();

        camel2.setPose(EntityPose.SITTING);
        camel1.addPassenger(rider1);
        camel2.addPassenger(rider2);

        assertNotEquals(rider2.getPosition().y(), rider1.getPosition().y());
    }

    @Test
    public void passengerOffsetProcessedCorrectly(Env env) {
        var instance = env.createFlatInstance();
        var vehicle = new Entity(EntityType.ZOMBIE);
        var passenger = new Entity(EntityType.SKELETON);

        vehicle.setInstance(instance, new Pos(0, 42, 0, 0, 0)).join();
        vehicle.addPassenger(passenger);

        // Default case

        List<Vec> passengerAttachments = vehicle.getEntityType().entityAttachments("PASSENGER");
        List<Vec> vehicleAttachments = passenger.getEntityType().entityAttachments("VEHICLE");
        assertNotNull(passengerAttachments);
        assertNotNull(vehicleAttachments);

        Vec passengerAttachment = passengerAttachments.getFirst();
        Vec vehicleAttachment = vehicleAttachments.getFirst();
        Pos assumedPosition = vehicle.getPosition().add(passengerAttachment).sub(vehicleAttachment);
        assertEquals(passenger.getPosition(), assumedPosition);
    }
}
