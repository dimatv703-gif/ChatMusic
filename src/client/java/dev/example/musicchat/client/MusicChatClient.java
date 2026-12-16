
package dev.example.musicchat.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import com.mojang.blaze3d.platform.InputConstants;
import org.lwjgl.glfw.GLFW;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.io.IOException;
import java.util.Locale;
import java.util.stream.Stream;

public class MusicChatClient implements ClientModInitializer {

    private static KeyMapping openMenu;

    @Override
    public void onInitializeClient() {
        openMenu = KeyBindingHelper.registerKeyBinding(
            new KeyMapping(
                "key.music_chat.open_menu",
                InputConstants.Type.KEYSYM,
                GLFW.GLFW_KEY_F8,
                KeyMapping.Category.MISC
            )
        );

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (openMenu.consumeClick()) {
                client.setScreen(new MusicScreen());
            }

            MusicPlayer.tick(client);
        });
    }

    static class MusicPlayer {

        static final Path MUSIC_DIR =
            Minecraft.getInstance().gameDirectory.toPath().resolve("Music");

        static List<String> files = List.of();
        static List<String> lines = List.of();

        static String selectedFile = "";

        // Интервал хранится в десятых долях секунды.
        // 60 = 6,0 секунды.
        static int lineIndex = 0;
        static int intervalTenths = 60;
        static int timer = 120;

        static boolean running = false;
        static boolean paused = false;
        static boolean global = false;

        static int intervalTicks() {
            return intervalTenths * 2;
        }

        static void refreshFiles() {
            try {
                Files.createDirectories(MUSIC_DIR);

                try (Stream<Path> paths = Files.list(MUSIC_DIR)) {
                    files = paths
                        .filter(Files::isRegularFile)
                        .filter(p -> p.toString().toLowerCase().endsWith(".txt"))
                        .map(p -> p.getFileName().toString())
                        .sorted()
                        .toList();
                }
            } catch (IOException e) {
                files = List.of();
            }
        }

        static boolean load(String name) {
            try {
                Path file = MUSIC_DIR.resolve(name).normalize();

                if (!file.getParent().equals(MUSIC_DIR.normalize())) {
                    return false;
                }

                List<String> loaded = Files.readAllLines(
                    file, StandardCharsets.UTF_8
                );

                lines = loaded.stream()
                    .map(String::trim)
                    .filter(s -> !s.isEmpty())
                    .toList();

                if (lines.isEmpty()) return false;

                selectedFile = name;
                lineIndex = 0;
                timer = intervalTicks();

                return true;

            } catch (IOException e) {
                return false;
            }
        }

        static void start() {
            if (lines.isEmpty()) return;

            running = true;
            paused = false;
            timer = intervalTicks();
        }

        static void stop() {
            running = false;
            paused = false;
            lineIndex = 0;
            timer = intervalTicks();
        }

        static void tick(Minecraft client) {
            if (!running || paused) return;

            if (client.player == null || client.getConnection() == null) {
                return;
            }

            timer--;

            if (timer > 0) return;

            timer = intervalTicks();

            if (lineIndex >= lines.size()) {
                stop();
                return;
            }

            String message = lines.get(lineIndex);

            if (global) {
                message = "!" + message;
            }

            client.getConnection().sendChat(message);

            lineIndex++;

            if (lineIndex >= lines.size()) {
                running = false;
                paused = false;
            }
        }
    }

    static class MusicScreen extends Screen {

        int selected = 0;

        Button fileButton;
        Button modeButton;
        Button pauseButton;
        Button intervalButton;

        MusicScreen() {
            super(Component.literal("Music Chat"));
        }

        @Override
        protected void init() {
            MusicPlayer.refreshFiles();

            if (!MusicPlayer.selectedFile.isEmpty()) {
                int index = MusicPlayer.files.indexOf(
                    MusicPlayer.selectedFile
                );

                if (index >= 0) selected = index;
            }

            int x = width / 2 - 145;

            fileButton = addRenderableWidget(
                Button.builder(
                    Component.literal(fileName()),
                    b -> refreshLabels()
                ).bounds(x, 65, 290, 22).build()
            );

            addRenderableWidget(
                Button.builder(Component.literal("< Файл"), b -> {
                    if (!MusicPlayer.files.isEmpty()) {
                        selected = Math.floorMod(
                            selected - 1, MusicPlayer.files.size()
                        );
                        refreshLabels();
                    }
                }).bounds(x, 95, 140, 20).build()
            );

            addRenderableWidget(
                Button.builder(Component.literal("Файл >"), b -> {
                    if (!MusicPlayer.files.isEmpty()) {
                        selected = (selected + 1)
                            % MusicPlayer.files.size();
                        refreshLabels();
                    }
                }).bounds(x + 150, 95, 140, 20).build()
            );

            modeButton = addRenderableWidget(
                Button.builder(
                    Component.literal(modeName()),
                    b -> {
                        MusicPlayer.global = !MusicPlayer.global;
                        refreshLabels();
                    }
                ).bounds(x, 125, 290, 20).build()
            );

            addRenderableWidget(
                Button.builder(Component.literal("-1"), b -> {
                    MusicPlayer.intervalTenths = Math.max(
                        10, MusicPlayer.intervalTenths - 10
                    );
                    refreshLabels();
                }).bounds(x, 155, 45, 22).build()
            );

            addRenderableWidget(
                Button.builder(Component.literal("-0.1"), b -> {
                    MusicPlayer.intervalTenths = Math.max(
                        10, MusicPlayer.intervalTenths - 1
                    );
                    refreshLabels();
                }).bounds(x + 50, 155, 55, 22).build()
            );

            intervalButton = addRenderableWidget(
                Button.builder(
                    Component.literal(intervalName()),
                    b -> {}
                ).bounds(x + 110, 155, 170, 22).build()
            );

            addRenderableWidget(
                Button.builder(Component.literal("+0.1"), b -> {
                    MusicPlayer.intervalTenths = Math.min(
                        600, MusicPlayer.intervalTenths + 1
                    );
                    refreshLabels();
                }).bounds(x + 285, 155, 55, 22).build()
            );

            addRenderableWidget(
                Button.builder(Component.literal("+1"), b -> {
                    MusicPlayer.intervalTenths = Math.min(
                        600, MusicPlayer.intervalTenths + 10
                    );
                    refreshLabels();
                }).bounds(x + 345, 155, 45, 22).build()
            );

            addRenderableWidget(
                Button.builder(Component.literal("СТАРТ"), b -> {
                    if (!MusicPlayer.files.isEmpty()) {
                        if (MusicPlayer.load(
                            MusicPlayer.files.get(selected)
                        )) {
                            MusicPlayer.start();
                            refreshLabels();
                        }
                    }
                }).bounds(x, 190, 90, 22).build()
            );

            pauseButton = addRenderableWidget(
                Button.builder(
                    Component.literal(pauseName()),
                    b -> {
                        if (MusicPlayer.running) {
                            MusicPlayer.paused = !MusicPlayer.paused;
                            refreshLabels();
                        }
                    }
                ).bounds(x + 100, 190, 90, 22).build()
            );

            addRenderableWidget(
                Button.builder(Component.literal("СТОП"), b -> {
                    MusicPlayer.stop();
                    refreshLabels();
                }).bounds(x + 200, 190, 90, 22).build()
            );

            addRenderableWidget(
                Button.builder(Component.literal("Обновить файлы"), b -> {
                    MusicPlayer.refreshFiles();
                    selected = 0;
                    refreshLabels();
                }).bounds(x, 225, 290, 20).build()
            );

            addRenderableWidget(
                Button.builder(Component.literal("Закрыть"), b -> {
                    Minecraft.getInstance().setScreen(null);
                }).bounds(x + 95, 255, 100, 20).build()
            );
        }

        String fileName() {
            if (MusicPlayer.files.isEmpty()) {
                return "Нет TXT файлов";
            }

            return "Трек: " + MusicPlayer.files.get(selected);
        }

        String modeName() {
            return MusicPlayer.global
                ? "Режим: ГЛОБАЛЬНЫЙ (!)"
                : "Режим: ЛОКАЛЬНЫЙ";
        }

        String pauseName() {
            return MusicPlayer.paused ? "ДАЛЕЕ" : "ПАУЗА";
        }

        String intervalName() {
            return String.format(
                Locale.ROOT,
                "%.1f сек.",
                MusicPlayer.intervalTenths / 10.0
            );
        }

        void refreshLabels() {
            fileButton.setMessage(Component.literal(fileName()));
            modeButton.setMessage(Component.literal(modeName()));
            pauseButton.setMessage(Component.literal(pauseName()));
            intervalButton.setMessage(Component.literal(intervalName()));
        }

        @Override
        public void render(
            GuiGraphics graphics,
            int mouseX,
            int mouseY,
            float delta
        ) {
            graphics.fill(0, 0, width, height, 0xE0101010);

            super.render(graphics, mouseX, mouseY, delta);

            graphics.drawCenteredString(
                font, "MUSIC CHAT", width / 2, 25, 0xFFFFFF
            );

            String status = !MusicPlayer.running
                ? "Остановлено"
                : MusicPlayer.paused
                    ? "Пауза"
                    : "Воспроизведение";

            graphics.drawCenteredString(
                font, "Статус: " + status,
                width / 2, 48, 0xFFFFFF
            );

            graphics.drawCenteredString(
                font,
                "Строка: " + MusicPlayer.lineIndex
                    + " / " + MusicPlayer.lines.size(),
                width / 2, 280, 0xCCCCCC
            );
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }
    }
}
