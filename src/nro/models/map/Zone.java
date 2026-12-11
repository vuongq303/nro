package nro.models.map;

import nro.models.consts.ConstTask;
import nro.models.boss.Boss;
import nro.models.boss.BossID;
import nro.models.item.Item;
import nro.models.mob.Mob;
import nro.models.npc.Npc;
import nro.models.map.service.NpcManager;
import nro.models.player.Player;
import nro.models.network.Message;
import nro.models.boss.luyen_tap_tu_dong.TrainingBoss;
import nro.models.consts.ConstMob;
import nro.models.map.service.ItemMapService;
import nro.models.services.ItemService;
import nro.models.map.service.MapService;
import nro.models.services.PlayerService;
import nro.models.services.Service;
import nro.models.services.TaskService;
import nro.models.services.InventoryService;
import nro.models.utils.FileIO;
import nro.models.utils.Logger;
import nro.models.utils.Util;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import lombok.Getter;
import lombok.Setter;
import nro.models.Bot.BotAttackplayer;
import nro.models.mob_bigboss.GauTuongCuop;
import nro.models.npc.*;
import nro.models.player.Pet;

public class Zone {

    public static final byte PLAYERS_TIEU_CHUAN_TRONG_MAP = 7;
    public final List<BotAttackplayer> bots = new ArrayList<>();

    public int countItemAppeaerd = 0;

    public Map map;
    public int zoneId;
    public int maxPlayer;
    public int shenronType = -1;

    @Getter
    private final List<Player> nonInteractiveNPCs; //npc
    @Getter
    private final List<Player> humanoids; //player, boss, pet
    @Getter
    private final List<Player> notBosses; //player, pet
    @Getter
    public final List<Player> players; //player
    @Getter
    private final List<Player> bosses; //boss
    private final List<Player> pets; //pet
    private final Object membership = new Object();
    private int pendingPlayerEntries;

    public final List<Mob> mobs;
    public final List<ItemMap> items;

    public long lastTimeDropBlackBall;
    public boolean finishBlackBallWar;
    public boolean finishMapMaBu;

    public boolean isbulon1Alive = true;
    public boolean isbulon2Alive = true;
    public boolean isTUTAlive = true;
    public boolean isGoldenFriezaAlive;

    public boolean isCompeting;
    public String rankName1;
    public String rankName2;
    public int rank1;
    public int rank2;

    public List<TrapMap> trapMaps;
    public List<MaBuHold> maBuHolds;

    @Setter
    @Getter
    public Player Npc;
    public int mapId;
    private int nextMobId = 1000;

    public boolean isFullPlayer() {
        synchronized (membership) {
            return this.players.size() + pendingPlayerEntries >= this.maxPlayer;
        }
    }

    public PlayerEntry reservePlayerEntry() {
        synchronized (membership) {
            if (isFullPlayer()) {
                return null;
            }
            pendingPlayerEntries++;
            return new PlayerEntry();
        }
    }

    public final class PlayerEntry implements AutoCloseable {
        private boolean reserved = true;

        private PlayerEntry() {
        }

        public void enter(Player player) {
            synchronized (membership) {
                Zone.this.addPlayer(player);
                close();
            }
        }

        @Override
        public void close() {
            synchronized (membership) {
                if (reserved) {
                    pendingPlayerEntries--;
                    reserved = false;
                }
            }
        }
    }

    public void addBot(BotAttackplayer bot) {
        if (bot == null) {
            return;
        }

        synchronized (bots) {
            if (!bots.contains(bot)) {
                bots.add(bot);
                bot.zone = this;
            }
        }

        for (Player player : players) {
            if (player != null && !player.isDie() && player.session != null) {
                Service.gI().sendAppear(bot, player);
            }
        }
    }

    public List<BotAttackplayer> getBots() {
        synchronized (bots) {
            return new ArrayList<>(bots);
        }
    }

    public void removeBot(BotAttackplayer bot) {
        if (bot == null) {
            return;
        }

        synchronized (bots) {
            bots.remove(bot);
        }

        for (Player player : players) {
            if (player != null) {
                Service.gI().sendDisappear(bot, player);
            }
        }
    }

