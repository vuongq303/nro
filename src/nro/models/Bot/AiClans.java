package nro.models.Bot;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import nro.models.clan.Clan;
import nro.models.clan.ClanMember;
import nro.models.clan.ClanMessage;
import nro.models.consts.ConstNpc;
import nro.models.consts.ConstTask;
import nro.models.item.Item;
import nro.models.map.service.NpcManager;
import nro.models.network.Message;
import nro.models.npc.Npc;
import nro.models.npc_list.DrDrief;
import nro.models.npc_list.QuyLaoKame;
import nro.models.player.Player;
import nro.models.player_system.Template.FlagBag;
import nro.models.server.Client;
import nro.models.server.Manager;
import nro.models.services.ClanService;
import nro.models.services.FlagBagService;
import nro.models.services.InventoryService;
import nro.models.services.TaskService;
import nro.models.task.ClanTask;
import nro.models.utils.Logger;
import nro.models.utils.Util;

public final class AiClans {

    private static final int CLAN_TASK_MAP = 153;
    private static final int EARTH_MENTOR_MAP = 5;
    private static final int NPC_DISTANCE = 60;
    private static final long TASK_ATTEMPT_MS = 180_000;
    private static final long TASK_RETRY_MS = 120_000;
    private static final int ASK_PEA_COOLDOWN_MS = 5 * 60 * 1000;
    private static final byte CREATE_CLAN_PACKET = -46;
    private static final byte CLAN_MESSAGE_PACKET = -51;
    private static final byte DONATE_PEA_PACKET = -54;
    private static final byte CLAN_INVITE_PACKET = -57;
    private static final byte ACCEPT_CREATE = 2;
    private static final byte OFFER_INVITE = 0;
    private static final byte ACCEPT_INVITE = 1;
    private static final byte ASK_FOR_PEA = 1;
    private static final int PEA_TYPE = 6;

    private final Map<Long, Long> nextAction = new HashMap<>();
    private final Set<Long> knownAiMembers = new HashSet<>();
    private final Map<Long, TaskAttempt> taskAttempts = new HashMap<>();
    private final AiProgression progression = new AiProgression();

    public void update(Player actor, List<? extends Player> cohort) {
        if (!isActiveAi(actor) || !cohort.contains(actor)) {
            return;
        }
        long now = System.currentTimeMillis();
        if (now < nextAction.getOrDefault(actor.id, 0L)) {
            return;
        }
        nextAction.put(actor.id, now + ThreadLocalRandom.current().nextLong(45_000, 90_000));
        for (Player peer : cohort) {
            if (isActiveAi(peer)) {
                knownAiMembers.add(peer.id);
            }
        }
        if (actor.isDie() || !canJoinClan(actor)) {
            return;
        }
        if (actor.clan == null) {
            for (Player leader : cohort) {
                Clan clan = leader.clan;
                if (clan != null && clan.isLeader(leader) && isActiveAi(leader)
                        && clan.getCurrMembers() < clan.maxMember && isAiOnly(clan)) {
                    joinClan(actor, leader);
                    return;
                }
            }
            createClan(actor);
            return;
        }
        if (actor.clanMember != null && isAiOnly(actor.clan)) {
            sharePeas(actor, cohort, now);
        }
    }

    public boolean task(Player actor, AiCombat combat) {
        if (!isActiveAi(actor) || !canJoinClan(actor) || actor.isDie() || actor.pvp != null
                || actor.clan == null || actor.clanMember == null || !isAiOnly(actor.clan)
                || TaskService.gI().getIdTask(actor) < ConstTask.TASK_13_0) {
            return false;
        }
        ClanTask task = actor.playerTask.clanTask;
        if (task == null || Manager.CLAN_TASKS_TEMPLATE.isEmpty()) {
            return false;
        }
        boolean needsBrief = task.template == null
                ? task.leftTask > 0 || Util.isAfterMidnight(task.receivedTime) : task.isDone();
        int currentMap = actor.zone.map.mapId;
        if (!needsBrief && task.template == null && currentMap != CLAN_TASK_MAP) {
            return false;
        }
        long now = System.currentTimeMillis();
        TaskAttempt attempt = taskAttempts.get(actor.id);
        int taskId = task.template == null ? -1 : task.template.id;
        if (attempt == null || attempt.taskId != taskId || attempt.count != task.count) {
            attempt = new TaskAttempt(taskId, task.count, now + TASK_ATTEMPT_MS, now);
            taskAttempts.put(actor.id, attempt);
        }
        if (now < attempt.retryAt) {
            return false;
        }
        if (now < attempt.until && followClanTask(actor, combat, taskId, needsBrief, currentMap)) {
            return true;
        }
        taskAttempts.put(actor.id, new TaskAttempt(taskId, task.count,
                now + TASK_RETRY_MS + TASK_ATTEMPT_MS, now + TASK_RETRY_MS));
        return false;
    }

