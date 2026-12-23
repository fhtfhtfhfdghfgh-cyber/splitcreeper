package com.ytmod.splitcreeper;

import net.minecraft.entity.EntityClassification;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.monster.CreeperEntity;
import net.minecraft.entity.projectile.AbstractArrowEntity;
import net.minecraft.util.SoundEvents;
import net.minecraft.world.server.ServerWorld;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.fml.RegistryObject;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.UUID;

@Mod(SplitCreeper.ID)
public class SplitCreeper {
    public static final String ID = "splitcreeper";
    private static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(ForgeRegistries.ENTITIES, ID);
    public static final RegistryObject<EntityType<CreeperPartEntity>> PART = ENTITIES.register("creeper_part",
            () -> EntityType.Builder.<CreeperPartEntity>of(CreeperPartEntity::new, EntityClassification.MISC)
                    .sized(0.6F, 0.6F).clientTrackingRange(8).updateInterval(1).build("creeper_part"));

    public SplitCreeper() {
        ENTITIES.register(FMLJavaModLoadingContext.get().getModEventBus());
        MinecraftForge.EVENT_BUS.addListener(this::onAttack);
    }

    private void onAttack(LivingAttackEvent event) {
        if (!(event.getEntityLiving() instanceof CreeperEntity)) return;
        if (!(event.getSource().getDirectEntity() instanceof AbstractArrowEntity)) return;
        CreeperEntity creeper = (CreeperEntity) event.getEntityLiving();
        if (creeper.level.isClientSide || creeper.removed) return;

        event.setCanceled(true);
        event.getSource().getDirectEntity().remove();

        UUID group = UUID.randomUUID();
        // 0 = head, 1 = body, 2..5 = legs
        for (int kind = 0; kind < 6; kind++) {
            CreeperPartEntity part = new CreeperPartEntity(PART.get(), creeper.level);
            part.setup(kind, group);
            part.moveTo(creeper.getX(), creeper.getY() + (kind == 0 ? 1.2 : kind == 1 ? 0.6 : 0.1), creeper.getZ(), creeper.yRot, 0);
            double angle = Math.PI * 2 * kind / 6;
            part.setDeltaMovement(Math.cos(angle) * 0.25, 0.35, Math.sin(angle) * 0.25);
            creeper.level.addFreshEntity(part);
        }
        // Night falls and a storm starts
        ServerWorld world = (ServerWorld) creeper.level;
        world.setDayTime(18000);
        world.setWeatherParameters(0, 600, true, true);
        creeper.playSound(SoundEvents.SLIME_SQUISH, 1.5F, 0.6F);
        creeper.remove();
    }
}
