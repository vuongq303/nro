package nro.models.map.service;

import nro.models.Bot.AiPlayerSession;
import nro.models.consts.ConstMap;
import nro.models.consts.ConstNpc;
import nro.models.consts.ConstPlayer;
import nro.models.consts.ConstTask;
import nro.models.map.Map;
import nro.models.services_dungeon.MajinBuuService;
import nro.models.map.WayPoint;
import nro.models.map.Zone;
import nro.models.mob.Mob;
import nro.models.player.Player;
import nro.models.matches.TYPE_LOSE_PVP;
import nro.models.services.Service;
import nro.models.services_func.TransactionService;
import nro.models.services_func.UseItem;
import nro.models.utils.Util;
import nro.models.network.Message;
import nro.models.item.Item;
import nro.models.services.EffectSkillService;
import nro.models.services.PlayerService;
import nro.models.services.TaskService;
import nro.models.utils.Logger;
import nro.models.utils.TimeUtil;

import java.util.List;
import nro.models.services_dungeon.BlackBallWarService;
import nro.models.server.Manager;
import nro.models.services.InventoryService;
import nro.models.services.ItemService;
import nro.models.services_dungeon.NgocRongNamecService;

public class ChangeMapService {

    private static final byte EFFECT_GO_TO_TUONG_LAI = 0;
    private static final byte EFFECT_GO_TO_BDKB = 1;

    public static final byte AUTO_SPACE_SHIP = -1;
    public static final byte NON_SPACE_SHIP = 0;
    public static final byte DEFAULT_SPACE_SHIP = 1;
    public static final byte TELEPORT_YARDRAT = 2;
    public static final byte TENNIS_SPACE_SHIP = 3;

    private static ChangeMapService instance;

    private ChangeMapService() {

    }

    public static ChangeMapService gI() {
        if (instance == null) {
            instance = new ChangeMapService();
        }
        return instance;
    }

    /**
     * Mở tab chuyển map
     */
    public void openChangeMapTab(Player pl) {
        List<Zone> list = null;
        Message msg = null;
        try {
            msg = new Message(-91);
            switch (pl.idMark.getTypeChangeMap()) {
                case ConstMap.CHANGE_CAPSULE:
                    list = (pl.mapCapsule = MapService.gI().getMapCapsule(pl));
                    msg.writer().writeByte(list.size());
                    for (int i = 0; i < pl.mapCapsule.size(); i++) {
                        Zone zone = pl.mapCapsule.get(i);
                        if (i == 0 && pl.mapBeforeCapsule != null) {
                            msg.writer().writeUTF("Về chỗ cũ: " + zone.map.mapName);
                        } else if (zone.map.mapName.equals("Nhà Broly") || zone.map.mapName.equals("Nhà Gôhan")
                                || zone.map.mapName.equals("Nhà Moori")) {
                            msg.writer().writeUTF("Về nhà");
                        } else {
                            msg.writer().writeUTF(zone.map.mapName);
                        }
                        msg.writer().writeUTF(zone.map.planetName);
                    }
                case ConstMap.CHANGE_BLACK_BALL:
                    list = (pl.mapBlackBall != null ? pl.mapBlackBall
                            : (pl.mapBlackBall = MapService.gI().getMapBlackBall()));
                    msg.writer().writeByte(list.size());
                    for (Zone zone : list) {
                        msg.writer().writeUTF(zone.map.mapName);
                        msg.writer().writeUTF(zone.map.planetName);
                    }
                    break;
                case ConstMap.CHANGE_MAP_MA_BU:
                    list = (pl.mapMaBu != null ? pl.mapMaBu
                            : (pl.mapMaBu = MapService.gI().getMapMaBu()));
                    msg.writer().writeByte(list.size());
                    for (Zone zone : list) {
                        msg.writer().writeUTF(zone.map.mapName);
                        msg.writer().writeUTF(zone.map.planetName);
                    }
                    break;
            }
            pl.sendMessage(msg);
        } catch (Exception e) {
            Logger.logException(UseItem.class, e);
        } finally {
            if (msg != null) {
                msg.cleanup();
            }
        }
    }

    /**
     * Mở tab chọn khu
     *
     * @param pl
     */
    public void openZoneUI(Player pl) {
        if (pl.zone == null) {
            Service.gI().sendThongBaoOK(pl, "Không thể đổi khu vực trong map này");
            return;
        }
        if (!pl.isAdmin()) {
            if (MapService.gI().isMapOffline(pl.zone.map.mapId)) {
                Service.gI().sendThongBaoOK(pl, "Không thể đổi khu vực trong map này");
                return;
            }
            if (MapService.gI().isMapPhoBan(pl.zone.map.mapId)) {
                Service.gI().sendThongBaoOK(pl, "Không thể đổi khu vực trong map này");
                return;
            }
        }
        Message msg = null;
        try {
            msg = new Message(29);
            msg.writer().writeByte(pl.zone.map.zones.size());
            for (Zone zone : pl.zone.map.zones) {
                msg.writer().writeByte(zone.zoneId);
                int numPlayers = zone.getNumOfPlayers();
                msg.writer().writeByte((numPlayers < 5 ? 0 : (numPlayers < 8 ? 1 : 2)));
                msg.writer().writeByte(numPlayers);
                msg.writer().writeByte(zone.maxPlayer);
                if (zone.isCompeting) {
                    msg.writer().writeByte(1);
                    msg.writer().writeUTF(zone.rankName1);
                    msg.writer().writeInt(zone.rank1);
                    msg.writer().writeUTF(zone.rankName2);
                    msg.writer().writeInt(zone.rank2);
                } else {
                    msg.writer().writeByte(0);
                }
            }
            pl.sendMessage(msg);
        } catch (Exception e) {
        } finally {
            if (msg != null) {
                msg.cleanup();
            }
        }
    }

