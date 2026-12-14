package nro.models.Bot;

import nro.models.network.MySession;
import nro.models.player.Player;

public final class AiPlayerSession extends MySession {

    private volatile boolean villagePvp;
    private volatile int villagePvpMap = -1;
    private volatile boolean tournament;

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

    public boolean isTournament() {
        return tournament;
    }

    void enterTournament() {
        tournament = true;
    }
}
