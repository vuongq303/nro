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
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import nro.models.services.shenron.SummonDragonNamek;

/**
 *
 * @author By Mr Blue
 * 
 */

public class Client implements Runnable {

    // Coordinate loading, saving and administrative changes to player state.
    public static final Object PLAYER_STATE_LOCK = new Object();

    private static Client instance;

    private final Map<Long, Player> players_id = new HashMap<>();
    private final Map<Integer, Player> players_userId = new HashMap<>();
    private final Map<String, Player> players_name = new HashMap<>();
    @Getter
    private final List<Player> players = new ArrayList<>();

    private Client() {
        Executors.newSingleThreadExecutor().submit(this, "Update Client");
    }

    public static Client gI() {
        if (instance == null) {
            instance = new Client();
        }
        return instance;
    }

    public void put(Player player) {
        if (!players_id.containsKey(player.id)) {
            this.players_id.put(player.id, player);
        }
        if (!players_name.containsValue(player)) {
            this.players_name.put(player.name, player);
        }
        if (!players_userId.containsValue(player)) {
            this.players_userId.put(player.getSession().userId, player);
        }
        if (!players.contains(player)) {
            this.players.add(player);
        }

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
            try {
                LocalManager.executeUpdate("update account set last_time_logout = ? where id = ?", new Timestamp(System.currentTimeMillis()), session.userId);
            } catch (Exception e) {
                Logger.logException(Client.class, e);
            }
        }
        ServerManager.gI().disconnect(session);
    }

    private void remove(Player player, int userId) {
        if (this.players_id.get(player.id) == player) {
            this.players_id.remove(player.id);
        }
        if (this.players_name.get(player.name) == player) {
            this.players_name.remove(player.name);
        }
        if (this.players_userId.get(userId) == player) {
            this.players_userId.remove(userId);
        }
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
        return this.players_name.get(name);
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
        for (int i = 0; i < players.size(); i++) {
            Player player = players.get(i);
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