    private void udMob() {
        for (int i = this.mobs.size() - 1; i >= 0; i--) {
            try {
                mobs.get(i).update();
            } catch (Exception e) {
                Logger.logException(Zone.class, e, "Lỗi update mobs");
            }
        }
    }

    private void udNonInteractiveNPC() {
        if (nonInteractiveNPCs.isEmpty()) {
            return;
        }
        try {
            List<Player> npcList = new ArrayList<>(nonInteractiveNPCs);
            for (int i = npcList.size() - 1; i >= 0; i--) {
                Player pl = npcList.get(i);
                if (pl != null && pl.zone != null) {
                    pl.update();
                }
            }
        } catch (Exception e) {
            Logger.logException(Zone.class, e, "Lỗi update non-interactive NPCs");
        }
    }

    private void udItem() {
        if (this.items.isEmpty()) {
            return;
        }
        try {
            for (int i = this.items.size() - 1; i >= 0; i--) {
                try {
                    if (i < this.items.size()) {
                        ItemMap item = this.items.get(i);
                        if (item != null && item.itemTemplate != null) {
                            item.update();
                        } else {
                            items.remove(i);
                            System.err.println("Remove item " + i);
                        }
                    }
                } catch (Exception e) {
                    Logger.logException(Zone.class, e, "Lỗi item");
                }
            }
        } catch (Exception e) {
            Logger.logException(Zone.class, e, "Lỗi update items");
        }

    }

    public void update() {
        udMob();
        udItem();
        udPlayer();
        udNonInteractiveNPC();
    }

    public Zone(Map map, int zoneId, int maxPlayer) {
        this.map = map;
        this.zoneId = zoneId;
        this.maxPlayer = maxPlayer;
        this.nonInteractiveNPCs = new CopyOnWriteArrayList<>();
        this.humanoids = new CopyOnWriteArrayList<>();
        this.notBosses = new CopyOnWriteArrayList<>();
        this.players = new CopyOnWriteArrayList<>();
        this.bosses = new CopyOnWriteArrayList<>();
        this.pets = new CopyOnWriteArrayList<>();
        this.mobs = new ArrayList<>();
        this.items = new ArrayList<>();
        this.trapMaps = new ArrayList<>();
        this.maBuHolds = new ArrayList<>();
    }

    public int getNumOfPlayers() {
        return this.players.size();
    }

    public int getNumOfBosses() {
        return this.bosses.size();
    }

    public boolean isBossCanJoin(Boss boss) {
        for (Player b : this.bosses) {
            if (b.id == boss.id) {
                return false;
            }
        }
        return true;
    }

    public void addPlayer(Player player) {
        synchronized (membership) {
            if (player == null || player.zone != this) {
                return;
            }
            if (!this.humanoids.contains(player)) {
                this.humanoids.add(player);
            }

            if (player instanceof NonInteractiveNPC && !this.nonInteractiveNPCs.contains(player)) {
                this.nonInteractiveNPCs.add(player);
            }

            if (!player.isBoss && !this.notBosses.contains(player) && !player.isNewPet && !(player instanceof NonInteractiveNPC)) {
                this.notBosses.add(player);
            }

            if (!player.isBoss && !player.isNewPet && !player.isPet && !this.players.contains(player) && !(player instanceof NonInteractiveNPC)) {
                this.players.add(player);
            }

            if (player.isBoss && !this.bosses.contains(player)) {
                this.bosses.add(player);
            }
            if ((player.isPet || player.isNewPet) && !this.pets.contains(player)) {
                this.pets.add(player);
            }

        }
    }

    private void udPlayer() {
        for (Player player : this.notBosses) {
            if (player.zone == this && !player.beforeDispose
                    && !player.isPet && !player.isBot && !player.isNewPet) {
                player.update();
            }
        }
    }

    public void removePlayer(Player player) {
        synchronized (membership) {
            this.nonInteractiveNPCs.remove(player);
            this.humanoids.remove(player);
            this.notBosses.remove(player);
            this.players.remove(player);
            this.bosses.remove(player);
            this.pets.remove(player);
        }
    }

    public ItemMap getItemMapByItemMapId(int itemId) {
        for (ItemMap item : this.items) {
            if (item != null && item.itemMapId == itemId) {
                return item;
            }
        }
        return null;
    }

