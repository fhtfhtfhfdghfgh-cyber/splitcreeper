package com.ytmod.splitcreeper;

import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.CompoundNBT;
import net.minecraft.network.IPacket;
import net.minecraft.network.datasync.DataParameter;
import net.minecraft.network.datasync.DataSerializers;
import net.minecraft.network.datasync.EntityDataManager;
import net.minecraft.particles.ParticleTypes;
import net.minecraft.potion.EffectInstance;
import net.minecraft.potion.Effects;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.DamageSource;
import net.minecraft.util.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.vector.Vector3d;
import net.minecraft.world.World;
import net.minecraft.world.server.ServerWorld;
import net.minecraftforge.event.world.BlockEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.network.NetworkHooks;

import java.util.UUID;

@Mod.EventBusSubscriber(modid = SplitCreeper.ID)
public class LavaHandEntity extends Entity {
    private static final DataParameter<BlockPos> ANCHOR = EntityDataManager.defineId(LavaHandEntity.class, DataSerializers.BLOCK_POS);
    private UUID target;
    private int age;
    private boolean grabbed;

    public LavaHandEntity(EntityType<?> type, World world) {
        super(type, world);
        noPhysics = true;
        noCulling = true;
    }

    // Breaking diamond ore with at least 4 lava blocks within 10 blocks wakes the hand
    @SubscribeEvent
    public static void onBreak(BlockEvent.BreakEvent event) {
        if (!(event.getWorld() instanceof ServerWorld) || !event.getState().is(Blocks.DIAMOND_ORE)) return;
        PlayerEntity player = event.getPlayer();
        if (player.isCreative() || player.isSpectator()) return;
        ServerWorld world = (ServerWorld) event.getWorld();
        BlockPos ore = event.getPos();
        BlockPos nearest = null;
        int count = 0;
        for (BlockPos p : BlockPos.betweenClosed(ore.offset(-10, -10, -10), ore.offset(10, 10, 10))) {
            if (!world.getFluidState(p).is(FluidTags.LAVA)) continue;
            count++;
            if (nearest == null || p.distSqr(ore) < nearest.distSqr(ore)) nearest = p.immutable();
        }
        if (count < 4) return;

        LavaHandEntity hand = new LavaHandEntity(SplitCreeper.HAND.get(), world);
        hand.target = player.getUUID();
        hand.entityData.set(ANCHOR, nearest);
        hand.moveTo(nearest.getX() + 0.5, nearest.getY() + 0.5, nearest.getZ() + 0.5, 0, 0);
        world.addFreshEntity(hand);

        // Volcano eruption
        hand.playSound(SoundEvents.GENERIC_EXPLODE, 4.0F, 0.5F);
        hand.playSound(SoundEvents.LAVA_EXTINGUISH, 3.0F, 0.5F);
        world.playSound(null, player.blockPosition(), SoundEvents.AMBIENT_CAVE, player.getSoundSource(), 2.0F, 0.8F);
    }

    public BlockPos getAnchor() { return entityData.get(ANCHOR); }

    @Override
    protected void defineSynchedData() {
        entityData.define(ANCHOR, BlockPos.ZERO);
    }

