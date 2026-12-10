package nro.models.map;

import nro.models.consts.ConstMap;
import nro.models.player_system.Template;
import nro.models.boss.Boss;
import nro.models.boss.BossID;
import nro.models.boss.Boss_Manager.BossManager;
import nro.models.consts.ConstMob;
import nro.models.services_dungeon.MajinBuuService;
import nro.models.map.phoban.BlackBallWar;
import nro.models.map.phoban.RedRibbonHQ;
import nro.models.services_dungeon.RedRibbonHQService;
import nro.models.mob.Mob;
import nro.models.npc.Npc;
import nro.models.npc.NpcFactory;
import nro.models.player.Player;
import nro.models.server.Manager;
import nro.models.services.Service;
import nro.models.utils.Functions;
import nro.models.utils.Util;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import nro.models.mob_bigboss.GaChinCua;
import nro.models.mob_bigboss.GauTuongCuop;
import nro.models.mob_bigboss.Hirudegarn;
import nro.models.mob_bigboss.NguaChinLmao;
import nro.models.mob_bigboss.Piano;
import nro.models.mob_bigboss.RobotBaoVe;
import nro.models.mob_bigboss.VoiChinNga;
import nro.models.mob_bigboss.VuaBachTuoc;
import nro.models.map.phoban.BanDoKhoBau;
import nro.models.services_dungeon.TreasureUnderSeaService;
import nro.models.services_dungeon.BlackBallWarService;
import nro.models.map.phoban.SnakeWay;
import nro.models.services_dungeon.SnakeWayService;
import nro.models.map.phoban.DestronGas;
import nro.models.services_dungeon.DestronGasService;
import nro.models.map.phoban.MajinBuu14H;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import nro.models.Bot.BotAttackplayer;
import nro.models.services_dungeon.MajinBuu14HService;
import nro.models.services_dungeon.SuperDivineWaterService;
import nro.models.map.service.MapService;
import nro.models.mob_bigboss.MayDoSucManh;
import nro.models.utils.Logger;

public class Map implements Runnable {

    public static final byte T_EMPTY = 0;
    public static final byte T_TOP = 2;
    private static final int SIZE = 24;
    private static final int NO_GROUND = -1;
    private final boolean[] topTileIds = new boolean[256];
    private final int[][] surfaces;
    private final boolean hasSurface;
    private final int walkableRows;
    private final ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(1);
    public final List<BotAttackplayer> bots = new ArrayList<>();
    public List<Player> players = new ArrayList<>();

    public int mapId;
    public String mapName;

    public byte planetId;
    public String planetName;

    public byte tileId;
    public byte bgId;
    public byte bgType;
    public byte type;

    public int[][] tileMap;
    public int mapWidth;
    public int mapHeight;

    public List<Zone> zones;
    public List<WayPoint> wayPoints;
    public List<Npc> npcs;

    public int spawnX;
    public int spawnY;
    public int xDefault;
    public int yDefault;

    public Map(int mapId, String mapName, byte planetId,
            byte tileId, byte bgId, byte bgType, byte type, int[][] tileMap,
            int[] tileTop, int zones, int maxPlayer, List<WayPoint> wayPoints) {
        this.mapId = mapId;
        this.mapName = mapName;
        this.planetId = planetId;
        this.planetName = Service.gI().get_HanhTinh(planetId);
        this.tileId = tileId;
        this.bgId = bgId;
        this.bgType = bgType;
        this.type = type;
        this.tileMap = tileMap == null ? new int[0][] : tileMap;
        this.zones = new ArrayList<>();
        this.wayPoints = wayPoints == null ? List.of() : wayPoints;
        this.npcs = new ArrayList<>();
        int columns = 0;
        for (int[] row : this.tileMap) {
            if (row != null) {
                columns = Math.max(columns, row.length);
            }
        }
        this.mapWidth = columns * SIZE;
        this.mapHeight = this.tileMap.length * SIZE;
        if (tileTop != null) {
            for (int tile : tileTop) {
                topTileIds[tile & 0xff] = true;
            }
        }
        this.walkableRows = countWalkableRows(columns);
        this.surfaces = indexSurfaces(columns);
        this.hasSurface = Arrays.stream(surfaces).anyMatch(column -> column.length > 0);
        this.initZone(zones, maxPlayer);
        this.initItem();
        this.initTrapMap();
        this.players = new ArrayList<>();
    }

