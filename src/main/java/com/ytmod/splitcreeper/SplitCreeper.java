package com.ytmod.splitcreeper;

import net.minecraft.entity.EntityClassification;
import net.minecraft.entity.EntityType;
import net.minecraftforge.fml.RegistryObject;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;

@Mod(SplitCreeper.ID)
public class SplitCreeper {
    public static final String ID = "splitcreeper";
    private static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(ForgeRegistries.ENTITIES, ID);
    public static final RegistryObject<EntityType<LavaHandEntity>> HAND = ENTITIES.register("lava_hand",
            () -> EntityType.Builder.<LavaHandEntity>of(LavaHandEntity::new, EntityClassification.MISC)
                    .sized(0.6F, 0.6F).fireImmune().clientTrackingRange(8).updateInterval(1).build("lava_hand"));

    public SplitCreeper() {
        ENTITIES.register(FMLJavaModLoadingContext.get().getModEventBus());
    }
}
