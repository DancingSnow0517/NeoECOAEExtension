package cn.dancingsnow.neoecoae.multiblock.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import appeng.api.networking.IGridConnection;
import appeng.api.networking.IGridNode;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

final class MultiblockGridLinksTest {

    private static final class FakeNodeState {
        final String name;
        final List<IGridConnection> connections = new ArrayList<>();
        final IGridNode proxy;

        FakeNodeState(String name) {
            this.name = name;
            this.proxy = (IGridNode) Proxy.newProxyInstance(
                IGridNode.class.getClassLoader(),
                new Class<?>[] {IGridNode.class},
                (obj, method, args) -> switch (method.getName()) {
                    case "getConnections" -> List.copyOf(connections);
                    case "equals" -> obj == args[0];
                    case "hashCode" -> System.identityHashCode(obj);
                    case "toString" -> "FakeNode(" + name + ")";
                    default -> throw new UnsupportedOperationException(method.getName());
                }
            );
        }

        boolean isConnectedTo(FakeNodeState other) {
            for (IGridConnection conn : connections) {
                if (conn.getOtherSide(proxy) == other.proxy) {
                    return true;
                }
            }
            return false;
        }
    }

    private static IGridConnection connect(
        FakeNodeState a,
        FakeNodeState b,
        boolean inWorld,
        AtomicInteger destroyCounter
    ) {
        final IGridConnection[] holder = new IGridConnection[1];
        IGridConnection conn = (IGridConnection) Proxy.newProxyInstance(
            IGridConnection.class.getClassLoader(),
            new Class<?>[] {IGridConnection.class},
            (obj, method, args) -> switch (method.getName()) {
                case "a" -> a.proxy;
                case "b" -> b.proxy;
                case "getOtherSide" -> args[0] == a.proxy ? b.proxy : a.proxy;
                case "isInWorld" -> inWorld;
                case "destroy" -> {
                    a.connections.remove(holder[0]);
                    b.connections.remove(holder[0]);
                    destroyCounter.incrementAndGet();
                    yield null;
                }
                case "equals" -> obj == args[0];
                case "hashCode" -> System.identityHashCode(obj);
                case "toString" -> "FakeConn(" + a.name + "<->" + b.name + ", inWorld=" + inWorld + ")";
                default -> throw new UnsupportedOperationException(method.getName());
            }
        );
        holder[0] = conn;
        a.connections.add(conn);
        b.connections.add(conn);
        return conn;
    }

    private static Set<IGridNode> nodeSet(FakeNodeState... states) {
        Set<IGridNode> set = Collections.newSetFromMap(new IdentityHashMap<>());
        for (FakeNodeState s : states) {
            set.add(s.proxy);
        }
        return set;
    }

    @Test
    void hostBreakAndReplaceReconnectsToExistingInterfaceWithoutDisturbingExternalCable() {
        FakeNodeState externalCable = new FakeNodeState("cable");
        FakeNodeState iface = new FakeNodeState("interface");
        FakeNodeState drive = new FakeNodeState("drive");
        FakeNodeState hostOld = new FakeNodeState("host-old");
        FakeNodeState hostNew = new FakeNodeState("host-new");

        IdentityHashMap<IGridNode, FakeNodeState> lookup = new IdentityHashMap<>();
        lookup.put(externalCable.proxy, externalCable);
        lookup.put(iface.proxy, iface);
        lookup.put(drive.proxy, drive);
        lookup.put(hostOld.proxy, hostOld);
        lookup.put(hostNew.proxy, hostNew);

        AtomicInteger destroys = new AtomicInteger();
        // Interface is connected to external ME cable in-world.
        connect(externalCable, iface, true, destroys);

        // Initial formation links old host to interface & drive.
        assertTrue(MultiblockGridLinks.syncInternalLinks(
            hostOld.proxy,
            nodeSet(iface, drive),
            (a, b) -> connect(lookup.get(a), lookup.get(b), false, destroys)
        ));
        assertTrue(hostOld.isConnectedTo(iface));
        assertTrue(hostOld.isConnectedTo(drive));
        assertTrue(iface.isConnectedTo(externalCable));

        // Break old host: clears only its internal connections; interface stays on external cable.
        MultiblockGridLinks.clearInternalLinks(hostOld.proxy);
        assertFalse(hostOld.isConnectedTo(iface));
        assertFalse(hostOld.isConnectedTo(drive));
        assertTrue(iface.isConnectedTo(externalCable));
        assertEquals(2, destroys.get());

        // New host placed: before onReady(), hostNode is null -> safe no-op.
        assertFalse(MultiblockGridLinks.syncInternalLinks(
            null,
            nodeSet(iface, drive),
            (a, b) -> connect(lookup.get(a), lookup.get(b), false, destroys)
        ));
        assertFalse(hostNew.isConnectedTo(iface));

        // Next tick onReady(): hostNode is now ready -> syncInternalLinks reconnects to interface & drive.
        assertTrue(MultiblockGridLinks.syncInternalLinks(
            hostNew.proxy,
            nodeSet(iface, drive),
            (a, b) -> connect(lookup.get(a), lookup.get(b), false, destroys)
        ));
        assertTrue(hostNew.isConnectedTo(iface));
        assertTrue(hostNew.isConnectedTo(drive));
        assertTrue(iface.isConnectedTo(externalCable));

        // Repeated syncInternalLinks (e.g. member chunk reload) is strictly idempotent (zero churn).
        int destroysBefore = destroys.get();
        assertFalse(MultiblockGridLinks.syncInternalLinks(
            hostNew.proxy,
            nodeSet(iface, drive),
            (a, b) -> connect(lookup.get(a), lookup.get(b), false, destroys)
        ));
        assertEquals(destroysBefore, destroys.get());
    }

    @Test
    void prunesOnlyStaleInternalLinksAndNeverTouchesInWorldLinks() {
        FakeNodeState host = new FakeNodeState("host");
        FakeNodeState iface = new FakeNodeState("interface");
        FakeNodeState driveA = new FakeNodeState("driveA");
        FakeNodeState driveB = new FakeNodeState("driveB");
        FakeNodeState inWorldNeighbor = new FakeNodeState("inWorld");

        IdentityHashMap<IGridNode, FakeNodeState> lookup = new IdentityHashMap<>();
        lookup.put(host.proxy, host);
        lookup.put(iface.proxy, iface);
        lookup.put(driveA.proxy, driveA);
        lookup.put(driveB.proxy, driveB);
        lookup.put(inWorldNeighbor.proxy, inWorldNeighbor);

        AtomicInteger destroys = new AtomicInteger();
        connect(host, inWorldNeighbor, true, destroys);

        assertTrue(MultiblockGridLinks.syncInternalLinks(
            host.proxy,
            nodeSet(iface, driveA),
            (a, b) -> connect(lookup.get(a), lookup.get(b), false, destroys)
        ));
        assertEquals(0, destroys.get());

        // Reconfigure: driveA removed, driveB added -> only driveA internal link is destroyed.
        assertTrue(MultiblockGridLinks.syncInternalLinks(
            host.proxy,
            nodeSet(iface, driveB),
            (a, b) -> connect(lookup.get(a), lookup.get(b), false, destroys)
        ));
        assertEquals(1, destroys.get());
        assertTrue(host.isConnectedTo(inWorldNeighbor));
        assertTrue(host.isConnectedTo(iface));
        assertFalse(host.isConnectedTo(driveA));
        assertTrue(host.isConnectedTo(driveB));
    }
}