    public List<Player> getPlayersInMap() {
        List<Player> playersInMap = new ArrayList<>();
        for (Zone zone : zones) {
            playersInMap.addAll(zone.getPlayers());
        }
        return playersInMap;
    }

    private void initZone(int nZone, int maxPlayer) {
        switch (this.type) {
            case ConstMap.MAP_OFFLINE ->
                nZone = 1;
            case ConstMap.MAP_BLACK_BALL_WAR ->
                nZone = BlackBallWar.AVAILABLE;
            case ConstMap.MAP_MA_BU ->
                nZone = MajinBuuService.AVAILABLE;
            case ConstMap.MAP_MABU_14H ->
                nZone = MajinBuu14H.AVAILABLE;
            case ConstMap.MAP_DOANH_TRAI ->
                nZone = RedRibbonHQ.AVAILABLE;
            case ConstMap.MAP_BAN_DO_KHO_BAU ->
                nZone = BanDoKhoBau.AVAILABLE;
            case ConstMap.MAP_CON_DUONG_RAN_DOC ->
                nZone = SnakeWay.AVAILABLE;
            case ConstMap.MAP_KHI_GAS_HUY_DIET ->
                nZone = DestronGas.AVAILABLE;
        }

        for (int i = 0; i < nZone; i++) {
            Zone zone = new Zone(this, i, maxPlayer);
            this.zones.add(zone);
            switch (this.type) {
                case ConstMap.MAP_BLACK_BALL_WAR ->
                    BlackBallWarService.gI().addMapBlackBallWar(i, zone);
                case ConstMap.MAP_DOANH_TRAI ->
                    RedRibbonHQService.gI().addMapDoanhTrai(i, zone);
                case ConstMap.MAP_BAN_DO_KHO_BAU ->
                    TreasureUnderSeaService.gI().addMapBanDoKhoBau(i, zone);
                case ConstMap.MAP_CON_DUONG_RAN_DOC ->
                    SnakeWayService.gI().addMapConDuongRanDoc(i, zone);
                case ConstMap.MAP_KHI_GAS_HUY_DIET ->
                    DestronGasService.gI().addMapKhiGasHuyDiet(i, zone);
                case ConstMap.MAP_TAY_KARIN ->
                    SuperDivineWaterService.gI().addZone(zone);
                case ConstMap.MAP_MABU_14H ->
                    MajinBuu14HService.gI().addMapMaBu2H(i, zone);
            }
        }
    }

    public void initNpc(byte[] npcId, short[] npcX, short[] npcY) {
        for (int i = 0; i < npcId.length; i++) {
            this.npcs.add(NpcFactory.createNPC(this.mapId, 1, npcX[i], npcY[i], npcId[i]));
        }
    }

    public void addNpc(Npc npc) {
        this.npcs.add(npc);
    }

    public void run() {
        scheduler.scheduleAtFixedRate(() -> {
            for (Zone zone : this.zones) {
                try {
                    zone.update();
                } catch (Exception e) {
                    Logger.logException(Map.class, e, "Lỗi update map " + mapName + ", khu " + zone.zoneId);
                }
            }
        }, 0, 5000, TimeUnit.MILLISECONDS);
    }

