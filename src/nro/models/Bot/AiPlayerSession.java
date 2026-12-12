package nro.models.Bot;

import nro.models.consts.ConstPlayer;
import nro.models.network.MySession;
import nro.models.player.Player;
import nro.models.services.PlayerService;

public final class AiPlayerSession extends MySession {

    private volatile boolean villagePvp;
    private volatile int villagePvpMap = -1;
    private boolean ownsVillagePk;

    AiPlayerSession(int accountId) {
        super("server-ai");
        this.userId = accountId;
        this.finishUpdate = true;
    }

    void join(Player player) {
        if (isVillagePvp()) {
            player.timeChangeZone = System.currentTimeMillis();
        }
        attachPlayer(player);
    }

    public boolean isVillagePvp() {
        return villagePvp;
    }

    void setVillagePvp(boolean enabled) {
        villagePvp = enabled;
    }

    public int getVillagePvpMap() {
        return villagePvpMap;
    }

    void setVillagePvpMap(int mapId) {
        villagePvpMap = mapId;
    }

    void syncVillagePk(Player actor) {
        var marker = actor.idMark;
        if (marker == null) {
            return;
        }
        synchronized (marker) {
            if (!isVillagePvp() || actor.zone == null || actor.zone.map.mapId != villagePvpMap || actor.pvp != null) {
                clearVillagePk(actor);
            } else if (actor.typePk == ConstPlayer.NON_PK && AiBlackFlag.canRaisePk(actor)) {
                ownsVillagePk = true;
                PlayerService.gI().changeAndSendTypePK(actor, ConstPlayer.PK_ALL);
            }
        }
    }

    public void clearVillagePk(Player actor) {
        var marker = actor.idMark;
        if (marker == null) {
            return;
        }
        synchronized (marker) {
            if (ownsVillagePk && actor.typePk == ConstPlayer.PK_ALL) {
                PlayerService.gI().changeAndSendTypePK(actor, ConstPlayer.NON_PK);
            }
            ownsVillagePk = false;
        }
    }
}
