package nro.models.Bot;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import nro.models.map.Zone;
import nro.models.mob.Mob;
import nro.models.player.Player;

/** Keeps a small, temporary group of AI characters on each ordinary mob. */
final class AiMobTargets {

    static final int MAX = 2;
    private static final long RESERVATION_MS = 3_500;
    private static final long SWEEP_INTERVAL_MS = 5_000;

    private final Map<Player, Reservation> byPlayer = new IdentityHashMap<>();
    private final Map<Mob, List<Reservation>> byMob = new IdentityHashMap<>();
    private long nextSweepAt;

    synchronized int occupants(Mob mob, long now) {
        sweepIfDue(now);
        List<Reservation> group = currentGroup(mob, now);
        return group == null || mob.isBigBoss() ? 0 : group.size();
    }

    synchronized boolean reserve(Player player, Mob mob, long now) {
        sweepIfDue(now);
        if (!canFight(player, mob)) {
            return false;
        }
        if (!(player.getSession() instanceof AiPlayerSession session)) {
            return true;
        }
        if (!session.isConnected() || !mobIsPresent(mob, player.zone)) {
            return false;
        }
        if (mob.isBigBoss()) {
            release(player);
            return true;
        }

        List<Reservation> group = currentGroup(mob, now);
        Reservation existing = byPlayer.get(player);
        if (existing != null && existing.mob == mob) {
            existing.expiresAt = now + RESERVATION_MS;
            return true;
        }
        if (group != null && group.size() >= MAX) {
            return false;
        }
        release(player);
        Reservation reservation = new Reservation(player, session, mob, now);
        byPlayer.put(player, reservation);
        byMob.computeIfAbsent(mob, ignored -> new ArrayList<>(MAX)).add(reservation);
        return true;
    }

    synchronized boolean holds(Player player, Mob mob, long now) {
        sweepIfDue(now);
        if (!canFight(player, mob)) {
            return false;
        }
        if (!(player.getSession() instanceof AiPlayerSession session)) {
            return true;
        }
        if (!session.isConnected() || !mobIsPresent(mob, player.zone)) {
            return false;
        }
        if (mob.isBigBoss()) {
            return true;
        }
        currentGroup(mob, now);
        Reservation active = byPlayer.get(player);
        return active != null && active.mob == mob;
    }

    synchronized Mob targetOf(Player player, long now) {
        sweepIfDue(now);
        Reservation reservation = byPlayer.get(player);
        if (reservation == null) {
            return null;
        }
        if (!reservation.isCurrent(now) || !mobIsPresent(reservation.mob, reservation.zone)) {
            release(player);
            return null;
        }
        return reservation.mob;
    }

    synchronized void release(Player player) {
        Reservation reservation = byPlayer.remove(player);
        if (reservation != null) {
            removeFromMob(reservation);
        }
    }

    private List<Reservation> currentGroup(Mob mob, long now) {
        List<Reservation> group = byMob.get(mob);
        if (group == null) {
            return null;
        }
        boolean present = mobIsPresent(mob, mob.zone);
        group.removeIf(reservation -> {
            if (present && reservation.isCurrent(now)) {
                return false;
            }
            byPlayer.remove(reservation.player, reservation);
            return true;
        });
        if (group.isEmpty()) {
            byMob.remove(mob);
            return null;
        }
        return group;
    }

    private void sweepIfDue(long now) {
        if (now < nextSweepAt) {
            return;
        }
        nextSweepAt = now + SWEEP_INTERVAL_MS;
        var reservations = byPlayer.values().iterator();
        while (reservations.hasNext()) {
            Reservation reservation = reservations.next();
            if (!reservation.isCurrent(now) || !mobIsPresent(reservation.mob, reservation.zone)) {
                reservations.remove();
                removeFromMob(reservation);
            }
        }
    }

    private static boolean mobIsPresent(Mob mob, Zone zone) {
        if (zone == null) {
            return false;
        }
        List<Mob> mobs = zone.mobs;
        int slot = mob.id;
        if (slot >= 0 && slot < mobs.size() && mobs.get(slot) == mob) {
            return true;
        }
        // A dungeon can use IDs that don't match the original map slot.
        for (Mob candidate : mobs) {
            if (candidate == mob) {
                return true;
            }
        }
        return false;
    }

    private void removeFromMob(Reservation reservation) {
        List<Reservation> group = byMob.get(reservation.mob);
        if (group != null) {
            group.remove(reservation);
            if (group.isEmpty()) {
                byMob.remove(reservation.mob);
            }
        }
    }

    private static boolean canFight(Player player, Mob mob) {
        if (player == null || player.beforeDispose || player.location == null || mob == null || mob.location == null
                || player.zone == null || player.zone != mob.zone) {
            return false;
        }
        var playerPoints = player.nPoint;
        var mobPoints = mob.point;
        // The native player death check can also apply the future-map power penalty.
        return playerPoints != null && playerPoints.hp > 0 && mobPoints != null && mobPoints.gethp() > 0;
    }

    private static final class Reservation {

        final Player player;
        final AiPlayerSession session;
        final Mob mob;
        final Zone zone;
        final long transferTime;
        final long reviveTime;
        final long mobDeathTime;
        long expiresAt;

        Reservation(Player player, AiPlayerSession session, Mob mob, long now) {
            this.player = player;
            this.session = session;
            this.mob = mob;
            this.zone = player.zone;
            this.transferTime = player.timeChangeZone;
            this.reviveTime = player.lastTimeRevived;
            this.mobDeathTime = mob.lastTimeDie;
            this.expiresAt = now + RESERVATION_MS;
        }

        boolean isCurrent(long now) {
            return now < expiresAt && player.getSession() == session && session.isConnected()
                    && player.zone == zone && player.timeChangeZone == transferTime && player.lastTimeRevived == reviveTime
                    && canFight(player, mob) && mob.lastTimeDie == mobDeathTime && !mob.isBigBoss();
        }
    }
}
