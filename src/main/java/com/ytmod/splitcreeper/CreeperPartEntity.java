package com.ytmod.splitcreeper;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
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
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.fml.network.NetworkHooks;

import java.util.List;
import java.util.UUID;

public class CreeperPartEntity extends Entity {
    private static final DataParameter<Integer> KIND = EntityDataManager.defineId(CreeperPartEntity.class, DataSerializers.INT);
    private static final DataParameter<Integer> FUSE = EntityDataManager.defineId(CreeperPartEntity.class, DataSerializers.INT);
    private static final DataParameter<Boolean> GIANT = EntityDataManager.defineId(CreeperPartEntity.class, DataSerializers.BOOLEAN);
    private UUID group = UUID.randomUUID();
    private int age;

    public CreeperPartEntity(EntityType<?> type, World world) {
        super(type, world);
    }

    public void setup(int kind, UUID group, boolean giant) {
        entityData.set(KIND, kind);
        entityData.set(GIANT, giant);
        this.group = group;
    }

    public int getKind() { return entityData.get(KIND); }
    public int getFuse() { return entityData.get(FUSE); }
    public boolean isGiant() { return entityData.get(GIANT); }

    @Override
    protected void defineSynchedData() {
        entityData.define(KIND, 0);
        entityData.define(FUSE, -1);
        entityData.define(GIANT, false);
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
        boolean latched = player != null && age > 60 && distanceTo(player) < 1.5F;

        if (latched) {
            // The "hug": stick around the player and slow them down
            double angle = Math.PI * 2 * getKind() / 6;
            setPos(player.getX() + Math.cos(angle) * 0.45,
                    player.getY() + (getKind() == 0 ? 1.3 : getKind() == 1 ? 0.6 : 0.1),
                    player.getZ() + Math.sin(angle) * 0.45);
            setDeltaMovement(Vector3d.ZERO);
            player.addEffect(new EffectInstance(Effects.MOVEMENT_SLOWDOWN, 10, 1));
        } else {
            crawl(player, body);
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
            double speed = getKind() == 0 ? 0.18 : getKind() == 1 ? 0.09 : 0.22;
            Vector3d dir = new Vector3d(target.getX() - getX(), 0, target.getZ() - getZ()).normalize();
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
            if (latched || age > 240) {
                entityData.set(FUSE, 40);
                playSound(SoundEvents.CREEPER_PRIMED, 1.5F, 0.8F);
            }
        } else if (fuse == 0) {
            explode();
        } else {
            entityData.set(FUSE, fuse - 1);
        }
    }

    private void explode() {
        Explosion.Mode mode = ForgeEventFactory.getMobGriefingEvent(level, this)
                ? Explosion.Mode.DESTROY : Explosion.Mode.NONE;
        for (CreeperPartEntity p : family()) p.remove();
        level.explode(this, getX(), getY() + 0.3, getZ(), isGiant() ? 5.0F : 3.0F, mode);
    }

    // Shooting or hitting a part destroys it; hitting the body delays the blast
    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean fromPlayer = source.getEntity() instanceof PlayerEntity;
        if (level.isClientSide || removed || !fromPlayer) return false;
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
        entityData.set(GIANT, tag.getBoolean("Giant"));
        if (tag.hasUUID("Group")) group = tag.getUUID("Group");
        age = tag.getInt("Age");
    }

    @Override
    protected void addAdditionalSaveData(CompoundNBT tag) {
        tag.putInt("Kind", getKind());
        tag.putBoolean("Giant", isGiant());
        tag.putUUID("Group", group);
        tag.putInt("Age", age);
    }

    @Override
    public IPacket<?> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }
}