    public ItemMap getItemMapByTempId(int tempId) {
        for (ItemMap item : this.items) {
            if (item.itemTemplate.id == tempId) {
                return item;
            }
        }
        return null;
    }

    public List<ItemMap> getItemMapsForPlayer(Player player) {
        List<ItemMap> list = new ArrayList<>();
        List<ItemMap> snapshot;
        synchronized (this) {
            snapshot = new ArrayList<>(items);
        }
        for (ItemMap item : snapshot) {
            var template = item == null ? null : item.itemTemplate;
            if (template == null) {
                continue;
            }
            if (template.id == 78) {
                if (TaskService.gI().getIdTask(player) != ConstTask.TASK_3_1) {
                    continue;
                }
            }
            if (template.id == 74) {
                if (TaskService.gI().getIdTask(player) < ConstTask.TASK_3_0) {
                    continue;
                }
            }
            if (template.id == 726 && item.playerId != player.id) {
                continue;
            }
            list.add(item);
        }
        return list;
    }

    public Player getPlayerInMap(long idPlayer) {
        for (Player pl : humanoids) {
            if (pl != null && pl.id == idPlayer) {
                return pl;
            }
        }
        return null;
    }

    public Player getPlayerInMapOffline(Player player, long idPlayer) {
        for (Player pl : bosses) {
            if (pl.id == idPlayer && pl instanceof TrainingBoss && ((TrainingBoss) pl).playerAtt.equals(player)) {
                return pl;
            }
        }
        return null;
    }

    public void pickItem(Player player, int itemMapId) {
        ItemMap itemMap = getItemMapByItemMapId(itemMapId);
        if (itemMap != null && !itemMap.isPickedUp) {
            synchronized (itemMap) {
                if (!itemMap.isPickedUp) {
                    if (itemMap.itemTemplate != null) {
                        if (itemMap.itemTemplate.type == 22) {
                            return;
                        }
                        int playerId = Math.abs(itemMap.playerId > 100_000_000 ? 1_000_000_000 - (int) itemMap.playerId : (int) itemMap.playerId);
                        if (playerId == player.id || itemMap.playerId == player.id || itemMap.playerId == -1) {
                            Item item = ItemService.gI().createItemFromItemMap(itemMap);
                            boolean picked = false;  // Variable to track if the item was successfully picked

                            if (item.template.id == 648) {
                                if (!InventoryService.gI().findItemTatVoGiangSinh(player)) {
                                    Service.gI().sendThongBao(player, "Cần thêm Tất,vớ giáng sinh");
                                    return;
                                }
                            }

                            if (InventoryService.gI().addItemBag(player, item)) {
                                int itemType = item.template.type;
                                Message msg;
                                try {
                                    msg = new Message(-20);
                                    msg.writer().writeShort(itemMapId);
                                    switch (itemType) {
                                        case 9, 10, 34 -> {
                                            msg.writer().writeUTF(item.quantity > Short.MAX_VALUE ? "Bạn vừa nhận được " + Util.formatNumber(item.quantity) + " " + item.template.name : "");
                                            PlayerService.gI().sendInfoHpMpMoney(player);
                                        }
                                        default -> {
                                            switch (item.template.id) {
                                                case 73 ->
                                                    msg.writer().writeUTF("");
                                                case 74 ->
                                                    msg.writer().writeUTF("Bạn mới vừa ăn " + item.template.name);
                                                case 78 ->
                                                    msg.writer().writeUTF("Wow, một cậu bé dễ thương!");
                                                default -> {
                                                    if (item.template.type >= 0 && item.template.type < 5) {
                                                        msg.writer().writeUTF("Bạn nhận được " + item.template.name);
                                                    }
                                                    if (item.template.id == 648) {
                                                        InventoryService.gI().subQuantityItemsBag(player, InventoryService.gI().findItemBag(player, 649), 1);
                                                    }
                                                    InventoryService.gI().sendItemBags(player);
                                                }
                                            }
                                        }
                                    }
                                    msg.writer().writeShort(item.quantity > Short.MAX_VALUE ? 9999 : item.quantity);
                                    player.sendMessage(msg);
                                    msg.cleanup();
                                    Service.gI().sendToAntherMePickItem(player, itemMapId);

                                    // Mark item as picked up unless the item ID is 74
                                    if (picked) {
                                        if (itemMap.itemTemplate.id != 74) {
                                            itemMap.isPickedUp = true;
                                        }
                                    }

                                    if (!(this.map.mapId >= 21 && this.map.mapId <= 23
                                            && itemMap.itemTemplate != null && itemMap.itemTemplate.id == 74
                                            || this.map.mapId >= 42 && this.map.mapId <= 44
                                            && itemMap.itemTemplate != null && itemMap.itemTemplate.id == 78)) {
                                        removeItemMap(itemMap);
                                    }
                                } catch (Exception e) {
                                    Logger.logException(Zone.class, e);
                                }
                            } else {
                                if (!ItemMapService.gI().isBlackBall(item.template.id) && !ItemMapService.gI().isNamecBall(item.template.id) && !ItemMapService.gI().isNamecBallStone(item.template.id)) {
                                    String text = "Hành trang không còn chỗ trống, không thể nhặt thêm";
                                    Service.gI().sendThongBao(player, text);
                                    return;
                                }
                            }

                            picked = true;  // Mark the item as picked up if the condition is satisfied
                        } else {
                            Service.gI().sendThongBao(player, "Không thể nhặt vật phẩm của người khác");
                            return;
                        }
                        TaskService.gI().checkDoneTaskPickItem(player, itemMap);
                        TaskService.gI().checkDoneSideTaskPickItem(player, itemMap);
                        TaskService.gI().checkDoneClanTaskPickItem(player, itemMap);
                    } else {
                        Service.gI().sendThongBao(player, "Không thể thực hiện");
                    }
                }
            }
        }
    }