    /**
     * Chuyển khu
     *
     * @param pl
     * @param zoneId
     */
    public void changeZone(Player pl, int zoneId) {
        var marker = pl == null ? null : pl.idMark;
        if (marker != null) {
            synchronized (marker) {
                if (!pl.beforeDispose) {
                    changeZoneInMap(pl, zoneId);
                }
            }
        }
    }

    private void changeZoneInMap(Player pl, int zoneId) {
        if (pl.zone == null) {
            NpcService.gI().createTutorial(pl, -1, "Không thể đến khu vực này");
            return;
        }
        if (!pl.isAdmin() && !pl.isBoss) {
            if (MapService.gI().isMapOffline(pl.zone.map.mapId)) {
                NpcService.gI().createTutorial(pl, -1, "Không thể đến khu vực này");
                return;
            }
            if (MapService.gI().isMapPhoBan(pl.zone.map.mapId)) {
                NpcService.gI().createTutorial(pl, -1, "Không thể đến khu vực này");
                return;
            }
            if (MapService.gI().isMapMaBu(pl.zone.map.mapId)) {
                NpcService.gI().createTutorial(pl, -1, "Không thể đến khu vực này");
                return;
            }
            if (MapService.gI().isMapMabu2H(pl.zone.map.mapId)) {
                NpcService.gI().createTutorial(pl, -1, "Không thể đến khu vực này");
                return;
            }
        }
        if (pl.isAdmin() || pl.isBoss || Util.canDoWithTime(pl.idMark.getLastTimeChangeZone(), 5000)) {
            pl.idMark.setLastTimeChangeZone(System.currentTimeMillis());
            Map map = pl.zone.map;
            if (zoneId >= 0 && zoneId <= map.zones.size() - 1) {
                Zone zoneJoin = map.zones.get(zoneId);
                if (zoneJoin == pl.zone) {
                    resetPoint(pl);
                    return;
                }
                if (zoneJoin != null && (zoneJoin.isFullPlayer() && !pl.isAdmin() && !pl.isBoss)) {
                    NpcService.gI().createTutorial(pl, -1, "Khu vực này đã đầy");
                    return;
                }
                if (zoneJoin != null) {
                    changeMap(pl, zoneJoin, -1, -1, pl.location.x, pl.location.y, NON_SPACE_SHIP);
                }
            } else {
                Service.gI().sendThongBao(pl, "Không thể thực hiện");
            }
        } else {
            NpcService.gI().createTutorial(pl, -1, "Chưa thể chuyển khu vực lúc này vui lòng chờ "
                    + TimeUtil.getTimeLeft(pl.idMark.getLastTimeChangeZone(), 10) + " nữa");
        }
    }

    /**
     * Chuyển map bằng tàu vũ trụ
     *
     * @param pl
     * @param mapId
     * @param zone
     * @param x
     */
    public void changeMapBySpaceShip(Player pl, int mapId, int zone, int x) {
        if (pl != null && !pl.isBoss && changeMap(pl, null, mapId, zone, x, 5, AUTO_SPACE_SHIP)) {
            healAfterSpaceship(pl);
        }
    }

    public void changeMapBySpaceShip(Player pl, Zone zoneJoin, int x) {
        if (changeMap(pl, zoneJoin, -1, -1, x, 5, AUTO_SPACE_SHIP)) {
            healAfterSpaceship(pl);
        }
    }

    private void healAfterSpaceship(Player player) {
        if (player.isDie()) {
            Service.gI().hsChar(player, player.haveTennisSpaceShip ? player.nPoint.hpMax : 1,
                    player.haveTennisSpaceShip ? player.nPoint.mpMax : 1);
        } else if (player.haveTennisSpaceShip) {
            player.nPoint.setFullHpMp();
            PlayerService.gI().sendInfoHpMp(player);
        }
    }

    /**
     * Chuyển map đứng trên mặt đất
     *
     * @param pl
     * @param mapId
     * @param zoneId
     * @param x
     */
    public void changeMapInYard(Player pl, int mapId, int zoneId, int x) {
        Zone zoneJoin = MapService.gI().getMapCanJoin(pl, mapId, zoneId);
        changeMapInYard(pl, zoneJoin, zoneJoin != null && zoneJoin.map.mapId != mapId ? -1 : x);
    }

    /**
     * Chuyển map đứng trên mặt đất
     *
     * @param pl
     * @param zoneJoin
     * @param x
     */
    public void changeMapInYard(Player pl, Zone zoneJoin, int x) {
        if (zoneJoin == null) {
            rejectTransfer(pl, "Bạn chưa thể đến khu vực này");
            return;
        }
        Map.Position position = zoneJoin.map.groundPosition(entryX(zoneJoin.map, x), 100);
        changeMap(pl, zoneJoin, -1, -1, position.x(), position.y(), NON_SPACE_SHIP);
    }

    /**
     * Chuyển map
     *
     * @param pl
     * @param mapId
     * @param zone
     * @param x
     * @param y
     */
    public void changeMap(Player pl, int mapId, int zone, int x, int y) {
        changeMap(pl, null, mapId, zone, x, y, NON_SPACE_SHIP);
    }

    public boolean returnPlayerHome(Player player) {
        if (player == null || player.gender < ConstPlayer.TRAI_DAT || player.gender > ConstPlayer.XAYDA) {
            return false;
        }
        Zone home = MapService.gI().getZoneByMapIDAndZoneID(21 + player.gender, 0);
        return home != null && changeMap(player, home, -1, -1, 200, 336, NON_SPACE_SHIP);
    }

    /**
     * Chuyển map
     *
     * @param pl
     * @param zoneJoin
     * @param x
     * @param y
     */
    public void changeMap(Player pl, Zone zoneJoin, int x, int y) {
        changeMap(pl, zoneJoin, -1, -1, x, y, NON_SPACE_SHIP);
    }

    /**
     * Chuyển map bằng dịch chuyển
     *
     * @param pl
     * @param zoneJoin
     * @param x
     * @param y
     */
    public void changeMapYardrat(Player pl, Zone zoneJoin, int x, int y) {
        changeMap(pl, zoneJoin, -1, -1, x, y, TELEPORT_YARDRAT);
    }

