package nro.models.map.service;

import nro.models.Bot.AiMotion;
import nro.models.Bot.AiPlayerSession;
import nro.models.consts.ConstMap;
import nro.models.data.DataGame;
import nro.models.map.Map;
import nro.models.map.WayPoint;
import nro.models.map.Zone;
import nro.models.mob.Mob;
import nro.models.player.Player;
import nro.models.server.Manager;
import nro.models.network.Message;
import nro.models.services.Service;
import nro.models.utils.Logger;
import nro.models.utils.Util;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

public class MapService {

    private static MapService i;

    public static MapService gI() {
        if (i == null) {
            i = new MapService();
        }
        return i;
    }

    public WayPoint getWaypointPlayerIn(Player player) {
        Zone current = player == null ? null : player.zone;
        if (current == null || player.location == null) {
            return null;
        }
        for (WayPoint wp : current.map.wayPoints) {
            if (player.location.x >= wp.minX && player.location.x <= wp.maxX && player.location.y >= wp.minY && player.location.y <= wp.maxY) {
                return wp;
            }
        }
        return null;
    }

    /**
     * @param tileTypeFocus tile type: top, bot, left, right...
     * @return [tileMapId][tileType]
     */
    public int[][] readTileIndexTileType(int tileTypeFocus) {
        try (DataInputStream dis = new DataInputStream(new ByteArrayInputStream(DataGame.readTileSetInfo()))) {
            int numTileMap = dis.readUnsignedByte();
            int[][] tileIndexTileType = new int[numTileMap][];
            for (int i = 0; i < numTileMap; i++) {
                int numTileOfMap = dis.readUnsignedByte();
                for (int j = 0; j < numTileOfMap; j++) {
                    int tileType = dis.readInt();
                    int numIndex = dis.readUnsignedByte();
                    if (tileType == tileTypeFocus) {
                        tileIndexTileType[i] = new int[numIndex];
                    }
                    for (int k = 0; k < numIndex; k++) {
                        int typeIndex = dis.readByte();
                        if (tileType == tileTypeFocus) {
                            tileIndexTileType[i][k] = typeIndex;
                        }
                    }
                }
            }
            return tileIndexTileType;
        } catch (IOException e) {
            Logger.logException(MapService.class, e);
            return null;
        }
    }

    //tilemap for paint
    public int[][] readTileMap(int mapId) {
        int[][] tileMap = null;
        try {
            DataInputStream dis = new DataInputStream(new FileInputStream("data/map/tile_map_data/" + mapId));
            dis.readByte();
            int w = dis.readByte();
            int h = dis.readByte();
            tileMap = new int[h][w];
            for (int i = 0; i < tileMap.length; i++) {
                for (int j = 0; j < tileMap[i].length; j++) {
                    tileMap[i][j] = dis.readByte();
                }
            }
            dis.close();
        } catch (Exception e) {
        }
        return tileMap;
    }

    public Zone getMapCanJoin(Player player, int mapId, int zoneId) {
        if (player == null) {
            return null;
        }
        if (isMapOffline(mapId)) {
            return getZoneByMapIDAndZoneID(mapId, 0);
        }

        Zone current = player.zone;
        if (isMapDoanhTrai(mapId)) {
            if (current == null || player.clan == null || player.clan.doanhTrai == null) {
                return getZone(21 + player.gender);
            }
            return dungeonDestination(current, player.clan.doanhTrai.getMapById(mapId),
                    isMapDoanhTrai(current.map.mapId));
        }
        if (isMapBanDoKhoBau(mapId)) {
            if (current == null || player.clan == null || player.clan.BanDoKhoBau == null) {
                return getZone(5);
            }
            return dungeonDestination(current, player.clan.BanDoKhoBau.getMapById(mapId),
                    isMapBanDoKhoBau(current.map.mapId));
        }
        if (isMapKhiGasHuyDiet(mapId)) {
            if (current == null || player.clan == null || player.clan.KhiGasHuyDiet == null) {
                return getZone(5);
            }
            return dungeonDestination(current, player.clan.KhiGasHuyDiet.getMapById(mapId),
                    isMapKhiGasHuyDiet(current.map.mapId));
        }
        if (isMapConDuongRanDoc(mapId)) {
            if (current == null || player.clan == null || player.clan.ConDuongRanDoc == null) {
                return getZone(48);
            }
            return dungeonDestination(current, player.clan.ConDuongRanDoc.getMapById(mapId),
                    isMapConDuongRanDoc(current.map.mapId));
        }
        return zoneId == -1 ? getZone(mapId) : getZoneByMapIDAndZoneID(mapId, zoneId);
    }

