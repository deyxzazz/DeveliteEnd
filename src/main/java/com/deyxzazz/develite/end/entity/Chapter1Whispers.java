package com.deyxzazz.develite.end.entity;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;

public final class Chapter1Whispers {
    private static final List<String> LINES = List.of(
            "Ifmmp?",
            "Ep Zpv Tff Nj?",
            "Cfi joe zpv.",
            "Epso 0: cpz xibu ibqqfofe up sppn 04?",
            "Opup xjuipvu nf.",
            "Uif epps xbt mpdlfe gspn uif jotjef.",
            "Epo'u uvso bspvoe."
    );

    private static final List<String> COOP_LINES = List.of(
            "Ifmmp? Xifsf jt uif puifs pof?",
            "Zpv bsf xbuljoh uif uijoh jo sppn 04.",
            "Ep opu usvtu uif pof cfijoe zpv.",
            "Uxp qfpqmf dbnf jo. Pof mfgu."
    );

    private static final List<String> FAKE_NAMES = List.of(
            "nobody",
            "room_04",
            "guest_00",
            "echo",
            "deyxzazz?"
    );

    private static final List<String> FAKE_ERRORS = List.of(
            "No player found",
            "No entity was found",
            "Failed to load chunk [0, 4] in develite-end:chapter_1_memory",
            "Error generating module: ROOM_04 already occupied",
            "Warning: player count mismatch (expected 1, found 0)",
            "Chunk saved with unexpected entity state"
    );

    private static final Map<ResourceKey<Level>, Integer> COOLDOWNS = new ConcurrentHashMap<>();

    private Chapter1Whispers() {
    }

    public static void clearPlayer(final UUID playerId) {
        // Оставлено для совместимости с вызовами очистки в DeveliteEnd.
    }

    public static void clearLevel(final ServerLevel level) {
        if (level != null) {
            COOLDOWNS.remove(level.dimension());
        }
    }

    public static void sendNow(final ServerLevel level) {
        List<ServerPlayer> players = level.players().stream()
                .filter(ServerPlayer::isAlive)
                .toList();
        if (players.isEmpty()) {
            return;
        }
        COOLDOWNS.put(level.dimension(), 0);
        tickLevel(level);
    }

    public static void tickLevel(final ServerLevel level) {
        List<ServerPlayer> players = level.players().stream()
                .filter(ServerPlayer::isAlive)
                .toList();

        if (players.isEmpty()) {
            clearLevel(level);
            return;
        }

        int cd = COOLDOWNS.getOrDefault(level.dimension(), 1200) - 1;
        if (cd > 0) {
            COOLDOWNS.put(level.dimension(), cd);
            return;
        }

        RandomSource random = level.getRandom();
        COOLDOWNS.put(level.dimension(), 1400 + random.nextInt(1800)); // ~70-160 сек

        int roll = random.nextInt(100);
        Component msg;

        if (roll < 35) {
            // Фейковые ошибки в стиле ванильных команд / консоли
            String error = FAKE_ERRORS.get(random.nextInt(FAKE_ERRORS.size()));
            msg = Component.literal(error).withStyle(ChatFormatting.RED);
        } else if (players.size() > 1 && roll < 65) {
            // Кооп-мимикрия
            ServerPlayer mimic = players.get(random.nextInt(players.size()));
            String sender = random.nextBoolean() ? mimic.getName().getString() : shiftCaesar(mimic.getName().getString());
            String line = COOP_LINES.get(random.nextInt(COOP_LINES.size()));
            msg = Component.literal("<" + sender + "> ")
                    .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC)
                    .append(Component.literal(line).withStyle(ChatFormatting.GRAY));
        } else {
            // Обычный Caesar-шёпот
            String sender = FAKE_NAMES.get(random.nextInt(FAKE_NAMES.size()));
            String line = LINES.get(random.nextInt(LINES.size()));
            msg = Component.literal("<" + sender + "> ")
                    .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC)
                    .append(Component.literal(line).withStyle(ChatFormatting.GRAY));
        }

        for (ServerPlayer player : players) {
            player.sendSystemMessage(msg, false);
        }
    }

    private static String shiftCaesar(final String input) {
        StringBuilder out = new StringBuilder(input.length());
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            if (c >= 'a' && c <= 'z') {
                out.append((char) ('a' + (c - 'a' + 1) % 26));
            } else if (c >= 'A' && c <= 'Z') {
                out.append((char) ('A' + (c - 'A' + 1) % 26));
            } else {
                out.append(c);
            }
        }
        return out.toString();
    }
}