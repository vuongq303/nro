package nro.models.Bot;

import nro.models.database.MrBlue;
import nro.models.database.PlayerDAO;
import nro.models.map.service.ChangeMapService;
import nro.models.player.Player;
import nro.models.server.Client;
import nro.models.server.Maintenance;
import nro.models.server.Manager;
import nro.models.utils.Logger;

public final class AiPlayerRepository {

    private AiPlayerRepository() {}

    public static Player connect(int accountId) {
        return connect(accountId, false);
    }

    static Player connect(int accountId, boolean blackFlag) {
        synchronized (Client.PLAYER_STATE_LOCK) {
            Client client = Client.gI();
            if (accountId <= 0 || Manager.LOCAL || Maintenance.isRunning || client.getPlayerByUser(accountId) != null) {
                return null;
            }
            AiPlayerSession session = new AiPlayerSession(accountId);
            Player player = null;
            try {
                player = MrBlue.loadAiPlayer(session, blackFlag);
                if (player != null && player.zone != null && client.getPlayer(player.id) == null
                        && client.getPlayer(player.name) == null) {
                    boolean updatedDisciple = blackFlag && AiArenaDisciple.prepare(player);
                    player.setClothes.setup();
                    if (player.pet != null) {
                        player.pet.setClothes.setup();
                    }
                    session.setVillagePvp(blackFlag);
                    session.join(player);
                    ChangeMapService.gI().finishLoadMap(player);
                    if (blackFlag && (AiArenaDisciple.fuse(player) || updatedDisciple)) {
                        save(player);
                    }
                    return player;
                }
            } catch (Exception e) {
                Logger.logException(AiPlayerRepository.class, e, "Không thể tải nhân vật AI #" + accountId);
            }
            if (session.player != null) {
                client.kickSession(session);
            } else {
                if (player != null) {
                    if (player.clan != null) {
                        player.clan.removeMemberOnline(null, player);
                    }
                    player.dispose();
                }
                session.disconnect();
            }
            return null;
        }
    }

    public static void save(Player player) {
        synchronized (Client.PLAYER_STATE_LOCK) {
            if (player != null && !player.beforeDispose && player.getSession() instanceof AiPlayerSession session
                    && session.isConnected() && session.player == player
                    && Client.gI().getPlayerByUser(session.userId) == player) {
                PlayerDAO.updatePlayer(player);
            }
        }
    }
}
