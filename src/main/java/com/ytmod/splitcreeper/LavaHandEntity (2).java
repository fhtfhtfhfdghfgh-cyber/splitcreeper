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
        if (age < 40) return;

        // Fire and smoke all along the arm
        for (int i = 0; i <= 6; i++) {
            Vector3d at = home.add(position().subtract(home).scale(i / 6.0));
            world.sendParticles(ParticleTypes.FLAME, at.x, at.y, at.z, 3, 0.3, 0.3, 0.3, 0.01);
            if ((age + i) % 4 == 0) world.sendParticles(ParticleTypes.LARGE_SMOKE, at.x, at.y + 0.3, at.z, 1, 0.2, 0.2, 0.2, 0.01);
        }
        Vector3d neck = player.position().add(0, 1.2, 0);

        if (!grabbed && age < 100) {
            // Rise smoothly, then stay still for a moment
            double p = Math.min(1.0, (age - 40) / 45.0);
            p = p * p * (3 - 2 * p);
            setPos(home.x, home.y - 1.5 + p * 4.0, home.z);
            if (age < 70) world.sendParticles(ParticleTypes.LAVA, home.x, home.y + 0.7, home.z, 8, 0.6, 0.3, 0.6, 0);
        } else if (!grabbed) {
            // Come straight at the player
            Vector3d way = neck.subtract(position());
            double speed = way.length() > 8 ? 0.3 : 0.16;
            Vector3d step = way.length() > speed ? way.normalize().scale(speed) : way;
            setPos(getX() + step.x, getY() + step.y, getZ() + step.z);
            player.addEffect(new EffectInstance(Effects.MOVEMENT_SLOWDOWN, 10, 2));
            if (position().distanceTo(neck) < 0.8) {
                grabbed = true;
                playSound(SoundEvents.RAVAGER_ROAR, 2.5F, 0.6F);
            }
        } else {
            // Drag the player into the lava
            Vector3d way = home.subtract(position());
            Vector3d step = way.length() > 0.35 ? way.normalize().scale(0.35) : way;
            setPos(getX() + step.x, getY() + step.y, getZ() + step.z);
            player.teleportTo(getX(), getY() - 1.2, getZ());
            player.setDeltaMovement(Vector3d.ZERO);
            player.fallDistance = 0;
            if (position().distanceTo(home) < 0.2) {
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
