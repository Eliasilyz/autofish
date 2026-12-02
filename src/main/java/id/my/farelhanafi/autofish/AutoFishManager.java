package id.my.farelhanafi.autofish;

import id.my.farelhanafi.autofish.mixin.FishingHookAccessor;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/** Semua method dipanggil dari server thread. */
public final class AutoFishManager {
    private static final int REEL_DELAY = 6;    // tick setelah gigitan
    private static final int RECAST_DELAY = 20; // tick setelah tarik
    private static final int DEBOUNCE = 10;     // abaikan input ganda (touch / Bedrock)
    private static final int MIN_DURABILITY = 2;

    private enum State { WAITING, REELING, RECASTING }

    private static final class Session {
        final ServerPlayer player;
        final InteractionHand hand;
        final int slot;
        State state = State.WAITING;
        int timer;
        int debounce = DEBOUNCE;

        Session(ServerPlayer player, InteractionHand hand) {
            this.player = player;
            this.hand = hand;
            this.slot = player.getInventory().getSelectedSlot();
        }
    }

    private static final Map<UUID, Session> SESSIONS = new HashMap<>();
    private static boolean automated;

    private AutoFishManager() {}

    /** @return false jika pemakaian joran harus dibatalkan. */
    public static boolean onRodUse(ServerPlayer player, InteractionHand hand) {
        if (automated) return true;

        Session session = SESSIONS.get(player.getUUID());
        if (session != null && session.player == player) {
            if (session.debounce > 0) return false;
            // Input manual saat sesi aktif = berhenti.
            SESSIONS.remove(player.getUUID());
            notify(player, "§cAutoFish OFF");
            // Saat jeda recast, jangan lempar lagi dari klik "stop" ini.
            return player.fishing != null;
        }

        if (player.fishing == null && player.isShiftKeyDown()) {
            SESSIONS.put(player.getUUID(), new Session(player, hand));
            notify(player, "§aAutoFish ON §7(klik joran lagi untuk berhenti)");
        }
        return true;
    }

    public static void tick(MinecraftServer server) {
        Iterator<Map.Entry<UUID, Session>> it = SESSIONS.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Session> entry = it.next();
            Session s = entry.getValue();
            // Instance berbeda = disconnect, respawn, atau server lain.
            if (server.getPlayerList().getPlayer(entry.getKey()) != s.player) {
                it.remove();
                continue;
            }
            String stop = update(s);
            if (stop != null) {
                it.remove();
                notify(s.player, "§cAutoFish OFF: " + stop);
            }
        }
    }

    /** @return alasan berhenti, atau null untuk lanjut. */
    private static String update(Session s) {
        ServerPlayer player = s.player;
        if (s.debounce > 0) s.debounce--;
        if (!player.isAlive()) return "mati";

        if (s.hand == InteractionHand.MAIN_HAND && player.getInventory().getSelectedSlot() != s.slot) {
            return "ganti item";
        }
        ItemStack rod = player.getItemInHand(s.hand);
        if (!(rod.getItem() instanceof FishingRodItem)) return "joran tidak dipegang";

        switch (s.state) {
            case WAITING -> {
                if (player.fishing == null) return "kail hilang";
                if (((FishingHookAccessor) player.fishing).autofish$getNibble() > 0) {
                    s.state = State.REELING;
                    s.timer = REEL_DELAY;
                }
            }
            case REELING -> {
                if (--s.timer > 0) return null;
                if (player.fishing == null) return "kail hilang";
                useRod(s, rod);
                s.state = State.RECASTING;
                s.timer = RECAST_DELAY;
            }
            case RECASTING -> {
                if (--s.timer > 0) return null;
                if (rod.isDamageableItem() && rod.getMaxDamage() - rod.getDamageValue() <= MIN_DURABILITY) {
                    return "joran hampir rusak";
                }
                useRod(s, rod);
                if (player.fishing == null) return "gagal melempar";
                s.state = State.WAITING;
            }
        }
        return null;
    }

    /** Lewat jalur vanilla, jadi loot, XP, enchant, dan durability tetap normal. */
    private static void useRod(Session s, ItemStack rod) {
        automated = true;
        try {
            s.player.gameMode.useItem(s.player, s.player.level(), rod, s.hand);
            s.debounce = DEBOUNCE;
        } finally {
            automated = false;
        }
    }

    private static void notify(ServerPlayer player, String text) {
        player.sendOverlayMessage(Component.literal(text));
    }
}