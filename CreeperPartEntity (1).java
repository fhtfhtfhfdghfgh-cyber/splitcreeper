package com.ytmod.splitcreeper;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.LightningBoltEntity;
import net.minecraft.entity.MoverType;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.AbstractArrowEntity;
import net.minecraft.nbt.CompoundNBT;
import net.minecraft.network.IPacket;
import net.minecraft.network.datasync.DataParameter;
import net.minecraft.network.datasync.DataSerializers;
import net.minecraft.network.datasync.EntityDataManager;
import net.minecraft.potion.EffectInstance;
import net.minecraft.potion.Effects;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EntityPredicates;
import net.minecraft.util.SoundEvents;
import net.minecraft.util.math.vector.Vector3d;
import net.minecraft.world.Explosion;
import net.minecraft.world.World;
import net.minecraft.world.server.ServerWorld;
import net.minecraft.particles.ParticleTypes;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.fml.network.NetworkHooks;

import java.util.List;
import java.util.UUID;

public class CreeperPartEntity extends Entity {
    private static final DataParameter<Integer> KIND = EntityDataManager.defineId(CreeperPartEntity.class, DataSerializers.INT);
    private static final DataParameter<Integer> FUSE = EntityDataManager.defineId(CreeperPartEntity.class, DataSerializers.INT);
    private static final DataParameter<Boolean> LATCHED = EntityDataManager.defineId(CreeperPartEntity.class, DataSerializers.BOOLEAN);
    private UUID group = UUID.randomUUID();
    private int age;

    public CreeperPartEntity(EntityType<?> type, World world) {
        super(type, world);
    }

    public void setup(int kind, UUID group) {
        entityData.set(KIND, kind);
        this.group = group;
    }

    public int getKind() { return entityData.get(KIND); }
    public int getFuse() { return entityData.get(FUSE); }
    public boolean isLatched() { return entityData.get(LATCHED); }

    @Override
    protected void defineSynchedData() {
        entityData.define(KIND, 0);
        entityData.define(FUSE, -1);
        entityData.define(LATCHED, false);
    }

    private List<CreeperPartEntity> family() {
        return level.getEntitiesOfClass(CreeperPartEntity.class, getBoundingBox().inflate(64), p -> p.group.equals(group));
    }

    @Override
    public void tick() {
        super.tick();
        if (level.isClientSide) return;
        age++;

        CreeperPartEntity body = null;
        for (CreeperPartEntity p : family()) if (p.getKind() == 1) body = p;
        // Without the body the other parts die
        if (body == null) { remove(); return; }

        PlayerEntity player = level.getNearestPlayer(getX(), getY(), getZ(), 32, EntityPredicates.NO_CREATIVE_OR_SPECTATOR);
        boolean latched = player != null && age > 60 && distanceTo(player) < 1.6F;
        entityData.set(LATCHED, latched);

        if (latched) {
            // Grab the player: head in the face, body on the chest, legs around the waist and knees
            double rad = Math.toRadians(player.yRot);
            Vector3d forward = new Vector3d(-Math.sin(rad), 0, Math.cos(rad));
            Vector3d right = new Vector3d(-Math.cos(rad), 0, -Math.sin(rad));
            int kind = getKind();
            double front = kind == 0 ? 0.65 : kind == 1 ? 0.4 : (kind < 4 ? 0.3 : -0.3);
            double side = kind < 2 ? 0 : (kind % 2 == 0 ? 0.35 : -0.35);
            double up = kind == 0 ? 1.3 : kind == 1 ? 0.5 : (kind < 4 ? 0.8 : 0.3);
            Vector3d pos = player.position().add(forward.scale(front)).add(right.scale(side));
            setPos(pos.x, player.getY() + up, pos.z);
            // Always face the player
            yRot = (float) (Math.atan2(player.getZ() - pos.z, player.getX() - pos.x) * 180 / Math.PI) - 90;
            setDeltaMovement(Vector3d.ZERO);
            player.addEffect(new EffectInstance(Effects.MOVEMENT_SLOWDOWN, 10, 3));
        } else {
            crawl(player, body);
        }

        // Creepy scratching while they crawl
        if (!latched && age > 30 && (age + getKind() * 3) % 14 == 0) playSound(SoundEvents.SPIDER_STEP, 1.5F, 0.5F);
        if (latched) {
            // Darkness around the victim
            player.addEffect(new EffectInstance(Effects.BLINDNESS, 30, 0));
        }

        // Lightning strikes around the player (no damage, no fire)
        if (getKind() == 1 && player != null && age % 35 == 0) {
            LightningBoltEntity bolt = EntityType.LIGHTNING_BOLT.create(level);
            double angle = random.nextDouble() * Math.PI * 2;
            bolt.moveTo(player.getX() + Math.cos(angle) * 6, player.getY(), player.getZ() + Math.sin(angle) * 6, 0, 0);
            bolt.setVisualOnly(true);
            level.addFreshEntity(bolt);
        }

        if (getKind() == 1) tickFuse(latched);
    }