    public synchronized void addItem(ItemMap itemMap) {
        if (itemMap != null && !items.contains(itemMap)) {
            items.add(0, itemMap);
        }
    }

    public synchronized void removeItemMap(ItemMap itemMap) {
        this.items.remove(itemMap);
    }

    public Player getRandomPlayerInMap() {
        List<Player> plNotVoHinh = new ArrayList();

        //Lỗi
        for (Player pl : this.notBosses) {
            if (pl != null && (pl.effectSkin == null || !pl.effectSkin.isVoHinh) && pl.maBuHold == null && !pl.isMabuHold) {
                plNotVoHinh.add(pl);
            }
        }

        if (!plNotVoHinh.isEmpty()) {
            return plNotVoHinh.get(Util.nextInt(0, plNotVoHinh.size() - 1));
        }

        return null;
    }

    public void load_Me_To_Another(Player player) {
        try {
            if (player.zone == this) {
                if (this.map.mapId == 164) {
                    return;
                }

                if (MapService.gI().isMapOffline(this.map.mapId)) {
                    // Load boss
                    if (player instanceof TrainingBoss || player instanceof NonInteractiveNPC) {
                        for (Player pl : players) {
                            if (pl.zone == this && !player.equals(pl) && (player instanceof NonInteractiveNPC || ((TrainingBoss) player).playerAtt.equals(pl))) {
                                infoPlayer(pl, player);
                            }
                        }
                    }
                } else {
                    for (Player pl : players) {
                        if (pl.zone == this && !player.equals(pl)) {
                            infoPlayer(pl, player);
                        }
                    }
                }
            }
        } catch (Exception e) {
            Logger.logException(MapService.class, e);
        }
    }

    public void load_Another_To_Me(Player player) {
        try {
            if (player.zone != this || this.map.mapId == 164) {
                return;
            }

            if (MapService.gI().isMapOffline(this.map.mapId)) {
                // Load boss
                for (Player pl : this.humanoids) {
                    if (pl.zone == this && (pl instanceof NonInteractiveNPC
                            || pl instanceof TrainingBoss && ((TrainingBoss) pl).playerAtt.equals(player))) {
                        infoPlayer(player, pl);
                    }
                }
            } else {
                for (Player pl : this.humanoids) {
                    if (pl.zone == this && !player.equals(pl)) {
                        infoPlayer(player, pl);
                    }
                }
            }
        } catch (Exception e) {
            Logger.logException(MapService.class, e);
        }
    }