    private Zone dungeonDestination(Zone current, Zone destination, boolean insideDungeon) {
        if (destination == null || !insideDungeon || !hasLivingEnemies(destination)) {
            return destination;
        }
        return hasLivingEnemies(current) ? null : destination;
    }

    private boolean hasLivingEnemies(Zone zone) {
        for (Mob mob : zone.mobs) {
            if (!mob.isDie()) {
                return true;
            }
        }
        for (Player boss : zone.getBosses()) {
            if (!boss.isDie()) {
                return true;
            }
        }
        return false;
    }

    public List<Map> getAllMaps() {
        return List.copyOf(Manager.MAPS);
    }

    public Zone getZone(int mapId) {
        Map map = getMapById(mapId);
        if (map == null || map.zones.isEmpty()) {
            return null;
        }
        int count = map.zones.size();
        int first = Util.nextInt(count);
        for (int offset = 0; offset < count; offset++) {
            Zone zone = map.zones.get((first + offset) % count);
            if (zone != null && !zone.isFullPlayer()) {
                return zone;
            }
        }
        return null;
    }

    public Zone getZoneByMapIDAndZoneID(int mapId, int zoneId) {
        Map map = getMapById(mapId);
        return map == null || zoneId < 0 || zoneId >= map.zones.size() ? null : map.zones.get(zoneId);
    }

    public Map getMapById(int mapId) {
        for (Map map : Manager.MAPS) {
            if (map.mapId == mapId) {
                return map;
            }
        }
        return null;
    }

    public Map getMapForCalich() {
        int mapId = Util.nextInt(27, 29);
        return MapService.gI().getMapById(mapId);
    }

    /**
     * Trả về 1 map random cho boss
     *
     * @param mapId
     * @return
     */
    public Zone getMapWithRandZone(int mapId) {
        Map map = MapService.gI().getMapById(mapId);
        Zone zone = null;
        try {
            if (map != null) {
                zone = map.zones.get(Util.nextInt(map.zones.size()));
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        return zone;
    }

    public String getPlanetName(byte planetId) {
        switch (planetId) {
            case 0:
                return "Trái đất";
            case 1:
                return "Namếc";
            case 2:
                return "Xayda";
            default:
                return "";
        }
    }

    /**
     * lấy danh sách map cho capsule
     *
     * @param pl
     * @return
     */
    public List<Zone> getMapCapsule(Player pl) {
        List<Zone> list = new ArrayList<>();
        if (pl.mapBeforeCapsule != null
                && pl.mapBeforeCapsule.map.mapId != 21
                && pl.mapBeforeCapsule.map.mapId != 22
                && pl.mapBeforeCapsule.map.mapId != 23
                && !isMapTuongLai(pl.mapBeforeCapsule.map.mapId)) {
            addListMapCapsule(pl, list, pl.mapBeforeCapsule);
        }
        addListMapCapsule(pl, list, getMapCanJoin(pl, 21 + pl.gender, 0));
        addListMapCapsule(pl, list, getMapCanJoin(pl, 47, 0));
        addListMapCapsule(pl, list, getMapCanJoin(pl, 45, 0));
        addListMapCapsule(pl, list, getMapCanJoin(pl, 0, 0));
        addListMapCapsule(pl, list, getMapCanJoin(pl, 7, 0));
        addListMapCapsule(pl, list, getMapCanJoin(pl, 14, 0));
        addListMapCapsule(pl, list, getMapCanJoin(pl, 5, 0));
        addListMapCapsule(pl, list, getMapCanJoin(pl, 20, 0));
        addListMapCapsule(pl, list, getMapCanJoin(pl, 13, 0));
        addListMapCapsule(pl, list, getMapCanJoin(pl, 24 + pl.gender, 0));
        addListMapCapsule(pl, list, getMapCanJoin(pl, 27, 0));
        addListMapCapsule(pl, list, getMapCanJoin(pl, 19, 0));
        addListMapCapsule(pl, list, getMapCanJoin(pl, 79, 0));
        addListMapCapsule(pl, list, getMapCanJoin(pl, 84, 0));
        addListMapCapsule(pl, list, getMapCanJoin(pl, 154, 0));
        addListMapCapsule(pl, list, getMapCanJoin(pl, 52, 0));
        return list;
    }

    public List<Zone> getMapBlackBall() {
        List<Zone> list = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            list.add(getMapById(85 + i).zones.get(0));
        }
        return list;
    }

    public List<Zone> getMapMaBu() {
        List<Zone> list = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            list.add(getMapById(114 + i).zones.get(0));
        }
        return list;
    }