    private boolean changeMap(Player pl, Zone requested, int mapId, int zoneId, int x, int y, byte typeSpace) {
        var marker = pl == null ? null : pl.idMark;
        if (marker == null) {
            return false;
        }
        synchronized (marker) {
            if (pl.beforeDispose || pl.location == null || pl.nPoint == null) {
                return false;
            }
            if (pl.idNRNM != -1 && !Util.canDoWithTime(pl.lastTimePickNRNM, 30000)) {
                return rejectTransfer(pl, "Không thể chuyển map quá nhanh khi đeo Ngọc Rồng Namếc");
            }

            Zone destination = requested == null && mapId != -1
                    ? MapService.gI().getMapCanJoin(pl, mapId, zoneId) : requested;
            if (typeSpace == TELEPORT_YARDRAT) {
                destination = checkMapCanJoinByYardart(pl, destination);
            }
            if (destination != null && destination.map != null && destination.map.mapId == 111 && pl.nPoint.power >= 1_500_000L) {
                return rejectTransfer(pl, "Sức mạnh phải dưới 1,5 triệu mới vào được");
            }
            destination = checkMapCanJoin(pl, destination);
            if (destination == null || !hasGeometry(destination.map)) {
                return rejectTransfer(pl, "Bạn chưa thể đến khu vực này");
            }

            Zone current = pl.zone;
            boolean reserve = current != destination && pl.isPl() && !pl.isAdmin()
                    && !MapService.gI().isMapOffline(destination.map.mapId)
                    && !MapService.gI().isMapPhoBan(destination.map.mapId)
                    && !MapService.gI().isMapMaBu(destination.map.mapId)
                    && !MapService.gI().isMapMabu2H(destination.map.mapId);
            Zone.PlayerEntry entry = reserve ? destination.reservePlayerEntry() : null;
            if (reserve && entry == null) {
                return rejectTransfer(pl, "Khu vực này đã đầy");
            }
            try (entry) {
                Map map = destination.map;
                boolean fallback = mapId != -1 && mapId != map.mapId;
                int targetX = entryX(map, fallback ? -1 : x);
                Map.Position position = y == -1 || (fallback && typeSpace != AUTO_SPACE_SHIP)
                        ? map.groundPosition(targetX, 100) : map.recoverPosition(targetX, y);
                byte spaceship = typeSpace == AUTO_SPACE_SHIP
                        ? pl.haveTennisSpaceShip ? TENNIS_SPACE_SHIP : DEFAULT_SPACE_SHIP : typeSpace;
                boolean headless = pl.getSession() instanceof AiPlayerSession;
                boolean needsMapFrame = pl.isPl() && !headless;
                Message frame = needsMapFrame ? destination.prepareMapInfo(pl, position, spaceship) : null;
                if (needsMapFrame && frame == null) {
                    return rejectTransfer(pl, "Không thể tải bản đồ này");
                }
                try {
                    performTransfer(pl, current, destination, position, typeSpace, spaceship, frame, entry, headless);
                    return true;
                } finally {
                    if (frame != null) {
                        frame.cleanup();
                    }
                }
            }
        }
    }

    private boolean hasGeometry(Map map) {
        return map != null && map.mapWidth > 0 && map.mapHeight > 0;
    }

    private int entryX(Map map, int x) {
        if (x != -1) {
            return x;
        }
        return map.mapWidth >= 200 ? Util.nextInt(100, map.mapWidth - 100) : Math.max(0, map.mapWidth / 2);
    }

    private boolean rejectTransfer(Player player, String reason) {
        if (player != null) {
            resetPoint(player);
            Service.gI().sendThongBao(player, reason);
        }
        return false;
    }