    public void initMob(byte[] mobTemp, byte[] mobLevel, int[] mobHp, short[] mobX, short[] mobY) {
        for (int i = 0; i < mobTemp.length; i++) {
            int mobTempId = mobTemp[i];
            Template.MobTemplate temp = Manager.getMobTemplateByTemp(mobTempId);
            if (temp != null) {
                Mob mob = new Mob();
                mob.id = i;
                mob.tempId = mobTemp[i];
                mob.level = mobLevel[i];
                mob.point.setHpFull(mobHp[i]);
                mob.location.x = mobX[i];
                mob.location.y = mobY[i];
                mob.point.sethp(mob.point.getHpFull());
                mob.pDame = temp.percentDame;
                mob.pTiemNang = temp.percentTiemNang;
                mob.type = temp.type;
                mob.setTiemNang();
                for (Zone zone : this.zones) {
                    Mob mobZone;
                    switch (mob.tempId) {
                        case ConstMob.HIRUDEGARN ->
                            mobZone = new Hirudegarn(mob);
                        case ConstMob.VUA_BACH_TUOC ->
                            mobZone = new VuaBachTuoc(mob);
                        case ConstMob.ROBOT_BAO_VE ->
                            mobZone = new RobotBaoVe(mob);
                        case ConstMob.GAU_TUONG_CUOP ->
                            mobZone = new GauTuongCuop(mob);
                        case ConstMob.VOI_CHIN_NGA ->
                            mobZone = new VoiChinNga(mob);
                        case ConstMob.GA_CHIN_CUA ->
                            mobZone = new GaChinCua(mob);
                        case ConstMob.NGUA_CHIN_LMAO ->
                            mobZone = new NguaChinLmao(mob);
                        case ConstMob.PIANO ->
                            mobZone = new Piano(mob);
                        case ConstMob.MAY_DO_SUC_MANH ->
                            mobZone = new MayDoSucManh(mob);
                        default ->
                            mobZone = new Mob(mob);
                    }

                    mobZone.zone = zone;
                    zone.mobs.add(mobZone);
                }
            }
        }
    }

    public void initMob(List<Mob> mobs) {
        for (Zone zone : zones) {
            for (Mob m : mobs) {
                Mob mob = new Mob(m);
                mob.zone = zone;
                zone.mobs.add(mob);
            }
        }
    }

    private void initTrapMap() {
        for (Zone zone : zones) {
            TrapMap trap = null;
            switch (this.mapId) {
                case 135 -> {
                    trap = new TrapMap();
                    trap.x = 260;
                    trap.y = 960;
                    trap.w = 740;
                    trap.h = 72;
                    trap.effectId = 49; //xiên
                    zone.trapMaps.add(trap);
                }

            }
        }
    }

    private void initItem() {
        for (Zone zone : zones) {
            ItemMap itemMap = null;
            switch (this.mapId) {
                case 21 ->
                    itemMap = new ItemMap(zone, 74, 1, 633, 315, -1);
                case 22 ->
                    itemMap = new ItemMap(zone, 74, 1, 56, 315, -1);
                case 23 ->
                    itemMap = new ItemMap(zone, 74, 1, 633, 320, -1);
                case 42 ->
                    itemMap = new ItemMap(zone, 78, 1, 70, 288, -1);
                case 43 ->
                    itemMap = new ItemMap(zone, 78, 1, 70, 264, -1);
                case 44 ->
                    itemMap = new ItemMap(zone, 78, 1, 70, 288, -1);
                case 85 -> //1 sao đen
                    itemMap = new ItemMap(zone, 372, 1, 0, 0, -1);
                case 86 -> //2 sao đen
                    itemMap = new ItemMap(zone, 373, 1, 0, 0, -1);
                case 87 -> //3 sao đen
                    itemMap = new ItemMap(zone, 374, 1, 0, 0, -1);
                case 88 -> //4 sao đen
                    itemMap = new ItemMap(zone, 375, 1, 0, 0, -1);
                case 89 -> //5 sao đen
                    itemMap = new ItemMap(zone, 376, 1, 0, 0, -1);
                case 90 -> //6 sao đen
                    itemMap = new ItemMap(zone, 377, 1, 0, 0, -1);
                case 91 -> //7 sao đen
                    itemMap = new ItemMap(zone, 378, 1, 0, 0, -1);
            }
        }

    }

