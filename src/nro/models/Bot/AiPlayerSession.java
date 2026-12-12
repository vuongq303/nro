package nro.models.Bot;

import nro.models.network.MySession;
import nro.models.player.Player;

public final class AiPlayerSession extends MySession {

    private volatile boolean villagePvp;

    AiPlayerSession(int accountId) {
        super("server-ai");
        this.userId = accountId;
        this.finishUpdate = true;
    }

    void join(Player player) {
        attachPlayer(player);
    }

    public boolean isVillagePvp() {
        return villagePvp;
    }

    void setVillagePvp(boolean enabled) {
        villagePvp = enabled;
    }
}
