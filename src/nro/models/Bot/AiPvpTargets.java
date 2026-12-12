package nro.models.Bot;

import java.util.IdentityHashMap;
import java.util.Map;
import nro.models.map.Zone;
import nro.models.network.MySession;
import nro.models.player.Player;

/** Short-lived pursuit pressure, read and updated only by the AI decision worker. */
final class AiPvpTargets {

    private static final int PURSUIT_MS = 3_500;
    private static final int CLEANUP_MS = 4_000;
    private static final Map<Player, Pursuit> PURSUITS = new IdentityHashMap<>();
    private static long nextCleanup;

    private AiPvpTargets() {
    }

    static int pressure(Player actor, Player target, long now) {
        cleanup(now);
        int others = 0;
        for (Pursuit pursuit : PURSUITS.values()) {
            if (pursuit.target() == target && pursuit.actor() != actor && pursuit.isCurrent(now)) {
                others++;
            }
        }
        return others;
    }

    static void track(Player actor, Player target, long now) {
        cleanup(now);
        Zone zone = actor.zone;
        if (zone == null || actor == target || !active(actor, zone) || !active(target, zone)
                || !(actor.getSession() instanceof AiPlayerSession session) || !session.isVillagePvp()) {
            release(actor);
            return;
        }
        PURSUITS.put(actor, new Pursuit(actor, target, zone, session, target.getSession(),
                actor.timeChangeZone, target.timeChangeZone, actor.lastTimeRevived, target.lastTimeRevived,
                now + PURSUIT_MS));
    }

    static void release(Player actor) {
        PURSUITS.remove(actor);
    }

    private static void cleanup(long now) {
        if (now >= nextCleanup) {
            nextCleanup = now + CLEANUP_MS;
            PURSUITS.values().removeIf(pursuit -> !pursuit.isCurrent(now));
        }
    }

    private static boolean active(Player player, Zone zone) {
        return player != null && player.zone == zone && player.location != null && !player.beforeDispose
                && player.nPoint != null && player.nPoint.hp > 0 && player.pvp == null
                && player.getSession() != null && player.getSession().isConnected();
    }

    private record Pursuit(Player actor, Player target, Zone zone, AiPlayerSession actorSession,
            MySession targetSession, long actorTransfer, long targetTransfer, long actorRevive,
            long targetRevive, long expires) {

        boolean isCurrent(long now) {
            return now < expires && actor.getSession() == actorSession && actorSession.isVillagePvp()
                    && target.getSession() == targetSession && actor.timeChangeZone == actorTransfer
                    && target.timeChangeZone == targetTransfer && actor.lastTimeRevived == actorRevive
                    && target.lastTimeRevived == targetRevive && active(actor, zone) && active(target, zone);
        }
    }
}