    private void performTransfer(Player pl, Zone current, Zone zoneJoin, Map.Position position,
            byte typeSpace, byte spaceship, Message frame, Zone.PlayerEntry entry, boolean headless) {
        boolean currMapIsCold = current != null && MapService.gI().isMapCold(current.map);
        boolean nextMapIsCold = MapService.gI().isMapCold(zoneJoin.map);
        boolean currMapIsTL = current != null && MapService.gI().isMapTuongLai(current.map);
        boolean nextMapIsTL = MapService.gI().isMapTuongLai(zoneJoin.map);
        boolean nextMapIsMabu = MapService.gI().isMapMaBu(zoneJoin.map.mapId);
        boolean sameZone = current != null && current.map.mapId == zoneJoin.map.mapId;

        TransactionService.gI().cancelTrade(pl);
        if (pl.idNRNM >= 353 && pl.idNRNM <= 359 && current != zoneJoin) {
            if (current != null && !NgocRongNamecService.gI().isMapNRNM(zoneJoin.map.mapId)) {
                NgocRongNamecService.gI().dropNamekBall(pl);
            } else {
                int slot = pl.idNRNM - 353;
                NgocRongNamecService.gI().mapNrNamec[slot] = zoneJoin.map.mapId;
                NgocRongNamecService.gI().nameNrNamec[slot] = zoneJoin.map.mapName;
                NgocRongNamecService.gI().zoneNrNamec[slot] = (byte) zoneJoin.zoneId;
                NgocRongNamecService.gI().pNrNamec[slot] = pl.name;
                NgocRongNamecService.gI().idpNrNamec[slot] = (int) pl.id;
                pl.lastTimePickNRNM = System.currentTimeMillis();
            }
        }
        if (typeSpace == AUTO_SPACE_SHIP && current != null) {
            spaceShipArrive(pl, (byte) 0, spaceship);
        }
        pl.idMark.setIdSpaceShip(spaceship);

        try {
            if (pl.effectSkill != null && pl.effectSkill.isCharging) {
                EffectSkillService.gI().stopCharge(pl);
            }
            if (pl.effectSkill != null && pl.effectSkill.useTroi) {
                EffectSkillService.gI().removeUseTroi(pl);
            }
            moveToZone(pl, zoneJoin, position, entry);
            if (frame != null) {
                Service.gI().clearMap(pl);
                pl.sendMessage(frame);
            }
            if (frame != null || headless) {
                pl.timeChangeZone = System.currentTimeMillis();
            } else {
                zoneJoin.load_Me_To_Another(pl);
            }
        } finally {
            pl.idMark.setIdSpaceShip(NON_SPACE_SHIP);
        }
        if (pl.pet != null) {
            pl.pet.joinMapMaster();
        }
        if (pl.isPl() && nextMapIsMabu) {
            if (zoneJoin.map.mapId == 117) {
                Service.gI().sendThongBao(pl, "Đây là không gian cao trọng lực, hãy cẩn thận");
            }
            if (!sameZone) {
                if (zoneJoin.map.mapId != 114) {
                    pl.fightMabu.clear();
                }
                if (zoneJoin.map.mapId != 114) {
                    int param = zoneJoin.map.mapId - 114;
                    param = (zoneJoin.map.mapId > 116) ? param - 1 : param;
                    Item item = ItemService.gI().createNewItem(((short) 521));
                    item.itemOptions.add(new Item.ItemOption(1, param * 5));
                    InventoryService.gI().addItemBag(pl, item);
                    InventoryService.gI().sendItemBags(pl);
                    Service.gI().sendThongBao(pl, "Bạn nhận được " + param * 5 + " phút " + item.template.name);
                }
            }
        }
        if (currMapIsCold != nextMapIsCold && !pl.isBoss) {
            if (!currMapIsCold && nextMapIsCold) {
                Service.gI().sendThongBao(pl, "Bạn đã đến hành tinh Cold");
                Service.gI().sendThongBao(pl, "Sức tấn công và HP của bạn bị giảm 50% vì quá lạnh");
            } else {
                Service.gI().sendThongBao(pl, "Bạn đã rời hành tinh Cold");
                Service.gI().sendThongBao(pl, "Sức tấn công và HP của bạn đã trở lại bình thường");
            }
            Service.gI().point(pl);
            Service.gI().Send_Info_NV(pl);
        }
        if (currMapIsTL != nextMapIsTL && !pl.isBoss) {
            if (!currMapIsTL && nextMapIsTL) {
                Service.gI().sendThongBao(pl, "Bạn đã đến tương lai, khi chết ở đây bạn sẽ bị giảm sức mạnh và tiềm năng");
            }
            Service.gI().point(pl);
            Service.gI().Send_Info_NV(pl);
        }
        checkJoinSpecialMap(pl);
        checkJoinMapMaBu(pl);
        if (headless && pl.zone == zoneJoin) {
            finishLoadMapInZone(pl);
        }
    }

    public void changeMapWaypoint(Player player) {
        var marker = player == null ? null : player.idMark;
        if (marker != null) {
            synchronized (marker) {
                if (player.zone != null && !player.beforeDispose) {
                    moveThroughWaypoint(player);
                }
            }
        }
    }

    private void moveThroughWaypoint(Player player) {
        Zone zoneJoin = null;
        WayPoint wp = null;
        int xGo = player.location.x;
        int yGo = player.location.y;
        if (player.zone.map.mapId == 45 || player.zone.map.mapId == 46) {
            int x = player.location.x;
            int y = player.location.y;
            if (x >= 35 && x <= 685 && y >= 550 && y <= 560) {
                xGo = player.zone.map.mapId == 45 ? 420 : 636;
                yGo = 150;
                zoneJoin = MapService.gI().getMapCanJoin(player, player.zone.map.mapId + 1, -1);
            }
        }
        if (zoneJoin == null) {
            wp = MapService.gI().getWaypointPlayerIn(player);
            if (wp != null) {
                zoneJoin = MapService.gI().getMapCanJoin(player, wp.goMap, -1);
                if (zoneJoin != null) {
                    if (zoneJoin.map.mapId == wp.goMap) {
                        xGo = wp.goX;
                        yGo = wp.goY;
                    } else {
                        Map.Position fallback = zoneJoin.map.groundPosition(entryX(zoneJoin.map, -1), 100);
                        xGo = fallback.x();
                        yGo = fallback.y();
                    }
                }
            }
        }
        if (zoneJoin != null) {

            //Change Map Khi Gas
            if (MapService.gI().shouldChangeMap(player.zone.map.mapId, zoneJoin.map.mapId)) {
                player.idMark.setZoneKhiGasHuyDiet(zoneJoin);
                player.idMark.setXMapKhiGasHuyDiet(xGo);
                player.idMark.setYMapKhiGasHuyDiet(yGo);
                player.type = 3;
                player.maxTime = 5;
                effectChangeMap(player, 5, (byte) 1);
                return;
            }

            //Change Map 144 CDRD
            if (player.isPl() && player.clan != null && player.clan.ConDuongRanDoc != null
                    && player.joinCDRD && player.clan.ConDuongRanDoc.allMobsDead
                    && player.talkToThanMeo && player.zone.map.mapId == 47
                    && zoneJoin.map.mapId == 1) {
                ChangeMapService.gI().changeMapYardrat(player, player.clan.ConDuongRanDoc.getMapById(144), 300 + Util.nextInt(-100, 100), 312);
                player.timeChangeMap144 = System.currentTimeMillis();
                return;
            }
            changeMap(player, zoneJoin, -1, -1, xGo, yGo, NON_SPACE_SHIP);

        } else {
            resetPoint(player);
            if (MapService.gI().isMapPhoBan(player.zone.map.mapId)) {
                Service.gI().sendThongBao(player, "Chưa hạ hết đối thủ");
                return;
            }
            Service.gI().sendThongBao(player, "Bạn chưa thể đến khu vực này");
        }

    }

