package com.liar.aimodcreator.config;

import com.google.gson.GsonBuilder;
import com.liar.aimodcreator.AiModCreator;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;

public record AiCreatorConfig(Server server, Generation generation, Providers providers) {
    private static final Set<String> LOCAL_HOSTS = Set.of("127.0.0.1", "localhost", "::1");
    private static final Path PATH = FabricLoader.getInstance().getConfigDir()
            .resolve("aimodcreator/config.json");
    private static volatile AiCreatorConfig instance = defaults();

    public static void load() {
        var gson = new GsonBuilder().setPrettyPrinting().create();
        try {
            if (Files.notExists(PATH)) {
                Files.createDirectories(PATH.getParent());
                Files.writeString(PATH, gson.toJson(defaults()), StandardCharsets.UTF_8);
            }
            AiCreatorConfig loaded = gson.fromJson(
                    Files.readString(PATH, StandardCharsets.UTF_8), AiCreatorConfig.class
            );
            loaded.validate();
            instance = loaded;
        } catch (IOException | RuntimeException error) {
            AiModCreator.LOGGER.error("Invalid AI MOD Creator config; using safe defaults", error);
            instance = defaults();
        }
    }

    public static AiCreatorConfig get() {
        return instance;
    }

    public URI httpBaseUri() {
        return URI.create("http://" + server.host() + ":" + server.port() + "/");
    }

    public URI webSocketUri() {
        return URI.create("ws://" + server.host() + ":" + server.port() + "/ws/generate");
    }

    private void validate() {
        if (server == null || !LOCAL_HOSTS.contains(server.host())) {
            throw new IllegalArgumentException("Server host must be localhost");
        }
        if (server.port() < 1024 || server.port() > 65535) {
            throw new IllegalArgumentException("Server port is outside the allowed range");
        }
        if (generation == null || !Set.of("balanced", "creative").contains(generation.balanceMode())) {
            throw new IllegalArgumentException("Unknown balance mode");
        }
        if (providers == null
                || !Set.of("openai", "local").contains(providers.llm())
                || !Set.of("openai", "local").contains(providers.texture())) {
            throw new IllegalArgumentException("Unknown provider");
        }
    }

    private static AiCreatorConfig defaults() {
        return new AiCreatorConfig(
                new Server("127.0.0.1", 8765, true),
                new Generation("balanced", "vanilla", true),
                new Providers("openai", "openai")
        );
    }

    public record Server(String host, int port, boolean autoStart) { }
    public record Generation(String balanceMode, String textureStyle, boolean duplicateDetection) { }
    public record Providers(String llm, String texture) { }
}