    private void addListMapCapsule(Player pl, List<Zone> list, Zone zone) {
        for (Zone z : list) {
            if (z != null && zone != null && z.map.mapId == zone.map.mapId) {
                return;
            }
        }
        if (zone != null && pl.zone.map.mapId != zone.map.mapId) {
            list.add(zone);
        }
    }

    public void sendPlayerMove(Player player) {
        sendPlayerMove(player, AiMotion.LEGACY, 0);
    }

    public void sendAiMovementStop(Player player, int intervalMs) {
        if (player.getSession() instanceof AiPlayerSession && player.zone != null
                && !player.beforeDispose && !player.isDie()) {
            sendPlayerMove(player, AiMotion.STOP, intervalMs);
        }
    }

    public void sendPlayerMove(Player player, byte motion, int intervalMs) {
        Message msg = null;
        try {
            if (!(player.getSession() instanceof AiPlayerSession)) {
                msg = new Message(-7);
                writePlayerPosition(player, msg);
                Service.gI().sendMessAnotherNotMeInMap(player, msg);
                return;
            }
            Zone zone = player.zone;
            if (zone == null || zone.map.type == ConstMap.MAP_OFFLINE) {
                return;
            }
            // Headless actors do not need movement frames from other actors.
            for (Player viewer : zone.getPlayers()) {
                if (viewer == null) {
                    continue;
                }
                var session = viewer.getSession();
                if (viewer.zone == zone && viewer.isPl() && session != null && session.isConnected()
                        && !(session instanceof AiPlayerSession)) {
                    if (msg == null) {
                        msg = new Message(-7);
                        writePlayerPosition(player, msg);
                        if (motion >= AiMotion.WALK && motion <= AiMotion.STOP) {
                            msg.writer().writeByte(AiMotion.MARKER);
                            msg.writer().writeByte(motion);
                            msg.writer().writeByte(Math.max(50, Math.min(250, intervalMs)));
                        }
                    }
                    viewer.sendMessage(msg);
                }
            }
        } catch (Exception e) {
            Logger.logException(MapService.class, e);
        } finally {
            if (msg != null) {
                msg.cleanup();
            }
        }
    }

    private static void writePlayerPosition(Player player, Message msg) throws IOException {
        msg.writer().writeInt((int) player.id);
        msg.writer().writeShort(player.location.x);
        msg.writer().writeShort(player.location.y);
    }

    public boolean isMapOffline(int mapId) {
        for (Map map : Manager.MAPS) {
            if (map.mapId == mapId) {
                return map.type == ConstMap.MAP_OFFLINE;
            }
        }
        return false;
    }

    public boolean isMapBlackBallWar(int mapId) {
        return mapId >= 85 && mapId <= 91;
    }

    public boolean isMapMaBu(int mapId) {
        return mapId >= 114 && mapId <= 120;
    }

    public boolean isHome(int mapId) {
        return mapId >= 21 && mapId <= 23;
    }

    public boolean isMapYardart(int mapId) {
        return mapId >= 131 && mapId <= 133;
    }
    
    public boolean isMapCadic(int mapId) {
        return mapId >= 165;
    }

    public boolean isMapBossFinal(int mapId) {
        return mapId == 111;
    }

    public boolean isMapCold(Map map) {
        int mapId = map.mapId;
        return (mapId >= 105 && mapId <= 110) || mapId == 152;
    }

    public boolean isMapTuongLai(Map map) {
        int mapId = map.mapId;
        return mapId >= 92 && mapId <= 103;
    }

    public boolean isMapCold(int mapId) {
        return mapId >= 105 && mapId <= 110;
    }