    public void resetPoint(Player player) {
        Zone current = player == null ? null : player.zone;
        if (current == null || player.location == null) {
            return;
        }
        int width = current.map.mapWidth;
        int margin = Math.min(60, Math.max(0, (width - 1) / 2));
        int x = Math.max(margin, Math.min(player.location.x, width - 1 - margin));
        Map.Position position = current.map.recoverPosition(x, player.location.y);
        Service.gI().resetPoint(player, position.x(), position.y());
    }

    public void finishLoadMap(Player player) {
        var marker = player == null ? null : player.idMark;
        if (marker != null) {
            synchronized (marker) {
                if (player.zone != null && !player.beforeDispose) {
                    finishLoadMapInZone(player);
                }
            }
        }
    }

    private void finishLoadMapInZone(Player player) {
        try {
            player.zone.load_Me_To_Another(player);
            if (!(player.getSession() instanceof AiPlayerSession)) {
                player.zone.load_Another_To_Me(player);
            }
        } catch (Exception e) {
        }
        Service.gI().sendEffAllPlayerMapToMe(player);
        Service.gI().sendEffPlayer(player);
        sendEffectMapToMe(player);
        sendEffectMeToMap(player);
        Service.gI().sendEffMabuHoldAllPlayerMapToMe(player);
        if (player.zone != null && player.zone.map.mapId != 128 && player.maBuHold != null) {
            EffectSkillService.gI().removeMabuHold(player);
        }
        EffectSkillService.gI().updatePlayerHolds(player);
        EffectSkillService.gI().sendCrowdControlStatus(player);
        TaskService.gI().checkDoneTaskGoToMap(player, player.zone);
        if (player.fightMabu.pointMabu >= player.fightMabu.POINT_MAX && MapService.gI().isMapMaBu(player.zone.map.mapId)) {
            MajinBuuService.gI().xuongTangDuoi(player);
        }
        if (player.teleTapTuDong) {
            player.teleTapTuDong = false;
            NpcService.gI().createMenuConMeo(player, ConstNpc.TAP_TU_DONG_CONFIRM, -1, player.thongBaoTapTuDong,
                    "Về chỗ cũ", "Ở lại đây");
        }
        if (player.thongBaoChangeMap) {
            player.thongBaoChangeMap = false;
            Service.gI().sendThongBao(player, player.textThongBaoChangeMap);
            player.textThongBaoChangeMap = null;
        }
        if (player.thongBaoThua && player.zone != null && player.zone.map.mapId == player.gender + 21) {
            player.thongBaoThua = false;
            Service.gI().sendThongBao(player, player.textThongBaoThua);
            player.textThongBaoThua = null;
        }
        if (player.isPl() && player.effectSkill != null && player.effectSkill.isBodyChangeTechnique) {
            EffectSkillService.gI().removeBodyChangeTechnique(player);
        }
        try {
            for (Player pl : player.zone.getPlayers()) {
                if (pl.zone == player.zone && pl.isPl() && pl.effectSkill != null && pl.effectSkill.isBodyChangeTechnique) {
                    Service.gI().playerInfoUpdate(pl, player, "!Tiểu đội trưởng", 180, 181, 182);
                }
            }
        } catch (Exception e) {
        }
        if (player.zone != null && player.zone.map.mapId == 126) {
            player.zone.sendBigBoss(player);
        }
        if (player.zone != null && player.zone.map.mapId == (21 + player.gender)) {
            if (player.mabuEgg != null) {
                player.mabuEgg.sendMabuEgg();
            }
            if (player.zone != null && player.zone.map.mapId == (21 + player.gender)) {
                if (player.DuaHauEgg != null) {
                    player.DuaHauEgg.sendDuaHauEgg();
                }
            }
        }
    }

    private void sendEffectMeToMap(Player player) {
        Message msg = null;
        try {
            if (player.effectSkill.isShielding) {
                msg = new Message(-124);
                msg.writer().writeByte(1);
                msg.writer().writeByte(0);
                msg.writer().writeByte(33);
                msg.writer().writeInt((int) player.id);
                Service.gI().sendMessAnotherNotMeInMap(player, msg);
                msg.cleanup();
            }

            if (player.mobMe != null) {
                msg = new Message(-95);
                msg.writer().writeByte(0);//type
                msg.writer().writeInt((int) player.id);
                msg.writer().writeShort(player.mobMe.tempId);
                msg.writer().writeInt(player.mobMe.point.gethp());// hp mob
                Service.gI().sendMessAnotherNotMeInMap(player, msg);
                msg.cleanup();
            }
            if (player.pet != null && player.pet.mobMe != null) {
                msg = new Message(-95);
                msg.writer().writeByte(0);//type
                msg.writer().writeInt((int) player.pet.mobMe.id);
                msg.writer().writeShort(player.pet.mobMe.tempId);
                msg.writer().writeInt(player.pet.mobMe.point.gethp());// hp mob
                Service.gI().sendMessAnotherNotMeInMap(player, msg);
                msg.cleanup();
            }
        } catch (Exception e) {
        } finally {
            if (msg != null) {
                msg.cleanup();
            }
        }
    }

