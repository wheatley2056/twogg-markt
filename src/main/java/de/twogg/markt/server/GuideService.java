package de.twogg.markt.server;

import de.twogg.markt.MarktRuntime;
import de.twogg.markt.content.guide.GuideBook;
import de.twogg.markt.net.Screens;
import de.twogg.markt.net.Views;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

/**
 * Markt-Handbuch auf dem Server: beim ersten Betreten verteilen (einmal pro Spieler, abschaltbar:
 * {@code guide.giveOnJoin}) und beim Rechtsklick die Ansicht mit den Werten schicken.
 */
public final class GuideService {

    private GuideService() {
    }

    /** Buch beim Client öffnen (mit den Werten aus der Config); Rechtsklick mit dem Item ({@link GuideBook#init}). */
    public static void open(ServerPlayer p) {
        if (!Send.canOpen(p)) {
            return;
        }
        Views.View v = Send.base(p, Screens.HANDBUCH, "", false);
        v.guide = GuideBook.values(MarktRuntime.config());
        Send.send(p, v);
        p.level().playSound(null, p.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 0.8f, 1f);
    }

    public static void join(ServerPlayer p) {
        if (!MarktRuntime.config().guide.giveOnJoin) {
            return;
        }
        String id = p.getUUID().toString();
        if (!MarktRuntime.data().guideGiven.add(id)) {
            return;
        }
        MarktRuntime.markDirty();
        GuideBook.give(p);
        p.sendSystemMessage(Component.literal("Willkommen! Das ").withStyle(ChatFormatting.GRAY)
                .append(Component.literal("Markt-Handbuch").withStyle(ChatFormatting.GOLD))
                .append(Component.literal(" liegt in deinem Inventar – Rechtsklick zum Lesen, jederzeit neu mit /markt handbuch.")
                        .withStyle(ChatFormatting.GRAY)));
    }
}
