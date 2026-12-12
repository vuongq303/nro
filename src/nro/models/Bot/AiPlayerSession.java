package nro.models.Bot;

import nro.models.network.MySession;
import nro.models.player.Player;

public final class AiPlayerSession extends MySession {

    AiPlayerSession(int accountId) {
        super("server-ai");
        this.userId = accountId;
        this.finishUpdate = true;
    }

    void join(Player player) {
        attachPlayer(player);
    }
}
