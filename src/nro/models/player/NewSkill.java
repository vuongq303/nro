package nro.models.player;

import nro.models.item.Item;
import nro.models.map.Zone;
import nro.models.mob.Mob;
import nro.models.skill.Skill;
import nro.models.services.SkillService;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 *
 * @author By Mr Blue
 *
 */
public class NewSkill {

    public static final int TIME_GONG = 2000;
    public static final int TIME_END_24_25 = 3000;
    public static final int TIME_END_26 = 11000;
    private static final int CAST_TICK_MS = 250;
    private static final ScheduledThreadPoolExecutor CASTS = createCastExecutor();

    private Player player;
    private Zone castZone;
    private ScheduledFuture<?> castTask;

    public NewSkill(Player player) {
        this.player = player;
        this.playersTaget = new ArrayList<>();
        this.mobsTaget = new ArrayList<>();
    }

    public Skill skillSelect;

    public byte dir;

    public short _xPlayer;

    public short _yPlayer;

    public short _xObjTaget;

    public short _yObjTaget;

    public List<Player> playersTaget;

    public List<Mob> mobsTaget;

    public volatile boolean isStartSkillSpecial;

    public byte stepSkillSpecial;

    public byte typePaint;

    public byte typeItem;

    public long lastTimeSkillSpecial;

    public byte getTypePaint() {
        int index = player.isPet ? 8 : 10;
        if (player.inventory.itemsBody.size() > index) {
            Item item = player.inventory.itemsBody.get(index);
            if (item != null && item.isNotNullItem()) {
                int itemId = item.template.id;
                if (itemId == 1044 || itemId == 1211 || itemId == 1212) {
                    return 2;
                }
                if (itemId == 1278 || itemId == 1279 || itemId == 1280) {
                    return 3;
                }
            }
        }
        return 0;
    }

    public byte getTypeItem() {
        int index = player.isPet ? 8 : 10;
        if (player.inventory.itemsBody.size() > index) {
            Item item = player.inventory.itemsBody.get(index);
            if (item != null && item.isNotNullItem()) {
                if (item.template.id == 1279 && player.gender == 1) {
                    return 2;
                }
                return 1;
            }
        }
        return 0;
    }

    private static ScheduledThreadPoolExecutor createCastExecutor() {
        int workerCount = Math.min(4, Math.max(2, Runtime.getRuntime().availableProcessors()));
        ScheduledThreadPoolExecutor result = new ScheduledThreadPoolExecutor(workerCount, task -> {
            Thread worker = new Thread(task, "Skill casting");
            worker.setDaemon(true);
            return worker;
        });
        result.setRemoveOnCancelPolicy(true);
        return result;
    }

    public static void scheduleCompletion(Runnable completion, int delayMs) {
        CASTS.schedule(completion, delayMs, TimeUnit.MILLISECONDS);
    }

    private synchronized void update() {
        if (!isStartSkillSpecial) {
            return;
        }
        if (player == null || player.beforeDispose || player.zone != castZone) {
            closeSkillSpecial();
            return;
        }
        SkillService.gI().updateSkillSpecial(player);
    }

    public synchronized boolean setSkillSpecial(byte dir, short _xPlayer, short _yPlayer, short _xObjTaget, short _yObjTaget) {
        if (player == null || player.beforeDispose || player.zone == null || player.playerSkill == null
                || player.playerSkill.skillSelect == null || player.playerSkill.skillSelect.template == null
                || isStartSkillSpecial || player.effectSkill != null && player.effectSkill.isUseMafuba) {
            return false;
        }
        playersTaget.clear();
        mobsTaget.clear();
        if (player.itemTime != null && player.itemTime.isUseNCD) {
            typeItem = 2;
        } else {
            typeItem = 0;
        }
        this.skillSelect = this.player.playerSkill.skillSelect;
        if (this.player.isPl() && skillSelect.currLevel < 1000) {
            skillSelect.currLevel++;
            SkillService.gI().sendCurrLevelSpecial(player, skillSelect);
        }
        this.dir = dir;
        this._xPlayer = _xPlayer;
        this._yPlayer = _yPlayer;

        int length = _xObjTaget - _xPlayer;
        int dx = dir * (skillSelect.point + 400);
        if (skillSelect.template.id != Skill.MA_PHONG_BA) {
            if (Math.abs(dx) < Math.abs(length) || Math.abs(length) < 100) {
                this._xObjTaget = (short) dx;
            } else {
                this._xObjTaget = (short) length;
            }
        } else {
            this._xObjTaget = 75;
        }
        this._xObjTaget = (short) skillSelect.rangeX(Math.min(Short.MAX_VALUE, Math.abs(this._xObjTaget)));
        this._yObjTaget = (short) skillSelect.rangeY(Math.min(Short.MAX_VALUE, Math.abs(_yObjTaget)));
        this.isStartSkillSpecial = true;
        this.stepSkillSpecial = 0;
        this.lastTimeSkillSpecial = System.currentTimeMillis();
        this.castZone = player.zone;
        this.castTask = CASTS.scheduleWithFixedDelay(this::update, CAST_TICK_MS, CAST_TICK_MS, TimeUnit.MILLISECONDS);
        return true;
    }

    public boolean isCastInCurrentZone() {
        return player != null && castZone != null && player.zone == castZone;
    }

    public void sonPhiPhai() {
        if (player.isAdmin()) {
            typePaint = -1;
        }
    }

    public synchronized void closeSkillSpecial() {
        this.isStartSkillSpecial = false;
        this.stepSkillSpecial = 0;
        this.playersTaget.clear();
        this.mobsTaget.clear();
        if (this.castTask != null) {
            this.castTask.cancel(false);
            this.castTask = null;
        }
    }

    public synchronized void dispose() {
        closeSkillSpecial();
        this.castZone = null;
        this.player = null;
        this.skillSelect = null;
    }

}