    public void loadBoss(Boss boss) {
        try {
            if (MapService.gI().isMapOffline(this.map.mapId)) {
                //Load boss
                for (Player pl : this.bosses) {
                    if (!boss.equals(pl) && !pl.isPl() && !pl.isPet && !pl.isNewPet) {
                        infoPlayer(boss, pl);
                        infoPlayer(pl, boss);
                    }
                }
            } else {
                for (Player pl : this.bosses) {
                    if (!boss.equals(pl)) {
                        infoPlayer(boss, pl);
                        infoPlayer(pl, boss);
                    }
                }
            }
        } catch (Exception e) {
            Logger.logException(MapService.class, e);
        }
    }

    private void infoPlayer(Player plReceive, Player plInfo) {
        Message msg;
        try {
            msg = new Message(-5);
            msg.writer().writeInt((int) plInfo.id);
            if (plInfo.clan != null) {
                msg.writer().writeInt(plInfo.clan.id);
            } else if (plInfo.isBoss && (plInfo.id == BossID.MABU || plInfo.id == BossID.SUPERBU)) {
                msg.writer().writeInt(-100);
            } else if (plInfo.isCopy) {
                msg.writer().writeInt(-2);
            } else {
                msg.writer().writeInt(-1);
            }
            msg.writer().writeByte(Service.gI().getCurrLevel(plInfo));
            msg.writer().writeBoolean(false);
            msg.writer().writeByte(plInfo.typePk);
            msg.writer().writeByte(plInfo.gender);
            msg.writer().writeByte(plInfo.gender);
            msg.writer().writeShort(plInfo.getHead());
            msg.writer().writeUTF(Service.gI().name(plInfo));
            msg.writer().writeInt(plInfo.nPoint.hp);
            msg.writer().writeInt(plInfo.nPoint.hpMax);
            msg.writer().writeShort(plInfo.getBody());
            msg.writer().writeShort(plInfo.getLeg());
            int flagbag = plInfo.getFlagBag();
            if (plReceive.isPl() && plReceive.getSession() != null && plReceive.getSession().version >= 220) {
                switch (flagbag) {
                    case 83:
                        flagbag = 205;
                        break;
                }
            }
            msg.writer().writeByte(flagbag); //bag
            msg.writer().writeByte(-1);
            msg.writer().writeShort(plInfo.location.x);
            msg.writer().writeShort(plInfo.location.y);
            msg.writer().writeShort(0); // effbuffhp
            msg.writer().writeShort(0); // effbuffmp

            msg.writer().writeByte(0); // num eff

            //byte templateId, int timeStart, int timeLenght, short param
            msg.writer().writeByte(plInfo.idMark.getIdSpaceShip());

            msg.writer().writeByte(plInfo.effectSkill != null && plInfo.effectSkill.isMonkey ? 1 : 0);
            msg.writer().writeShort(plInfo.getMount());
            msg.writer().writeByte(plInfo.cFlag);

            msg.writer().writeByte(0);
            msg.writer().writeShort(plInfo.getAura()); //idauraeff
            msg.writer().writeByte(plInfo.getEffFront()); //seteff
            msg.writer().writeShort(plInfo.getHat()); //id hat

            plReceive.sendMessage(msg);
            msg.cleanup();
        } catch (Exception e) {
            e.printStackTrace();
        }
        Service.gI().sendFlagPlayerToMe(plReceive, plInfo);
        try {
            if (plInfo.isPl()) {
                if (plInfo.effectSkill != null && plInfo.effectSkill.isChibi) {
                    Service.gI().sendChibiFollowToMe(plReceive, plInfo);
                }
            }
        } catch (Exception e) {
        }

        try {
            if (plInfo.isDie()) {
                msg = new Message(-8);
                msg.writer().writeInt((int) plInfo.id);
                msg.writer().writeByte(0);
                msg.writer().writeShort(plInfo.location.x);
                msg.writer().writeShort(plInfo.location.y);
                plReceive.sendMessage(msg);
                msg.cleanup();
            }
        } catch (Exception e) {

        }
    }

    public void mapInfo(Player pl) {
        if (pl == null || pl.zone != this) {
            return;
        }
        Message message = prepareMapInfo(pl, new Map.Position(pl.location.x, pl.location.y), pl.idMark.getIdSpaceShip());
        if (message != null) {
            try {
                pl.sendMessage(message);
            } finally {
                message.cleanup();
            }
        }
    }