    public void initBoss() {
        for (Zone zone : zones) {
            short bossId = -1;
            switch (this.mapId) {
                case 111 ->
                    bossId = BossID.TAU_PAY_PAY_DONG_NAM_KARIN;
                case 114 ->
                    bossId = BossID.DRABURA;
                case 115 ->
                    bossId = BossID.BUI_BUI;
                case 117 ->
                    bossId = BossID.BUI_BUI_2;
                case 118 ->
                    bossId = BossID.YA_CON;
                case 119 ->
                    bossId = BossID.DRABURA_2;
                case 120 ->
                    bossId = BossID.MABU_12H;
                case 127 ->
                    bossId = BossID.MABU;
                case 128 ->
                    bossId = BossID.SUPERBU;
                case 131 ->
                    bossId = BossID.TAN_BINH_5;
                case 132 ->
                    bossId = BossID.CHIEN_BINH_5;
                case 133 ->
                    bossId = BossID.DOI_TRUONG_5;
            }
            if (bossId != -1) {
                Boss boss = BossManager.gI().createBoss(bossId);
                boss.zoneFinal = zone;
                boss.joinMapByZone(zone);
            }
        }
    }

    public short mapIdNextMabu(short mapId) {
        return switch (mapId) {
            case 114 ->
                115;
            case 115 ->
                117;
            case 117 ->
                118;
            case 118 ->
                119;
            case 119 ->
                120;
            default ->
                -1;
        };
    }

    public Npc getNpc(Player player, int tempId) {
        for (Npc npc : npcs) {
            if (npc.tempId == tempId && (MapService.gI().isMapBlackBallWar(mapId) || Util.getDistance(player, npc) <= 60)) {
                return npc;
            }
        }
        return null;
    }

    public record Position(int x, int y) {}

    public boolean isInside(int x, int y) {
        return x >= 0 && x < mapWidth && y >= 0 && y < mapHeight;
    }

    public boolean isEmptyTile(int x, int y) {
        return isInside(x, y) && tileAt(x / SIZE, y / SIZE) == T_EMPTY;
    }

    public boolean isPlayablePosition(int x, int y) {
        if (mapWidth == 0 || mapHeight == 0) {
            return true;
        }
        if (!isInside(x, y)) {
            return false;
        }
        // On sky maps falling below the platform is part of the native exit.
        if (!hasSurface || mapId == 45 || mapId == 46 || mapId == 48) {
            return true;
        }
        int columnIndex = x / SIZE;
        if (isEdgeWall(columnIndex)) {
            columnIndex = Math.max(1, Math.min(columnIndex, surfaces.length - 2));
        }
        int[] column = surfaces[columnIndex];
        if (column.length > 0 ? y < column[column.length - 1] + SIZE : y < mapHeight - 2 * SIZE) {
            return true;
        }
        if (y / SIZE < walkableRows && isTop(columnIndex, y / SIZE)) {
            return true;
        }
        return hasWaypointAt(x, y);
    }

    public boolean hasWaypointAt(int x, int y) {
        for (WayPoint waypoint : wayPoints) {
            if (x >= waypoint.minX && x <= waypoint.maxX && y >= waypoint.minY && y <= waypoint.maxY) {
                return true;
            }
        }
        return false;
    }

    public Position recoverPosition(int x, int y) {
        if (isPlayablePosition(x, y)) {
            return new Position(x, y);
        }
        int safeX = Math.max(0, Math.min(x, mapWidth - 1));
        if (mapWidth > 2 * SIZE && (x != safeX || isEdgeWall(safeX / SIZE))) {
            safeX = Math.max(SIZE, Math.min(safeX, mapWidth - SIZE - 1));
        }
        int safeY = Math.max(0, Math.min(y, mapHeight - 1));
        if (y < mapHeight && isPlayablePosition(safeX, safeY)) {
            return new Position(safeX, safeY);
        }
        return groundPosition(safeX, safeY);
    }

