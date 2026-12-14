package nro.models.Bot;

import nro.models.consts.ConstPlayer;
import nro.models.map.Zone;
import nro.models.managers.PVPManager;
import nro.models.matches.PVP;
import nro.models.matches.TYPE_LOSE_PVP;
import nro.models.matches.TYPE_PVP;
import nro.models.player.Player;
import nro.models.services.EffectSkillService;
import nro.models.services.PlayerService;

/** A native PvP pairing whose results are settled by the managed tournament worker. */
public final class AiTournamentMatch extends PVP {

    public static final int MAP_ID = 113;
    private static final long COUNTDOWN_MS = 3_000;
    private static final long MATCH_DURATION_MS = 180_000;

    private final Zone arena;
    private final long beginsAt;
    private final long endsAt;
    private volatile boolean active;
    private volatile Outcome outcome;

    public AiTournamentMatch(Player challenger, Player defender, long now) {
        super(TYPE_PVP.THACH_DAU, checkParticipants(challenger, defender), defender);
        arena = challenger.zone;
        beginsAt = now + COUNTDOWN_MS;
        endsAt = beginsAt + MATCH_DURATION_MS;
    }

    private static Player checkParticipants(Player challenger, Player defender) {
        if (challenger == null || defender == null || challenger == defender
                || !(challenger.getSession() instanceof AiPlayerSession)
                || !(defender.getSession() instanceof AiPlayerSession)
                || challenger.zone == null || challenger.zone != defender.zone
                || challenger.zone.map.mapId != MAP_ID || challenger.pvp != null || defender.pvp != null) {
            throw new IllegalArgumentException("Both AI competitors must be available in the same tournament zone");
        }
        return challenger;
    }

    @Override
    public void start() {
        // PVP attaches the pair in its constructor. The tournament worker ends the countdown.
    }

    public void advance(long now) {
        Player challenger = p1;
        Player defender = p2;
        boolean begin = false;
        synchronized (this) {
            if (outcome != null) {
                return;
            }
            if (!isPresent(challenger) || !isPresent(defender)) {
                cancel();
                return;
            }
            boolean challengerDead = challenger.isDie();
            boolean defenderDead = defender.isDie();
            if (challengerDead || defenderDead) {
                if (!active || challengerDead && defenderDead) {
                    complete(null, null, active ? ResultReason.DRAW : ResultReason.CANCELLED);
                } else {
                    lose(challengerDead ? challenger : defender, TYPE_LOSE_PVP.DEAD);
                }
                return;
            }
            if (!active && now >= beginsAt) {
                started = true;
                active = true;
                begin = true;
            }
            if (active && now >= endsAt) {
                long challengerShare = (long) challenger.nPoint.hp * Math.max(1, defender.nPoint.hpMax);
                long defenderShare = (long) defender.nPoint.hp * Math.max(1, challenger.nPoint.hpMax);
                if (challengerShare == defenderShare) {
                    complete(null, null, ResultReason.DRAW);
                } else {
                    boolean challengerWon = challengerShare > defenderShare;
                    complete(challengerWon ? challenger : defender, challengerWon ? defender : challenger,
                            ResultReason.TIME_LIMIT);
                }
            }
        }
        if (begin && active) {
            changeToTypePK();
        }
    }

    public boolean isActive() {
        return active;
    }

    public Outcome outcome() {
        return outcome;
    }

    public Player opponentOf(Player participant) {
        if (participant == null) {
            return null;
        }
        if (participant == p1) {
            return p2;
        }
        return participant == p2 ? p1 : null;
    }

    public boolean allows(Player source, Player victim) {
        return active && victim != null && opponentOf(source) == victim
                && isPresent(source) && isPresent(victim);
    }

    private boolean isPresent(Player player) {
        return player != null && !player.beforeDispose && player.zone == arena
                && player.pvp == this && player.nPoint != null && player.getSession() instanceof AiPlayerSession session
                && session.isConnected();
    }

    @Override
    public boolean isInPVP(Player player) {
        return active && opponentOf(player) != null;
    }

    @Override
    public synchronized void lose(Player loser, TYPE_LOSE_PVP type) {
        Player winner = opponentOf(loser);
        if (outcome == null && winner != null) {
            if (active) {
                complete(winner, loser, type == TYPE_LOSE_PVP.DEAD ? ResultReason.KNOCKOUT : ResultReason.FORFEIT);
            } else {
                cancel();
            }
        }
    }

    public synchronized void cancel() {
        if (outcome == null) {
            complete(null, null, ResultReason.CANCELLED);
        }
    }

    private void complete(Player winner, Player loser, ResultReason reason) {
        active = false;
        started = false;
        outcome = new Outcome(winner, loser, reason);
    }

    @Override
    public void dispose() {
        cancel();
        removeParticipant(p1);
        removeParticipant(p2);
        p1 = null;
        p2 = null;
        PVPManager.gI().removePVP(this);
    }

    private void removeParticipant(Player player) {
        if (player != null && player.pvp == this) {
            player.pvp = null;
            if (player.beforeDispose) {
                return;
            }
            if (player.playerSkill != null) {
                player.playerSkill.prepareQCKK = false;
                player.playerSkill.prepareLaze = false;
                player.playerSkill.prepareTuSat = false;
            }
            if (player.effectSkill != null) {
                player.effectSkill.isUseMafuba = false;
                EffectSkillService.gI().removePlayerHolds(player);
                if (player.effectSkill.isBinh) {
                    EffectSkillService.gI().BinhDown(player);
                }
            }
            if (player.newSkill != null) {
                player.newSkill.closeSkillSpecial();
            }
            if (player.typePk == ConstPlayer.PK_PVP) {
                PlayerService.gI().changeAndSendTypePK(player, ConstPlayer.NON_PK);
            }
        }
    }

    @Override public void update() { }
    @Override public void finish() { cancel(); }
    @Override public void reward(Player winner) { }
    @Override public void sendResult(Player loser, TYPE_LOSE_PVP type) { }

    public record Outcome(Player winner, Player loser, ResultReason reason) { }

    public enum ResultReason { KNOCKOUT, FORFEIT, TIME_LIMIT, DRAW, CANCELLED }
}