    public boolean isMapDoanhTrai(int mapId) {
        return mapId >= 53 && mapId <= 62;
    }

    public boolean isMapSieuThanhThuy(int mapId) {
        return mapId == 146;
    }

    public boolean isMapRiengTu(int mapId) {
        return mapId == 164;
    }

    public boolean isMapNgucTu(int mapId) {
        return mapId == 155;
    }

    public boolean isMapHuyDiet(int mapId) {
        return mapId >= 169 && mapId <= 171;
    }

    public boolean isMapBanDoKhoBau(int mapId) {
        return mapId >= 135 && mapId <= 138;
    }

    public boolean isMapConDuongRanDoc(int mapId) {
        return mapId >= 141 && mapId <= 144;
    }

    public boolean isMapKhiGasHuyDiet(int mapId) {
        return mapId >= 147 && mapId <= 152 && mapId != 150;
    }

    public boolean isMapHanhTinhThucVat(int mapId) {
        return mapId >= 160 && mapId <= 163;
    }

    public boolean isMapNguHanhSon(int mapId) {
        return mapId >= 122 && mapId <= 124;
    }

    public boolean AllMap(int mapId) {
        return mapId >= 0 && mapId <= 163;
    }

    public boolean shouldChangeMap(int currentMapId, int newMapId) {
        return MapService.gI().isMapKhiGasHuyDiet(currentMapId)
                && MapService.gI().isMapKhiGasHuyDiet(newMapId)
                && currentMapId != 148 && newMapId != 148;
    }

    public boolean isMapPhoBan(int mapId) {
        return isMapBanDoKhoBau(mapId) || isMapDoanhTrai(mapId) || isMapConDuongRanDoc(mapId) || isMapKhiGasHuyDiet(mapId);
    }

    public boolean isskh(int mapId) {
        return (mapId >= 1 && mapId <= 3)
                || (mapId >= 8 && mapId <= 11)
                || mapId == 15 || mapId == 17;
    }

    public boolean isMapTuongLai(int mapId) {
        return (mapId >= 92 && mapId <= 94)
                || (mapId >= 96 && mapId <= 100)
                || mapId == 102 || mapId == 103;
    }

    public boolean isMapEvent8_3(int mapId) {
        return mapId >= 5 && mapId <= 110;
    }

    public boolean isMapEventHungVuong(int mapId) {
        return mapId >= 1 && mapId <= 163;
    }

    public boolean isMapUpSKH(int mapId) {
        return mapId == 1 || mapId == 2 || mapId == 3
                || mapId == 8 || mapId == 9 || mapId == 11
                || mapId == 15 || mapId == 16 || mapId == 17;
    }

    public boolean isMapMabu2H(int mapId) {
        return mapId == 127 || mapId == 128;
    }

    public boolean isMapUpPorata(int mapId) {
        return mapId == 156 || mapId == 157 || mapId == 158 || mapId == 159;
    }

    public boolean isMapLuyenTap(int mapId) {
        return mapId >= 45 && mapId <= 50 && mapId != 47;
    }

    public boolean isMapNappa(int mapId) {
        return mapId >= 63 && mapId <= 83;
    }

    public boolean isMapStar(int mapId) {
        return mapId >= 63 && mapId <= 83;
    }

    public boolean isMapEventHalloween(int mapId) {
        return mapId == 174 || mapId == 179 || mapId == 180 || mapId == 181 || mapId == 168;
    }

    public boolean isMapEvent1(int mapId) {
        return mapId == 0 || mapId == 7 || mapId == 14;
    }

    public boolean isMap3Planets(int mapId) {
        return mapId <= 38 && !(mapId == 24 || mapId == 25 || mapId == 26
                || mapId == 0 || mapId == 7 || mapId == 14
                || mapId == 21 || mapId == 22 || mapId == 23);
    }

    public void goToMap(Player player, Zone zoneJoin) {
        ChangeMapService.gI().goToMap(player, zoneJoin);
    }

    public List<Player> getPlayersInMap(int mapId) {
        Map map = getMapById(mapId);
        if (map == null) {
            return new ArrayList<>();
        }
        List<Player> playersInMap = new ArrayList<>();
        for (Zone zone : map.zones) {
            playersInMap.addAll(zone.getPlayers());
        }
        return playersInMap;
    }

}
