package dev.ziyyhhk.forgive;

import com.mojang.logging.LogUtils;
import dev.ziyyhhk.forgive.common.ModSounds;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;

@Mod(Forgive.MODID)
public class Forgive {
    public static final String MODID = "forgive";
    public static final Logger LOGGER = LogUtils.getLogger();

    public Forgive() {
        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        ModSounds.SOUNDS.register(modBus);
        LOGGER.info("[Forgive] loaded. do not look directly at it.");
    }
}