    private void sendEffectMapToMe(Player player) {
        Message msg = null;
        try {
            for (Mob mob : player.zone.mobs) {
                if (mob.isDie()) {
                    continue;
                }
                if (mob.effectSkill.isThoiMien) {
                    msg = new Message(-124);
                    msg.writer().writeByte(1); //b5
                    msg.writer().writeByte(1); //b6
                    msg.writer().writeByte(41); //num6
                    msg.writer().writeByte(mob.id); //b7
                    player.sendMessage(msg);
                    msg.cleanup();
                }
                if (mob.effectSkill.isSocola) {
                    msg = new Message(-112);
                    msg.writer().writeByte(1);
                    msg.writer().writeByte(mob.id); //b4
                    msg.writer().writeShort(4133);//b5
                    player.sendMessage(msg);
                    msg.cleanup();
                }
                if (mob.effectSkill.isStun || mob.effectSkill.isBlindDCTT) {
                    msg = new Message(-124);
                    msg.writer().writeByte(1);
                    msg.writer().writeByte(1);
                    msg.writer().writeByte(40);
                    msg.writer().writeByte(mob.id);
                    player.sendMessage(msg);
                    msg.cleanup();
                }
            }
        } catch (Exception e) {
        } finally {
            if (msg != null) {
                msg.cleanup();
                msg = null;
            }
        }
        try {
            List<Player> players = player.zone.getHumanoids();
            for (Player pl : players) {
                if (!player.equals(pl)) {

                    if (pl.effectSkill.isShielding) {
                        msg = new Message(-124);
                        msg.writer().writeByte(1);
                        msg.writer().writeByte(0);
                        msg.writer().writeByte(33);
                        msg.writer().writeInt((int) pl.id);
                        player.sendMessage(msg);
                        msg.cleanup();
                    }
                    if (pl.effectSkill.isThoiMien) {
                        msg = new Message(-124);
                        msg.writer().writeByte(1); //b5
                        msg.writer().writeByte(0); //b6
                        msg.writer().writeByte(41); //num3
                        msg.writer().writeInt((int) pl.id); //num4
                        player.sendMessage(msg);
                        msg.cleanup();
                    }
                    if (pl.effectSkill.isBlindDCTT || pl.effectSkill.isStun) {
                        msg = new Message(-124);
                        msg.writer().writeByte(1);
                        msg.writer().writeByte(0);
                        msg.writer().writeByte(40);
                        msg.writer().writeInt((int) pl.id);
                        msg.writer().writeByte(0);
                        msg.writer().writeByte(32);
                        player.sendMessage(msg);
                        msg.cleanup();
                    }

                    if (pl.effectSkill.useTroi) {
                        if (pl.effectSkill.plAnTroi != null) {
                            msg = new Message(-124);
                            msg.writer().writeByte(1); //b5
                            msg.writer().writeByte(0);//b6
                            msg.writer().writeByte(32);//num3
                            msg.writer().writeInt((int) pl.effectSkill.plAnTroi.id);//num4
                            msg.writer().writeInt((int) pl.id);//num9
                            player.sendMessage(msg);
                            msg.cleanup();
                        }
                        if (pl.effectSkill.mobAnTroi != null) {
                            msg = new Message(-124);
                            msg.writer().writeByte(1); //b4
                            msg.writer().writeByte(1);//b5
                            msg.writer().writeByte(32);//num8
                            msg.writer().writeByte(pl.effectSkill.mobAnTroi.id);//b6
                            msg.writer().writeInt((int) pl.id);//num9
                            player.sendMessage(msg);
                            msg.cleanup();
                        }
                    }
                    if (pl.mobMe != null) {
                        msg = new Message(-95);
                        msg.writer().writeByte(0);//type
                        msg.writer().writeInt((int) pl.id);
                        msg.writer().writeShort(pl.mobMe.tempId);
                        msg.writer().writeInt(pl.mobMe.point.gethp());// hp mob
                        player.sendMessage(msg);
                        msg.cleanup();
                    }
                }
            }
        } catch (Exception e) {
        } finally {
            if (msg != null) {
                msg.cleanup();
            }
        }
    }

    public void spaceShipArrive(Player player, byte typeSendMSG, byte typeSpace) {
        Message msg = null;
        try {
            msg = new Message(-65);
            msg.writer().writeInt((int) player.id);
            msg.writer().writeByte(typeSpace);
            switch (typeSendMSG) {
                case 0: //cho tất cả
                    Service.gI().sendMessAllPlayerInMap(player, msg);
                    break;
                case 1: //cho bản thân
                    player.sendMessage(msg);
                    break;
                case 2: //cho người chơi trong map
                    Service.gI().sendMessAnotherNotMeInMap(player, msg);
                    break;
            }
        } catch (Exception e) {
        } finally {
            if (msg != null) {
                msg.cleanup();
            }
        }
    }

    public void goToMap(Player player, Zone zoneJoin) {
        var marker = player == null ? null : player.idMark;
        if (marker == null || zoneJoin == null || !hasGeometry(zoneJoin.map) || zoneJoin.map.mapId < 0) {
            return;
        }
        synchronized (marker) {
            if (!player.beforeDispose && player.location != null) {
                moveToZone(player, zoneJoin, zoneJoin.map.recoverPosition(player.location.x, player.location.y), null);
            }
        }
    }

    private void moveToZone(Player player, Zone destination, Map.Position position, Zone.PlayerEntry entry) {
        Zone current = player.zone;
        if (current != destination && current != null) {
            if (player.mobMe != null) {
                player.mobMe.goToMap(destination);
            }
            detachFromZone(player, current);
        }
        if (current != destination && player.getSession() instanceof AiPlayerSession session && session.isVillagePvp()) {
            player.timeChangeZone = System.currentTimeMillis();
        }
        player.location.x = position.x();
        player.location.y = position.y();
        player.zone = destination;
        if (entry == null) {
            destination.addPlayer(player);
        } else {
            entry.enter(player);
        }
    }

    public void exitMap(Player player) {
        var marker = player == null ? null : player.idMark;
        if (marker != null) {
            synchronized (marker) {
                if (player.zone != null) {
                    detachFromZone(player, player.zone);
                }
            }
        }
    }

