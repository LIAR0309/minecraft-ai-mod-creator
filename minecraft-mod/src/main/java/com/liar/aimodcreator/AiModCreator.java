package com.liar.aimodcreator;

import com.liar.aimodcreator.command.AiCreatorCommands;
import com.liar.aimodcreator.config.AiCreatorConfig;
import com.liar.aimodcreator.backend.BackendProcessManager;
import com.liar.aimodcreator.item.GeneratedItems;
import com.liar.aimodcreator.network.AiCreatorNetworking;
import net.fabricmc.api.ModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class AiModCreator implements ModInitializer {
    public static final String MOD_ID = "aimodcreator";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitialize() {
        AiCreatorConfig.load();
        GeneratedItems.initialize();
        AiCreatorNetworking.register();
        BackendProcessManager.register();
        AiCreatorCommands.register();
        LOGGER.info("AI MOD Creator initialized");
    }
}