    @Override
    public void tick() {
        super.tick();
        if (level.isClientSide) return;
        age++;
        PlayerEntity player = target == null ? null : level.getPlayerByUUID(target);
        if (player == null || !player.isAlive() || age > 600) { remove(); return; }

        Vector3d home = Vector3d.atCenterOf(getAnchor());
        ServerWorld world = (ServerWorld) level;
        world.sendParticles(ParticleTypes.LAVA, home.x, home.y + 0.6, home.z, 4, 0.4, 0.2, 0.4, 0);

        // Two seconds of tension before the hand comes out
        if (age < 40) {
            if (age % 6 == 0) playSound(SoundEvents.LAVA_POP, 3.0F, 0.5F);
            if (age % 12 == 0) playSound(SoundEvents.GENERIC_EXPLODE, 1.5F, 0.4F);
            return;
        }
        if (age == 40) {
            playSound(SoundEvents.WITHER_AMBIENT, 4.0F, 0.5F);
            playSound(SoundEvents.GENERIC_EXPLODE, 4.0F, 0.7F);
        }

        // Fire and smoke all along the arm
        for (int i = 0; i <= 6; i++) {
            Vector3d at = home.add(position().subtract(home).scale(i / 6.0));
            world.sendParticles(ParticleTypes.FLAME, at.x, at.y, at.z, 3, 0.3, 0.3, 0.3, 0.01);
            if ((age + i) % 4 == 0) world.sendParticles(ParticleTypes.LARGE_SMOKE, at.x, at.y + 0.3, at.z, 1, 0.2, 0.2, 0.2, 0.01);
        }
        Vector3d neck = player.position().add(0, 1.2, 0);

        if (!grabbed && age < 80) {
            // Rise two blocks straight out of the lava
            double rise = Math.min(1.0, (age - 40) / 40.0) * 4.0;
            setPos(home.x, home.y - 1.5 + rise, home.z);
            // Lava splashes as the hand bursts out
            world.sendParticles(ParticleTypes.LAVA, home.x, home.y + 0.7, home.z, 12, 0.6, 0.3, 0.6, 0);
            world.sendParticles(ParticleTypes.LARGE_SMOKE, home.x, home.y + 1.0, home.z, 6, 0.6, 0.5, 0.6, 0.02);
        } else if (!grabbed) {
            Vector3d side = new Vector3d(-(neck.z - home.z), 0, neck.x - home.x).normalize();
            if (age < 120) {
                // Sway left and right, looking for the player
                double swing = Math.sin((age - 80) * 0.16) * 1.3;
                setPos(home.x + side.x * swing, home.y + 2.5 + Math.sin(age * 0.3) * 0.25, home.z + side.z * swing);
                if (age % 20 == 0) playSound(SoundEvents.WITHER_AMBIENT, 2.5F, 0.5F);
            } else {
                // Creep toward the player, waving
                Vector3d way = neck.subtract(position());
                double speed = way.length() > 8 ? 0.3 : 0.12;
                Vector3d step = way.length() > speed ? way.normalize().scale(speed) : way;
                double wave = Math.sin(age * 0.25) * 0.12;
                setPos(getX() + step.x + side.x * wave, getY() + step.y, getZ() + step.z + side.z * wave);
                player.addEffect(new EffectInstance(Effects.MOVEMENT_SLOWDOWN, 10, 2));
                if (age % 15 == 0) playSound(SoundEvents.NOTE_BLOCK_BASEDRUM, 2.0F, 0.5F);
                if (position().distanceTo(neck) < 0.8) {
                    grabbed = true;
                    playSound(SoundEvents.ENDERMAN_SCREAM, 2.0F, 0.5F);
                }
            }
        } else {
            // Drag the player into the lava
            Vector3d way = home.subtract(position());
            Vector3d step = way.length() > 0.35 ? way.normalize().scale(0.35) : way;
            setPos(getX() + step.x, getY() + step.y, getZ() + step.z);
            player.teleportTo(getX(), getY() - 1.2, getZ());
            player.setDeltaMovement(Vector3d.ZERO);
            player.fallDistance = 0;
            if (age % 6 == 0) playSound(SoundEvents.NOTE_BLOCK_BASEDRUM, 3.0F, 0.6F);
            if (position().distanceTo(home) < 0.2) {
                playSound(SoundEvents.LAVA_EXTINGUISH, 3.0F, 0.6F);
                player.removeEffect(Effects.FIRE_RESISTANCE);
                player.hurt(DamageSource.LAVA, 1000.0F);
                remove();
            }
        }
    }

    @Override
    protected void readAdditionalSaveData(CompoundNBT tag) { }

    @Override
    protected void addAdditionalSaveData(CompoundNBT tag) { }

    @Override
    public IPacket<?> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }
}