    public Message prepareMapInfo(Player pl, Map.Position position, byte spaceship) {
        Message msg = null;
        try {
            msg = new Message(-24);
            msg.writer().writeByte(this.map.mapId);
            msg.writer().writeByte(this.map.planetId);
            msg.writer().writeByte(this.map.tileId);
            msg.writer().writeByte(this.map.bgId);
            msg.writer().writeByte(this.map.type);
            msg.writer().writeUTF(this.map.mapName);
            msg.writer().writeByte(this.zoneId);

            msg.writer().writeShort(position.x());
            msg.writer().writeShort(position.y());

            // Both clients read these counts as signed bytes.
            List<WayPoint> wayPoints = this.map.wayPoints;
            int waypointCount = Math.min(wayPoints.size(), Byte.MAX_VALUE);
            msg.writer().writeByte(waypointCount);
            for (int i = 0; i < waypointCount; i++) {
                WayPoint wp = wayPoints.get(i);
                msg.writer().writeShort(wp.minX);
                msg.writer().writeShort(wp.minY);
                msg.writer().writeShort(wp.maxX);
                msg.writer().writeShort(wp.maxY);
                msg.writer().writeBoolean(wp.isEnter);
                msg.writer().writeBoolean(wp.isOffline);
                msg.writer().writeUTF(wp.name);
            }

            List<Mob> visibleMobs = new ArrayList<>();
            for (Mob mob : new ArrayList<>(this.mobs)) {
                if (mob != null && (!mob.isBigBoss() || mob.tempId == 70 || !mob.isDie())) {
                    visibleMobs.add(mob);
                    if (visibleMobs.size() == Byte.MAX_VALUE) {
                        break;
                    }
                }
            }
            msg.writer().writeByte(visibleMobs.size());
            for (Mob mob : visibleMobs) {
                msg.writer().writeBoolean(false); //is disable
                msg.writer().writeBoolean(false); //is dont move
                msg.writer().writeBoolean(false); //is fire
                msg.writer().writeBoolean(false); //is ice
                msg.writer().writeBoolean(false); //is wind
                msg.writer().writeByte(mob.tempId);
                msg.writer().writeByte(0); // sys
                msg.writer().writeInt(mob.point.gethp());
                msg.writer().writeByte(mob.level);
                msg.writer().writeInt(mob.point.getHpFull());
                msg.writer().writeShort(mob.location.x);
                msg.writer().writeShort(mob.location.y);
                msg.writer().writeByte(mob.status);
                msg.writer().writeByte(mob.lvMob);
                msg.writer().writeBoolean(mob.tempId == ConstMob.GAU_TUONG_CUOP
                        || mob.tempId >= ConstMob.VOI_CHIN_NGA && mob.tempId <= ConstMob.PIANO);
            }
            msg.writer().writeByte(0);

            List<Npc> npcs = NpcManager.getNpcsByMapPlayer(pl, map);
            int npcCount = Math.min(npcs.size(), Byte.MAX_VALUE);
            msg.writer().writeByte(npcCount);
            for (int i = 0; i < npcCount; i++) {
                Npc npc = npcs.get(i);
                msg.writer().writeByte(npc.status);
                msg.writer().writeShort(npc.cx);
                msg.writer().writeShort(npc.cy);
                msg.writer().writeByte(npc.tempId);
                msg.writer().writeShort(npc.avartar);
            }

            List<MapDrop> drops = new ArrayList<>();
            for (ItemMap item : getItemMapsForPlayer(pl)) {
                var template = item.itemTemplate;
                if (template != null) {
                    drops.add(new MapDrop(item.itemMapId, template.id, item.x, item.y, (int) item.playerId));
                    if (drops.size() == Byte.MAX_VALUE) {
                        break;
                    }
                }
            }
            msg.writer().writeByte(drops.size());
            for (MapDrop drop : drops) {
                msg.writer().writeShort(drop.id());
                msg.writer().writeShort(drop.template());
                msg.writer().writeShort(drop.x());
                msg.writer().writeShort(drop.y());
                msg.writer().writeInt(drop.owner());
            }

            // bg item
            try {
                final byte[] bgItem = FileIO.readFile("data/map/item_bg_map_data/" + this.map.mapId);
                msg.writer().write(bgItem);
            } catch (Exception e) {
                msg.writer().writeShort(0);
            }

            // eff item
            try {
                final byte[] effItem = FileIO.readFile("data/map/eff_map/" + this.map.mapId);
                msg.writer().write(effItem);
            } catch (Exception e) {
                msg.writer().writeShort(0);
            }

            msg.writer().writeByte(this.map.bgType);
            msg.writer().writeByte(spaceship);
            msg.writer().writeByte(this.map.mapId == 148 ? 1 : 0);
            return msg;
        } catch (Exception e) {
            Logger.logException(Zone.class, e);
            if (msg != null) {
                msg.cleanup();
            }
            return null;
        }
    }