    /** Finds a landable tile at or below a point, returning -1 for a void. */
    public int findGroundY(int x, int fromY) {
        if (x < 0 || x >= mapWidth || fromY >= mapHeight) {
            return NO_GROUND;
        }
        int[] column = surfaces[x / SIZE];
        int at = Arrays.binarySearch(column, Math.max(0, fromY));
        at = at >= 0 ? at : -at - 1;
        return at < column.length ? column[at] : NO_GROUND;
    }

    /** Places an actor on a nearby surface for an intentional grounded spawn or move. */
    public Position groundPosition(int x, int y) {
        if (mapWidth == 0 || mapHeight == 0) {
            return new Position(x, y);
        }
        int safeX = Math.max(0, Math.min(x, mapWidth - 1));
        int safeY = Math.max(0, Math.min(y, mapHeight - 1));
        int column = safeX / SIZE;
        int groundY = isEdgeWall(column) ? NO_GROUND : nearbyGroundY(safeX, safeY);
        if (groundY != NO_GROUND) {
            return new Position(safeX, groundY);
        }
        for (int offset = 1; offset < surfaces.length; offset++) {
            int left = column - offset;
            int right = column + offset;
            if (left >= 0 && surfaces[left].length > 0 && !isEdgeWall(left)) {
                int landX = left * SIZE + SIZE / 2;
                return new Position(landX, nearbyGroundY(landX, safeY));
            }
            if (right < surfaces.length && surfaces[right].length > 0 && !isEdgeWall(right)) {
                int landX = right * SIZE + SIZE / 2;
                return new Position(landX, nearbyGroundY(landX, safeY));
            }
        }
        return new Position(safeX, safeY);
    }

    public int yPhysicInTop(int x, int y) {
        if (!isInside(x, y)) {
            return y;
        }
        int column = x / SIZE;
        int row = y / SIZE;
        if (isTop(column, row)) {
            return y;
        }
        for (int i = row + 1; i < tileMap.length; i++) {
            if (isTop(column, i)) {
                return i * SIZE;
            }
        }
        return y;
    }

    private int nearbyGroundY(int x, int y) {
        int groundY = findGroundY(x, y);
        if (groundY != NO_GROUND) {
            return groundY;
        }
        int[] column = surfaces[x / SIZE];
        return column.length == 0 ? NO_GROUND : column[column.length - 1];
    }

    private boolean isEdgeWall(int column) {
        int[] tiles = surfaces[column];
        return surfaces.length > 2 && (column == 0 || column == surfaces.length - 1)
                && tiles.length == 1 && tiles[0] == 0;
    }

    private int countWalkableRows(int columns) {
        int height = tileMap.length;
        // A uniform solid closing row is part of the map border. Keep real floors in the rows above it.
        if (height > 2 && columns > 2 && tileMap[height - 1] != null
                && tileMap[height - 1].length == columns
                && isTop(0, height - 1)
                && Arrays.stream(tileMap[height - 1]).allMatch(tile -> tile == tileMap[height - 1][0])) {
            return height - 1;
        }
        return height;
    }

    private int[][] indexSurfaces(int columns) {
        int[][] byColumn = new int[columns][];
        int[] column = new int[walkableRows];
        for (int x = 0; x < columns; x++) {
            int size = 0;
            for (int y = 0; y < walkableRows; y++) {
                if (isTop(x, y) && (y == 0 || !isTop(x, y - 1))) {
                    column[size++] = y * SIZE;
                }
            }
            byColumn[x] = Arrays.copyOf(column, size);
        }
        return byColumn;
    }

    private boolean isTop(int column, int row) {
        int tile = tileAt(column, row);
        return tile >= 0 && topTileIds[tile];
    }

    private int tileAt(int column, int row) {
        int[] tiles = tileMap[row];
        return tiles != null && column < tiles.length ? tiles[column] & 0xff : -1;
    }
}
