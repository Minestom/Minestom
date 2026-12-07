package net.minestom.server.item.dispense;

import java.util.List;

record DispenseBehaviorImpl(List<Action> actions) implements DispenseBehavior {
    DispenseBehaviorImpl {
        actions = List.copyOf(actions);
    }
}
