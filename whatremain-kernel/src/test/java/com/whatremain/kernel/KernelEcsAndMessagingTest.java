package com.whatremain.kernel;

import com.whatremain.kernel.asset.AssetId;
import com.whatremain.kernel.asset.Definition;
import com.whatremain.kernel.asset.DefinitionRegistry;
import com.whatremain.kernel.command.CommandQueue;
import com.whatremain.kernel.command.GameCommand;
import com.whatremain.kernel.ecs.Component;
import com.whatremain.kernel.ecs.EntityId;
import com.whatremain.kernel.ecs.EntityWorld;
import com.whatremain.kernel.event.EventBus;
import com.whatremain.kernel.event.GameEvent;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class KernelEcsAndMessagingTest {

    record PositionComp(int x, int y) implements Component {
    }

    record VelocityComp(int dx, int dy) implements Component {
    }

    record TagComp(String tag) implements Component {
    }

    record SampleCommand(String action) implements GameCommand {
    }

    record SampleEvent(String message) implements GameEvent {
    }

    record DummyDef(String id, int power) implements Definition<String> {
    }

    @Test
    public void entityWorldSupportsLifecycleAndMultiComponentQueries() {
        EntityWorld world = new EntityWorld();
        EntityId e1 = world.createEntity();
        EntityId e2 = world.createEntity();
        EntityId e3 = world.createEntity();

        world.addComponent(e1, new PositionComp(1, 2));
        world.addComponent(e1, new VelocityComp(1, 0));

        world.addComponent(e2, new PositionComp(5, 5));

        world.addComponent(e3, new PositionComp(9, 9));
        world.addComponent(e3, new VelocityComp(0, -1));
        world.addComponent(e3, new TagComp("boss"));

        assertEquals(3, world.entityCount());
        assertEquals(List.of(e1, e2, e3), world.entitiesWith(PositionComp.class));
        assertEquals(List.of(e1, e3), world.entitiesWith(PositionComp.class, VelocityComp.class));
        assertEquals(List.of(e3), world.entitiesWith(PositionComp.class, VelocityComp.class, TagComp.class));

        assertTrue(world.destroyEntity(e1));
        assertFalse(world.exists(e1));
        assertTrue(world.getComponent(e1, PositionComp.class).isEmpty());
        assertEquals(List.of(e3), world.entitiesWith(PositionComp.class, VelocityComp.class));
    }

    @Test
    public void commandQueueProcessesInFifoOrder() {
        CommandQueue queue = new CommandQueue();
        List<String> executed = new ArrayList<>();
        queue.registerHandler(SampleCommand.class, cmd -> executed.add(cmd.action()));

        queue.enqueue(new SampleCommand("first"));
        queue.enqueue(new SampleCommand("second"));
        queue.enqueue(new SampleCommand("third"));

        assertEquals(3, queue.size());
        assertEquals(3, queue.processAll());
        assertTrue(queue.isEmpty());
        assertEquals(List.of("first", "second", "third"), executed);
    }

    @Test
    public void eventBusNotifiesSubscribersAndDrainsOutboundBuffer() {
        EventBus bus = new EventBus(2);
        List<String> exactReceived = new ArrayList<>();
        List<GameEvent> wildcardReceived = new ArrayList<>();

        bus.subscribe(SampleEvent.class, e -> exactReceived.add(e.message()));
        bus.subscribe(GameEvent.class, wildcardReceived::add);

        bus.publish(new SampleEvent("e1"));
        bus.publish(new SampleEvent("e2"));
        bus.publish(new SampleEvent("e3")); // exceeds maxOutbound=2, oldest evicted in outbound buffer

        assertEquals(List.of("e1", "e2", "e3"), exactReceived);
        assertEquals(3, wildcardReceived.size());

        List<GameEvent> drained = bus.drainOutbound();
        assertEquals(2, drained.size());
        assertEquals("e2", ((SampleEvent) drained.get(0)).message());
        assertEquals("e3", ((SampleEvent) drained.get(1)).message());
        assertTrue(bus.drainOutbound().isEmpty());
    }

    @Test
    public void assetIdAndDefinitionRegistryEnforceInvariants() {
        AssetId asset = AssetId.of("terrain:scorched_earth");
        assertEquals("terrain", asset.namespace());
        assertEquals("scorched_earth", asset.key());
        assertEquals("terrain:scorched_earth", asset.fullId());
        assertThrows(IllegalArgumentException.class, () -> AssetId.of("invalid_without_colon"));

        DefinitionRegistry<String, DummyDef> registry = new DefinitionRegistry<>("dummies");
        registry.register(new DummyDef("alpha", 10));
        assertEquals(10, registry.getOrThrow("alpha").power());
        assertThrows(IllegalStateException.class, () -> registry.register(new DummyDef("alpha", 20)));
    }
}