    private void detachFromZone(Player player, Zone current) {
        try {
            if (player.getSession() instanceof AiPlayerSession session) {
                session.clearVillagePk(player);
            }
            if (player.pvp != null) {
                player.pvp.lose(player, TYPE_LOSE_PVP.RUNS_AWAY);
            }
            if (player.isPl() && player.isPKDHVT) {
                player.isPKDHVT = false;
            }
            if (player.isPl() && player.clan != null && player.clan.ConDuongRanDoc != null
                    && player.joinCDRD && player.clan.ConDuongRanDoc.allMobsDead && player.talkToThanMeo) {
                player.timeChangeMap144 = System.currentTimeMillis();
            }
            BlackBallWarService.gI().dropBlackBall(player);
            if (player.effectSkill != null && player.effectSkill.useTroi) {
                EffectSkillService.gI().removeUseTroi(player);
            }
            if (!MapService.gI().isMapBlackBallWar(current.map.mapId) && player.effectSkin != null) {
                boolean changed = player.effectSkin.xHPKI > 1 || player.effectSkin.xDame > 1;
                if (changed) {
                    player.effectSkin.xHPKI = Math.min(1, player.effectSkin.xHPKI);
                    player.effectSkin.xDame = Math.min(1, player.effectSkin.xDame);
                    Service.gI().point(player);
                }
            }
        } catch (RuntimeException e) {
            Logger.logException(ChangeMapService.class, e);
        } finally {
            current.removePlayer(player);
            Message msg = null;
            try {
                if (player.zone == current && !MapService.gI().isMapOffline(current.map.mapId)) {
                    msg = new Message(-6);
                    msg.writer().writeInt((int) player.id);
                    Service.gI().sendMessAnotherNotMeInMap(player, msg);
                }
            } catch (Exception e) {
                Logger.logException(ChangeMapService.class, e);
            } finally {
                if (player.zone == current) {
                    player.zone = null;
                }
                if (msg != null) {
                    msg.cleanup();
                }
            }
        }
    }

    public void goToTuongLai(Player player) {
        if (!player.idMark.isGotoFuture()) {
            player.idMark.setLastTimeGoToFuture(System.currentTimeMillis());
            player.idMark.setGotoFuture(true);
            player.type = 0;
            spaceShipArrive(player, (byte) 1, player.haveTennisSpaceShip ? TENNIS_SPACE_SHIP : DEFAULT_SPACE_SHIP);
            effectChangeMap(player, 60, EFFECT_GO_TO_TUONG_LAI);
        }
    }

    public void goToDBKB(Player player) {
        if (!player.idMark.isGoToBDKB()) {
            if (Util.isAfterMidnight(player.lastTimeJoinBDKB)) {
                player.timesPerDayBDKB = 1;
            } else if (player.lastTimeJoinBDKB != player.clan.lastTimeOpenBanDoKhoBau) {
                player.lastTimeJoinBDKB = player.clan.lastTimeOpenBanDoKhoBau;
                player.timesPerDayBDKB++;
                if (player.timesPerDayBDKB > 3) {
                    Service.gI().sendThongBao(player, "Bạn đã vào hang kho báu 3 lần trong hôm nay, hẹn gặp lại ngày mai");
                    return;
                }
            }
            player.idMark.setLastTimeGoToBDKB(System.currentTimeMillis());
            player.idMark.setGoToBDKB(true);
            player.type = 1;
            player.maxTime = 5;
            effectChangeMap(player, 5, EFFECT_GO_TO_BDKB);
        }
    }

    public void goToQuaKhu(Player player) {
        ChangeMapService.this.changeMapBySpaceShip(player, 24, -1, -1);
    }

    public void goToPotaufeu(Player player) {
        ChangeMapService.this.changeMapBySpaceShip(player, 139, -1, Util.nextInt(60, 200));
    }

    private void effectChangeMap(Player player, int seconds, byte type) {
        Message msg = null;
        try {
            msg = new Message(-105);
            msg.writer().writeShort(seconds);
            msg.writer().writeByte(type);
            player.sendMessage(msg);
        } catch (Exception e) {
        } finally {
            if (msg != null) {
                msg.cleanup();
            }
        }
    }

