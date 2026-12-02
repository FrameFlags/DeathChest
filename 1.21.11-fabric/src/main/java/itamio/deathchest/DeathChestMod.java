package itamio.deathchest;

import net.fabricmc.api.ModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class DeathChestMod implements ModInitializer {
    public static final Logger LOGGER = LoggerFactory.getLogger("deathchest");
    public static final String VARIANT = "1.21.11-fabric";

    @Override
    public void onInitialize() {
        LOGGER.info("Death Chest initialized");
        if (Boolean.getBoolean("deathchest.selftest")) {
            DeathChestSelfTest.init(VARIANT);
        }
    }
}
