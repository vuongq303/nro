package nro.models.server;

import nro.models.data.LocalManager;
import nro.models.database.PlayerDAO;
import lombok.Getter;
import nro.models.map.ItemMap;
import nro.models.map.Zone;
import nro.models.player.Player;
import nro.models.network.SessionManager;
import nro.models.interfaces.ISession;
import nro.models.network.MySession;
import nro.models.services.Service;
import nro.models.map.service.ChangeMapService;
import nro.models.services.shenron.SummonDragon;
import nro.models.services_func.TransactionService;
import nro.models.services_dungeon.NgocRongNamecService;
import nro.models.utils.Functions;
import nro.models.utils.Logger;
import java.sql.Timestamp;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import nro.models.Bot.AiPlayerSession;
import nro.models.services.shenron.SummonDragonNamek;

/**
 *
 * @author By Mr Blue
 * 
 */

public class Client implements Runnable {

    // Coordinate loading, saving and administrative changes to player state.
    public static final Object PLAYER_STATE_LOCK = new Object();

    private static final class Instance {
        private static final Client CLIENT = new Client();
    }

    private final Map<Long, Player> players_id = new ConcurrentHashMap<>();
    private final Map<Integer, Player> players_userId = new ConcurrentHashMap<>();
    private final Map<String, Player> players_name = new ConcurrentHashMap<>();
    @Getter
    private final CopyOnWriteArrayList<Player> players = new CopyOnWriteArrayList<>();

    private Client() {
        Executors.newSingleThreadExecutor().submit(this, "Update Client");
    }

    public static Client gI() {
        return Instance.CLIENT;
    }

    public void put(Player player) {
        this.players_id.putIfAbsent(player.id, player);
        this.players_name.putIfAbsent(player.name, player);
        this.players_userId.putIfAbsent(player.getSession().userId, player);
        this.players.addIfAbsent(player);
    }

    private void remove(MySession session) {
        Player player = session.player;
        if (player != null) {
            session.player = null;
            this.remove(player, session.userId);
            player.dispose();
        }
        if (session.joinedGame) {
            session.joinedGame = false;
            if (!(session instanceof AiPlayerSession)) {
                try {
                    LocalManager.executeUpdate("update account set last_time_logout = ? where id = ?", new Timestamp(System.currentTimeMillis()), session.userId);
                } catch (Exception e) {
                    Logger.logException(Client.class, e);
                }
            }
        }
        if (!(session instanceof AiPlayerSession)) {
            ServerManager.gI().disconnect(session);
        }
    }

    private void remove(Player player, int userId) {
        this.players_id.remove(player.id, player);
        this.players_name.remove(player.name, player);
        this.players_userId.remove(userId, player);
        this.players.remove(player);
        if (!player.beforeDispose) {
            Zone lastZone;
            synchronized (player.idMark) {
                player.beforeDispose = true;
                lastZone = player.zone;
                if (lastZone != null) {
                    player.mapIdBeforeLogout = lastZone.map.mapId;
                } else {
                    player.mapIdBeforeLogout = player.gender + 21;
                    player.location.x = 300;
                    player.location.y = 336;
                }
            }
            if (player.idNRNM != -1) {
                if (lastZone != null) {
                    ItemMap itemMap = new ItemMap(lastZone, player.idNRNM, 1, player.location.x, player.location.y, -1);
                    Service.gI().dropItemMap(lastZone, itemMap);
                }
                NgocRongNamecService.gI().pNrNamec[player.idNRNM - 353] = "";
                NgocRongNamecService.gI().idpNrNamec[player.idNRNM - 353] = -1;
                player.idNRNM = -1;
            }
            ChangeMapService.gI().exitMap(player);
            TransactionService.gI().cancelTrade(player);
            if (player.clan != null) {
                player.clan.removeMemberOnline(null, player);
            }
            if (SummonDragon.gI().playerSummonShenron != null
                    && SummonDragon.gI().playerSummonShenron.id == player.id) {
                SummonDragon.gI().isPlayerDisconnect = true;
            }
            if (SummonDragonNamek.gI().playerSummonShenron != null
                    && SummonDragonNamek.gI().playerSummonShenron.id == player.id) {
                SummonDragonNamek.gI().isPlayerDisconnect = true;
            }
            if (player.shenronEvent != null) {
                player.shenronEvent.isPlayerDisconnect = true;
            }
            if (player.mobMe != null) {
                player.mobMe.mobMeDie();
            }
            if (player.pet != null) {
                if (player.pet.mobMe != null) {
                    player.pet.mobMe.mobMeDie();
                }
                ChangeMapService.gI().exitMap(player.pet);
            }
        }
        PlayerDAO.updatePlayer(player);
    }

    public void kickSession(MySession session) {
        synchronized (PLAYER_STATE_LOCK) {
            if (session != null) {
                this.remove(session);
                session.disconnect();
            }
        }
    }

    public Player getPlayer(long playerId) {
        return this.players_id.get(playerId);
    }

    public Player getPlayerByUser(int userId) {
        return this.players_userId.get(userId);
    }

    public Player getPlayer(String name) {
        return name == null ? null : this.players_name.get(name);
    }

    public void close() {
        synchronized (PLAYER_STATE_LOCK) {
            Logger.log(Logger.YELLOW, "BEGIN KICK OUT SESSION " + players.size() + "\n");
            while (!players.isEmpty()) {
                Player pl = players.remove(0);
                if (pl != null && pl.getSession() != null) {
                    this.kickSession(pl.getSession());
                }
            }
            Logger.success("SUCCESSFUL\n");
        }
    }

    private void update() {
        for (ISession s : SessionManager.gI().getSessions()) {
            MySession session = (MySession) s;
            if (session == null) {
                SessionManager.gI().getSessions().remove(null);
                continue;
            }
            if (session.tickLoginIdleTimeout()) {
                synchronized (PLAYER_STATE_LOCK) {
                    if (session.isLoginIdleTimedOut()) {
                        kickSession(session);
                    }
                }
            }
        }
    }

    public Player getPlayerByID(int playerId) {
        for (Player player : players) {
            if (player != null && player.id == playerId) {
                return player;
            }
        }
        return null;
    }

    @Override
    public void run() {
        while (ServerManager.isRunning) {
            long st = System.currentTimeMillis();
            try {
                update();
            } catch (Exception e) {
                e.printStackTrace();
            }
            Functions.sleep(Math.max(1000 - (System.currentTimeMillis() - st), 10));
        }
    }

}