    public Zone checkMapCanJoin(Player player, Zone zoneJoin) {
        if (zoneJoin == null || zoneJoin.map == null || zoneJoin.map.mapId < 0) {
            return null;
        }
        if (player.isPet || player.isBoss || player.getSession() != null && player.isAdmin()) {
            return zoneJoin;
        }

        if (zoneJoin != null) {
            switch (zoneJoin.map.mapId) {
                case 1: //đồi hoa cúc
                case 8: //đồi nấm tím
                case 15: //đồi hoang
                    if (TaskService.gI().getIdTask(player) < ConstTask.TASK_1_0) {
                        return null;
                    }
                    break;
                case 42: //vách aru
                case 43: //vách moori
                case 44: //vách kakarot
                    if (TaskService.gI().getIdTask(player) < ConstTask.TASK_2_0) {
                        return null;
                    }
                    break;
                case 2: //thung lũng tre
                case 9: //thị trấn moori
                case 16: //làng plane
                    if (TaskService.gI().getIdTask(player) < ConstTask.TASK_3_0) {
                        return null;
                    }
                    break;
                case 24: //trạm tàu vũ trụ trái đất
                case 25: //trạm tàu vũ trụ namếc
                case 26: //trạm tàu vũ trụ xayda
                    if (TaskService.gI().getIdTask(player) < ConstTask.TASK_4_0) {
                        return null;
                    }
                    break;
                case 3: //rừng nấm
                case 11: //thung lũng maima
                case 17: //rừng nguyên sinh
                    if (TaskService.gI().getIdTask(player) < ConstTask.TASK_7_0) {
                        return null;
                    }
                    break;
                case 27: //rừng bamboo
                case 28: //rừng dương xỉ
                case 31: //núi hoa vàng
                case 32: //núi hoa tím
                case 35: //rừng cọ
                case 36: //rừng đá
                    if (TaskService.gI().getIdTask(player) < ConstTask.TASK_13_0) {
                        return null;
                    }
                    break;
                case 30: //đảo bulong
                case 34: //đông nam guru
                case 38: //bờ vực đen
                    if (TaskService.gI().getIdTask(player) < ConstTask.TASK_15_0) {
                        return null;
                    }
                    break;
                case 6: //đông karin
                case 10: //thung lũng namếc
                case 19: //thành phố vegeta
                    if (TaskService.gI().getIdTask(player) < ConstTask.TASK_16_0) {
                        return null;
                    }
                    break;
                case 68: //thung lũng nappa
                case 69: //vực cấm
                case 70: //núi appule
                case 71: //căn cứ rasphery
                case 72: //thung lũng rasphery
                case 64: //núi dây leo
                case 65: //núi cây quỷ
                    if (TaskService.gI().getIdTask(player) < ConstTask.TASK_18_0) {
                        return null;
                    }
                    break;
                case 63: //trại lính fide
                case 66: //trại quỷ già
                case 67: //vực chết
                case 73: //thung lũng chết
                case 74: //đồi cây fide
                case 75: //khe núi tử thần
                case 76: //núi đá
                case 77: //rừng đá
                    if (TaskService.gI().getIdTask(player) < ConstTask.TASK_19_0) {
                        return null;
                    }
                    break;
                case 81: //hang quỷ chim
                case 82: //núi khỉ đen
                case 83: //hang khỉ đen
                case 79: //núi khỉ đỏ
                    if (TaskService.gI().getIdTask(player) < ConstTask.TASK_19_0) {
                        return null;
                    }
                    break;
                case 80: //núi khỉ vàng
                    if (TaskService.gI().getIdTask(player) < ConstTask.TASK_20_0) {
                        return null;
                    }

                case 102: //nhà bunma
                case 92: //thành phố phía đông
                case 93: //thành phố phía nam
                case 94: //đảo balê
                case 96: //cao nguyên
                    if (TaskService.gI().getIdTask(player) < ConstTask.TASK_21_0) {
                        return null;
                    }
                    break;
                case 97: //thành phố phía bắc
                case 98: //ngọn núi phía bắc
                case 99: //thung lũng phía bắc
                case 100: //thị trấn ginder
                    if (TaskService.gI().getIdTask(player) < ConstTask.TASK_24_0) {
                        return null;
                    }
                    break;
                case 105: //cánh đồng tuyết
                case 106: //rừng tuyết
                case 107: //núi tuyết
                case 108: //dòng sông băng
                case 109: //rừng băng
                case 110: //hang băng
                    if (TaskService.gI().getIdTask(player) < ConstTask.TASK_27_0) {
                        return null;
                    }
                    break;
                case 103: //võ đài xên
                    if (TaskService.gI().getIdTask(player) < ConstTask.TASK_27_0) {
                        return null;
                    }
                    break;
                case 111:
                    if (player.nPoint.power > 1500000L) {
                        return null;
                    }
                    break;
                case 154:
                    if (TaskService.gI().getIdTask(player) < ConstTask.TASK_27_0) {
                        return null;
                    }
            }
        }
        if (zoneJoin != null) {
            switch (player.gender) {
                case ConstPlayer.TRAI_DAT:
                    if (zoneJoin.map.mapId == 22 || zoneJoin.map.mapId == 23) {
                        zoneJoin = null;
                    }
                    break;
                case ConstPlayer.NAMEC:
                    if (zoneJoin.map.mapId == 21 || zoneJoin.map.mapId == 23) {
                        zoneJoin = null;
                    }
                    break;
                case ConstPlayer.XAYDA:
                    if (zoneJoin.map.mapId == 21 || zoneJoin.map.mapId == 22) {
                        zoneJoin = null;
                    }
                    break;
            }
        }
        return zoneJoin;
    }

    public Zone checkMapCanJoinByYardart(Player player, Zone zoneJoin) {
        if (zoneJoin == null || zoneJoin.map == null) {
            return null;
        }
        if ((!player.isBoss && !player.isAdmin()) && (zoneJoin.map.mapId == 122 || zoneJoin.map.mapId == 123 || zoneJoin.map.mapId == 124)) {
            return null;
        }
        return zoneJoin;
    }

    private void checkJoinSpecialMap(Player player) {
        if (player != null && player.zone != null) {
            switch (player.zone.map.mapId) {
                //map ngọc rồng đen
                case 85:
                case 86:
                case 87:
                case 88:
                case 89:
                case 90:
                case 91:
                    BlackBallWarService.gI().joinMapBlackBallWar(player);
                    break;
            }
        }
    }

    private void checkJoinMapMaBu(Player player) {
        if (player != null && player.zone != null) {
            switch (player.zone.map.mapId) {
                //map mabu
                case 114:
                case 115:
                case 117:
                case 118:
                case 119:
                case 120:
                    MajinBuuService.gI().joinMapMabu(player);
                    break;
            }
        }
    }

    public void changeMapNonSpaceship(Player player, int mapid, int x, int y) {
        Zone zone = getMapCanJoin(player, mapid);
        ChangeMapService.gI().changeMap(player, zone, -1, -1, x, y, NON_SPACE_SHIP);
    }

    public Zone getMapCanJoin(Player player, int mapId) {
        Zone current = player.zone;
        if (current != null && MapService.gI().isMapOffline(current.map.mapId)) {
            return getZoneJoinByMapIdAndZoneId(player, mapId, 0);
        }

        Map map = getMapById(mapId);
        if (map == null) {
            return null;
        }

        if (map.zones.size() > 0) {
            Zone zone0 = map.zones.get(0);
            if (zone0 != null && !zone0.isFullPlayer() && zone0.getNumOfPlayers() < Zone.PLAYERS_TIEU_CHUAN_TRONG_MAP) {
                return zone0;
            }
        }

        for (Zone zone : map.zones) {
            if (zone != null && !zone.isFullPlayer() && zone.getNumOfPlayers() < Zone.PLAYERS_TIEU_CHUAN_TRONG_MAP) {
                return zone;
            }
        }

        return null;
    }

    public Zone getZoneJoinByMapIdAndZoneId(Player player, int mapId, int zoneId) {
        Map map = getMapById(mapId);
        Zone zoneJoin = null;
        try {
            if (map != null) {
                zoneJoin = map.zones.get(zoneId);
            }
        } catch (Exception e) {
        }
        return zoneJoin;
    }

    public Map getMapById(int mapId) {
        for (Map map : Manager.MAPS) {
            if (map.mapId == mapId) {
                return map;
            }
        }
        return null;
    }

}
