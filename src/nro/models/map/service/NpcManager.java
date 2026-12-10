package nro.models.map.service;

import nro.models.consts.ConstNpc;
import nro.models.consts.ConstTask;
import nro.models.npc.Npc;
import nro.models.map.Map;
import nro.models.player.Player;
import nro.models.server.Manager;
import nro.models.services.TaskService;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public class NpcManager {

    public static Npc getByIdAndMap(int id, int mapId) {
        for (Npc npc : Manager.NPCS) {
            if (npc.tempId == id && npc.mapId == mapId) {
                return npc;
            }
        }
        return null;
    }

    public static Npc getNpc(byte tempId) {
        for (Npc npc : Manager.NPCS) {
            if (npc.tempId == tempId) {
                return npc;
            }
        }
        return null;
    }

    public static List<Npc> getNpcsByMapPlayer(Player player) {
        return getNpcsByMapPlayer(player, player.zone == null ? null : player.zone.map);
    }

    public static List<Npc> getNpcsByMapPlayer(Player player, Map map) {
        List<Npc> list = new ArrayList<>();
        if (map == null) {
            return list;
        }
        for (Npc npc : map.npcs) {
            if (npc.tempId == ConstNpc.QUA_TRUNG && player.mabuEgg == null && map.mapId == 21 + player.gender) {
                continue;
            }
            if (npc.tempId == ConstNpc.DUA_HAU && player.DuaHauEgg == null && map.mapId == 21 + player.gender) {
                continue;
            }
            if (npc.tempId == ConstNpc.CALICK && TaskService.gI().getIdTask(player) < ConstTask.TASK_21_0) {
                continue;
            }
            if (npc.tempId == ConstNpc.QUOC_VUONG && player.nPoint.power < 17_000_000_000L) {
                continue;
            }
            list.add(npc);
        }
        return list;
    }
}
