package com.liar.aimodcreator.backend;

import com.liar.aimodcreator.AiModCreator;
import com.liar.aimodcreator.config.AiCreatorConfig;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

public final class BackendProcessManager {
    private static volatile Process ownedProcess;

    private BackendProcessManager() {
    }

    public static void register() {
        ServerLifecycleEvents.SERVER_STARTING.register(server ->
                Thread.ofVirtual().name("aimodcreator-server-start").start(BackendProcessManager::ensureRunning)
        );
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> stopOwnedProcess());
    }

    static void ensureRunning() {
        if (!AiCreatorConfig.get().server().autoStart()) {
            return;
        }
        if (isHealthy()) {
            AiModCreator.LOGGER.info("AI server is already running");
            return;
        }
        List<String> command = resolveCommand();
        if (command.isEmpty()) {
            AiModCreator.LOGGER.warn(
                    "AI server is not running. Install ai_mod_creator or configure AIMOD_SERVER_PYTHON."
            );
            return;
        }
        try {
            Path config = FabricLoader.getInstance().getConfigDir().resolve("aimodcreator");
            Files.createDirectories(config);
            ProcessBuilder builder = new ProcessBuilder(command)
                    .directory(config.toFile())
                    .redirectErrorStream(true)
                    .redirectOutput(ProcessBuilder.Redirect.appendTo(config.resolve("ai-server.log").toFile()));
            var settings = AiCreatorConfig.get();
            builder.environment().put("AIMOD_HOST", settings.server().host());
            builder.environment().put("AIMOD_PORT", Integer.toString(settings.server().port()));
            builder.environment().put("AIMOD_BALANCE_MODE", settings.generation().balanceMode());
            builder.environment().put(
                    "AIMOD_DUPLICATE_DETECTION",
                    Boolean.toString(settings.generation().duplicateDetection())
            );
            builder.environment().put("AIMOD_LLM_PROVIDER", settings.providers().llm());
            builder.environment().put("AIMOD_TEXTURE_PROVIDER", settings.providers().texture());
            ownedProcess = builder.start();
            for (int attempt = 0; attempt < 120; attempt++) {
                Thread.sleep(250);
                if (isHealthy()) {
                    AiModCreator.LOGGER.info("AI server started by the mod");
                    return;
                }
                if (!ownedProcess.isAlive()) {
                    break;
                }
            }
            AiModCreator.LOGGER.error("AI server did not become healthy; see config/aimodcreator/ai-server.log");
            stopOwnedProcess();
        } catch (IOException error) {
            AiModCreator.LOGGER.error("Could not start AI server", error);
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            stopOwnedProcess();
        }
    }

    private static boolean isHealthy() {
        try (HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(1)).build()) {
            HttpRequest request = HttpRequest.newBuilder(
                            AiCreatorConfig.get().httpBaseUri().resolve("health")
                    )
                    .timeout(Duration.ofSeconds(2))
                    .GET()
                    .build();
            return client.send(request, HttpResponse.BodyHandlers.discarding()).statusCode() == 200;
        } catch (IOException | InterruptedException error) {
            if (error instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            return false;
        }
    }

    private static List<String> resolveCommand() {
        Path config = FabricLoader.getInstance().getConfigDir().resolve("aimodcreator");
        Path executable = config.resolve("ai-server.exe");
        if (Files.isRegularFile(executable)) {
            return List.of(executable.toString());
        }
        String python = System.getenv().getOrDefault("AIMOD_SERVER_PYTHON", "python");
        List<String> command = new ArrayList<>();
        command.add(python);
        command.add("-m");
        command.add("ai_mod_creator.main");
        return command;
    }

    private static void stopOwnedProcess() {
        Process process = ownedProcess;
        ownedProcess = null;
        if (process != null && process.isAlive()) {
            List<ProcessHandle> descendants = process.descendants().toList();
            descendants.forEach(ProcessHandle::destroy);
            process.destroy();
            try {
                if (!process.waitFor(3, java.util.concurrent.TimeUnit.SECONDS)) {
                    descendants.stream()
                            .filter(ProcessHandle::isAlive)
                            .forEach(ProcessHandle::destroyForcibly);
                    process.destroyForcibly();
                }
            } catch (InterruptedException error) {
                Thread.currentThread().interrupt();
                descendants.stream()
                        .filter(ProcessHandle::isAlive)
                        .forEach(ProcessHandle::destroyForcibly);
                process.destroyForcibly();
            }
        }
    }
}