    private void crawl(PlayerEntity player, CreeperPartEntity body) {
        Vector3d motion = getDeltaMovement();
        double x = motion.x * 0.9, z = motion.z * 0.9;
        double y = motion.y - 0.08;
        // First they pull toward the body, then they chase the player
        Entity target = age < 60 && getKind() != 1 ? body : player;

        if (age > 30 && target != null && distanceTo(target) > 0.7F && onGround) {
            double speed = getKind() == 0 ? 0.18 : getKind() == 1 ? 0.14 : 0.22;
            Vector3d dir = new Vector3d(target.getX() - getX(), 0, target.getZ() - getZ()).normalize();
            // Jerky crawl: freeze for a moment, then lunge
            speed *= (age + getKind() * 4) % 18 < 11 ? 1.5 : 0.05;
            x = dir.x * speed;
            z = dir.z * speed;
            yRot = (float) (Math.atan2(dir.z, dir.x) * 180 / Math.PI) - 90;
            if (horizontalCollision) y = 0.45;
            else if (getKind() == 0 && age % 20 == 0) y = 0.4;
        }
        setDeltaMovement(x, y, z);
        move(MoverType.SELF, getDeltaMovement());
    }

    private void tickFuse(boolean latched) {
        int fuse = getFuse();
        if (fuse < 0) {
            if (latched || age > 600) {
                entityData.set(FUSE, 60);
                playSound(SoundEvents.ENDERMAN_SCREAM, 1.2F, 0.5F);
                playSound(SoundEvents.CREEPER_PRIMED, 1.5F, 0.5F);
            }
        } else if (fuse == 0) {
            explode();
        } else {
            // All parts share the fuse, so they swell and flash together
            for (CreeperPartEntity p : family()) p.entityData.set(FUSE, fuse - 1);
            // Heartbeat that gets faster
            if (fuse % (fuse > 30 ? 10 : 5) == 0) playSound(SoundEvents.NOTE_BLOCK_BASEDRUM, 2.0F, 0.6F);
            ((ServerWorld) level).sendParticles(ParticleTypes.LARGE_SMOKE, getX(), getY() + 0.5, getZ(), 3, 0.4, 0.4, 0.4, 0.01);
        }
    }

    private void explode() {
        Explosion.Mode mode = ForgeEventFactory.getMobGriefingEvent(level, this)
                ? Explosion.Mode.DESTROY : Explosion.Mode.NONE;
        // Anyone the body is holding dies
        PlayerEntity victim = level.getNearestPlayer(getX(), getY(), getZ(), 2.5, EntityPredicates.NO_CREATIVE_OR_SPECTATOR);
        if (victim != null) victim.hurt(DamageSource.explosion((LivingEntity) null), 1000.0F);
        for (CreeperPartEntity p : family()) p.remove();
        level.explode(this, getX(), getY() + 0.3, getZ(), 3.0F, mode);
    }

    // Shooting or hitting a part destroys it; hitting the body delays the blast
    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean fromPlayer = source.getEntity() instanceof PlayerEntity;
        if (level.isClientSide || removed || !fromPlayer || isLatched()) return false;
        if (source.getDirectEntity() instanceof AbstractArrowEntity) source.getDirectEntity().remove();
        playSound(SoundEvents.CREEPER_HURT, 1.0F, 1.4F);
        if (getKind() != 1) remove();
        else if (getFuse() >= 0) entityData.set(FUSE, Math.min(getFuse() + 15, 60));
        return true;
    }

    @Override
    public boolean isPickable() { return !removed; }

    @Override
    protected void readAdditionalSaveData(CompoundNBT tag) {
        entityData.set(KIND, tag.getInt("Kind"));
        entityData.set(LATCHED, tag.getBoolean("Latched"));
        if (tag.hasUUID("Group")) group = tag.getUUID("Group");
        age = tag.getInt("Age");
    }

    @Override
    protected void addAdditionalSaveData(CompoundNBT tag) {
        tag.putInt("Kind", getKind());
        tag.putBoolean("Latched", isLatched());
        tag.putUUID("Group", group);
        tag.putInt("Age", age);
    }

    @Override
    public IPacket<?> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }
}