    private boolean followClanTask(Player actor, AiCombat combat, int taskId, boolean needsBrief, int currentMap) {
        if (currentMap == CLAN_TASK_MAP) {
            Npc brief = NpcManager.getByIdAndMap(ConstNpc.DR_DRIEF, CLAN_TASK_MAP);
            if (!(brief instanceof DrDrief)) {
                return false;
            }
            if (Util.getDistance(actor, brief) > NPC_DISTANCE) {
                return combat.moveTo(brief.cx, brief.cy, NPC_DISTANCE);
            }
            if (needsBrief) {
                return handleClanTask(actor);
            }
            actor.idMark.setIndexMenu(-1);
            brief.openBaseMenu(actor);
            if (actor.idMark.getIndexMenu() == ConstNpc.BASE_MENU) {
                brief.confirmMenu(actor, actor.clan.isLeader(actor) ? 2 : 1);
            }
            return actor.zone.map.mapId != currentMap;
        }
        if (!needsBrief) {
            return progression.clanHunt(actor, combat, taskId);
        }
        if (currentMap != EARTH_MENTOR_MAP) {
            return combat.travelTo(EARTH_MENTOR_MAP);
        }
        Npc mentor = NpcManager.getByIdAndMap(ConstNpc.QUY_LAO_KAME, EARTH_MENTOR_MAP);
        if (!(mentor instanceof QuyLaoKame) || actor.canReward) {
            return false;
        }
        if (Util.getDistance(actor, mentor) > NPC_DISTANCE) {
            return combat.moveTo(mentor.cx, mentor.cy, NPC_DISTANCE);
        }
        int mainTask = TaskService.gI().getIdTask(actor);
        actor.idMark.setIndexMenu(-1);
        mentor.openBaseMenu(actor);
        if (actor.idMark.getIndexMenu() == ConstNpc.BASE_MENU) {
            mentor.confirmMenu(actor, 0);
            if (actor.idMark.getIndexMenu() == 0) {
                mentor.confirmMenu(actor, 2);
            }
        }
        return actor.zone.map.mapId != currentMap || TaskService.gI().getIdTask(actor) != mainTask;
    }

    private static boolean isActiveAi(Player player) {
        return player != null && player.getSession() instanceof AiPlayerSession
                && player.zone != null && !player.beforeDispose && Client.gI().getPlayer(player.id) == player;
    }

    private static boolean canJoinClan(Player player) {
        return !player.idMark.isHoldBlackBall() && TaskService.gI().getIdTask(player) >= ConstTask.TASK_10_0;
    }

    private boolean isAiOnly(Clan clan) {
        for (ClanMember member : clan.getMembers()) {
            Player online = Client.gI().getPlayer(member.id);
            if (!knownAiMembers.contains((long) member.id)
                    || online != null && !(online.getSession() instanceof AiPlayerSession)) {
                return false;
            }
        }
        return !clan.getMembers().isEmpty();
    }

    private static void createClan(Player founder) {
        FlagBag flag = FlagBagService.gI().getFlagBag(Math.floorMod(founder.id, 9));
        if (!canBuyFlag(founder, flag)) {
            flag = FlagBagService.gI().getFlagsForChooseClan().stream()
                    .filter(choice -> canBuyFlag(founder, choice))
                    .findFirst().orElse(null);
        }
        if (flag == null) {
            return;
        }
        String name = "Đội Vệ Binh " + founder.id;
        Message output = new Message(CREATE_CLAN_PACKET);
        try {
            output.writer().writeByte(ACCEPT_CREATE);
            output.writer().writeByte(flag.id);
            output.writer().writeUTF(name);
            clanAction(founder, CREATE_CLAN_PACKET, output.getData());
        } catch (IOException error) {
            Logger.logException(AiClans.class, error);
        } finally {
            output.cleanup();
        }
        if (founder.clan != null) {
            ClanService.gI().sendClanId(founder);
            AiPlayerRepository.save(founder);
        }
    }

    private static boolean canBuyFlag(Player founder, FlagBag flag) {
        return flag != null && founder.inventory.gold >= flag.gold && founder.inventory.gem >= flag.gem;
    }