    private record MapDrop(int id, int template, int x, int y, int owner) {
    }

    public TrapMap isInTrap(Player player) {
        for (TrapMap trap : this.trapMaps) {
            if (player.location.x >= trap.x && player.location.x <= trap.x + trap.w
                    && player.location.y >= trap.y && player.location.y <= trap.y + trap.h) {
                return trap;
            }
        }
        return null;
    }

    public void sendBigBoss(Player player) {
        for (Mob mob : this.mobs) {
            if (!mob.isDie() && mob.tempId == ConstMob.HIRUDEGARN) {
                if (mob.lvMob >= 1) {
                    Service.gI().sendBigBoss2(player, 6, mob);
                }
                if (mob.lvMob >= 2) {
                    Service.gI().sendBigBoss2(player, 5, mob);
                }
                break;
            }
        }
    }

    public MaBuHold getMaBuHold() {
        for (MaBuHold hold : MapService.gI().getMapById(128).zones.get(this.zoneId).maBuHolds) {
            if (hold.player == null) {
                return hold;
            }
        }
        return null;
    }

    public void setMaBuHold(int slot, int zoneId, Player player) {
        MapService.gI().getMapById(128).zones.get(zoneId).maBuHolds.set(slot, new MaBuHold(slot, player));
    }

    public boolean isKhongCoTrongTaiTrongKhu() {
        boolean kovao = true;
        for (Player pl : players) {
            if (!pl.isPl()) {
                kovao = false;
                break;
            }
            if ((pl.zone.map.mapId >= 21
                    && pl.zone.map.mapId <= 23)
                    || pl.zone.map.mapId == 170
                    || pl.zone.map.mapId == 153
                    || pl.zone.map.mapId == 52
                    || pl.zone.map.mapId == 113
                    || pl.zone.map.mapId == 129
                    || MapService.gI().isMapDoanhTrai(pl.zone.map.mapId)
                    || MapService.gI().isMapBlackBallWar(pl.zone.map.mapId)
                    || MapService.gI().isMapBanDoKhoBau(pl.zone.map.mapId)
                    || MapService.gI().isMapPhoBan(pl.zone.map.mapId)
                    || MapService.gI().isMapMaBu(pl.zone.map.mapId)
                    || MapService.gI().isMapKhiGasHuyDiet(pl.zone.map.mapId)
                    || MapService.gI().isMapConDuongRanDoc(pl.zone.map.mapId)
                    || MapService.gI().isMapOffline(pl.zone.map.mapId)) {
                kovao = false;
            }
        }
        return kovao;
    }

    public Player findNearestPlayer(Pet pet) {
        Player closest = null;
        int minDistance = Integer.MAX_VALUE;

        for (Player p : this.players) {
            if (p != null && !p.isDie() && !p.equals(pet.master)) {
                int distance = Math.abs(p.location.x - pet.location.x);
                if (distance < minDistance) {
                    minDistance = distance;
                    closest = p;
                }
            }
        }

        return closest;
    }

    public Mob findNearestMob(Pet pet) {
        Mob closest = null;
        int minDistance = Integer.MAX_VALUE;

        for (Mob m : this.mobs) {
            if (m != null && !m.isDie()) {
                int distance = Math.abs(m.location.x - pet.location.x);
                if (distance < minDistance) {
                    minDistance = distance;
                    closest = m;
                }
            }
        }

        return closest;
    }

}