    private static void joinClan(Player member, Player leader) {
        Clan clan = leader.clan;
        clanAction(leader, CLAN_INVITE_PACKET,
                ByteBuffer.allocate(5).put(OFFER_INVITE).putInt((int) member.id).array());
        clanAction(member, CLAN_INVITE_PACKET,
                ByteBuffer.allocate(5).put(ACCEPT_INVITE).putInt(clan.id).array());
        if (member.clan == clan) {
            AiPlayerRepository.save(member);
            // Native progression can advance the clan-joining quest for either member.
            AiPlayerRepository.save(leader);
        }
    }

    private static boolean handleClanTask(Player player) {
        if (player.zone.map.mapId != CLAN_TASK_MAP || Manager.CLAN_TASKS_TEMPLATE.isEmpty()) {
            return false;
        }
        ClanTask task = player.playerTask.clanTask;
        if (task.template != null && !task.isDone()) {
            return false;
        }
        for (Npc npc : player.zone.map.npcs) {
            if (npc instanceof DrDrief && Util.getDistance(player, npc) <= NPC_DISTANCE) {
                boolean completed = task.template != null;
                player.idMark.setIndexMenu(-1);
                npc.openBaseMenu(player);
                if (player.idMark.getIndexMenu() != ConstNpc.BASE_MENU) {
                    return false;
                }
                npc.confirmMenu(player, player.clan.isLeader(player) ? 1 : 0);
                if (completed && player.idMark.getIndexMenu() == ConstNpc.MENU_CLAN_TASK) {
                    npc.confirmMenu(player, 0);
                }
                if (completed != (task.template != null)) {
                    if (completed) {
                        player.clan.update();
                    }
                    AiPlayerRepository.save(player);
                    return true;
                }
                return false;
            }
        }
        return false;
    }

    private static void sharePeas(Player actor, List<? extends Player> cohort, long now) {
        Clan clan = actor.clan;
        if (hasBoxPea(actor)) {
            for (ClanMessage request : clan.getCurrClanMessages()) {
                if (request.type == ASK_FOR_PEA && request.playerId != actor.id
                        && request.receiveDonate < request.maxDonate) {
                    Player recipient = Client.gI().getPlayer(request.playerId);
                    if (isActiveAi(recipient) && cohort.contains(recipient) && recipient.clan == clan
                            && InventoryService.gI().getCountEmptyBag(recipient) > 0) {
                        int before = request.receiveDonate;
                        clanAction(actor, DONATE_PEA_PACKET, ByteBuffer.allocate(4).putInt(request.id).array());
                        if (request.receiveDonate > before) {
                            AiPlayerRepository.save(actor);
                            AiPlayerRepository.save(recipient);
                        }
                        return;
                    }
                }
            }
        }
        if (now - actor.clanMember.timeAskPea <= ASK_PEA_COOLDOWN_MS
                || InventoryService.gI().getCountEmptyBag(actor) == 0 || !needsPeas(actor)) {
            return;
        }
        for (Player other : cohort) {
            if (other != actor && other.clan == clan && isActiveAi(other) && hasBoxPea(other)) {
                clanAction(actor, CLAN_MESSAGE_PACKET, new byte[]{ASK_FOR_PEA});
                clan.update();
                return;
            }
        }
    }

    private static boolean hasBoxPea(Player player) {
        for (Item item : player.inventory.itemsBox) {
            if (item.isNotNullItem() && item.template.type == PEA_TYPE) {
                return item.quantity > 0;
            }
        }
        return false;
    }

    private static boolean needsPeas(Player player) {
        int peas = 0;
        for (Item item : player.inventory.itemsBag) {
            if (item.isNotNullItem() && item.template.type == PEA_TYPE) {
                if (item.quantity > 2 - peas) {
                    return false;
                }
                peas += item.quantity;
            }
        }
        return true;
    }

    private static void clanAction(Player player, byte command, byte[] payload) {
        ClanService service = ClanService.gI();
        Message input = new Message(command, payload);
        try {
            switch (command) {
                case CREATE_CLAN_PACKET -> service.getClan(player, input);
                case CLAN_INVITE_PACKET -> service.clanInvite(player, input);
                case DONATE_PEA_PACKET -> service.clanDonate(player, input);
                case CLAN_MESSAGE_PACKET -> service.clanMessage(player, input);
                default -> throw new IllegalArgumentException("Unsupported clan action: " + command);
            }
        } finally {
            input.cleanup();
        }
    }

    private record TaskAttempt(int taskId, int count, long until, long retryAt) {
    }
}
