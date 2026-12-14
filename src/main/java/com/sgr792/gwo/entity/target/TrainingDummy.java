package com.sgr792.gwo.entity.target;

import com.sgr792.gwo.GwoMod;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import com.sgr792.gwo.network.ModPayloads;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.AABB;
import net.minecraft.sounds.SoundSource;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import javax.annotation.Nullable;

public final class TrainingDummy extends PathfinderMob {
    public static final float HINGE_HEIGHT = 2.75F / 16;
    private static final EntityDataAccessor<Long> HIT_TIME = SynchedEntityData.defineId(
            TrainingDummy.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Boolean> FALL_FORWARD = SynchedEntityData.defineId(
            TrainingDummy.class, EntityDataSerializers.BOOLEAN);
    private float healthLost;

    public TrainingDummy(EntityType<? extends TrainingDummy> type, Level level) {
        super(type, level);
        setNoAi(true);
        setPersistenceRequired();
    }

    public static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 20)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1).add(Attributes.MOVEMENT_SPEED, 0);
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(HIT_TIME, -1L);
        builder.define(FALL_FORWARD, false);
    }

    @Override public void setCustomName(@Nullable Component ignored) {
        super.setCustomName(null);
    }

    public DummySettings settings() {
        return new DummySettings((float)getAttributeBaseValue(Attributes.MAX_HEALTH));
    }

    @Override protected float sanitizeScale(float scale) { return 1.0F; }

    public void configure(DummySettings settings) {
        if (!settings.valid()) return;
        if (getAttributeBaseValue(Attributes.MAX_HEALTH) != settings.maxHealth()) {
            getAttribute(Attributes.MAX_HEALTH).setBaseValue(settings.maxHealth());
            if (!folding()) setHealth(getMaxHealth());
        }
    }

    public static boolean blankTag(ItemStack held) {
        return held.is(Items.NAME_TAG) && !held.has(DataComponents.CUSTOM_NAME);
    }

    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (folding()) {
            tag.putLong("DummyHitTime", entityData.get(HIT_TIME));
            tag.putBoolean("DummyFallForward", entityData.get(FALL_FORWARD));
        }
    }

    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        getAttribute(Attributes.SCALE).setBaseValue(1.0);
        entityData.set(FALL_FORWARD, tag.getBoolean("DummyFallForward"));
        entityData.set(HIT_TIME, tag.contains("DummyHitTime") ? tag.getLong("DummyHitTime") : -1L);
    }

    public boolean folding() { return entityData.get(HIT_TIME) >= 0; }

    public double foldAngle(float partial) {
        if (!folding()) return 0;
        double elapsed = (level().getGameTime() - entityData.get(HIT_TIME) + partial) / 20.0;
        double angle = TrainingTargetModel.INSTANCE.angle(elapsed);
        return entityData.get(FALL_FORWARD) ? angle : -angle;
    }

    private void tip(DamageSource source) {
        Vec3 from = source.getSourcePosition();
        Vec3 front = Vec3.directionFromRotation(0, getYRot());
        entityData.set(FALL_FORWARD, from != null && from.subtract(position()).dot(front) < 0);
        entityData.set(HIT_TIME, level().getGameTime());
        level().playSound(null, getX(), getY(), getZ(), com.sgr792.gwo.sound.GwoSounds.STRAW_TARGET_FALL.get(),
                SoundSource.BLOCKS, 1, 1);
    }

    @Override public void tick() {
        super.tick();
        if (!level().isClientSide && folding()
                && level().getGameTime() - entityData.get(HIT_TIME) >= TrainingTargetModel.CYCLE_SECONDS * 20) {
            setHealth(getMaxHealth());
            entityData.set(HIT_TIME, -1L);
        }
    }

    // Zero health is a recoverable state only while the hinged board is cycling.
    @Override public boolean isDeadOrDying() { return !folding() && super.isDeadOrDying(); }
    @Override public boolean isAlive() { return folding() ? !isRemoved() : super.isAlive(); }

    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (HIT_TIME.equals(key)) setBoundingBox(makeBoundingBox());
    }

    @Override protected AABB makeBoundingBox() {
        AABB full = super.makeBoundingBox();
        return !folding() ? full : new AABB(full.minX, full.minY, full.minZ, full.maxX,
                full.minY + .36 * getScale(), full.maxZ);
    }

    @Override public AABB getBoundingBoxForCulling() {
        return super.getBoundingBoxForCulling().inflate(2.1 * getScale(), 2.1 * getScale(), 2.1 * getScale());
    }

    public Optional<Vec3> clipPlate(Vec3 start, Vec3 end, double inflation) {
        if (folding()) return Optional.empty();
        // The standing straw bundles score hits. The stationary cast base does not.
        Vec3 front = Vec3.directionFromRotation(0, getYRot());
        Vec3 right = new Vec3(front.z, 0, -front.x);
        double size = getScale();
        Vec3 a = PlateHit.toBoard(start, position(), front, right, size);
        Vec3 b = PlateHit.toBoard(end, position(), front, right, size);
        Vec3 closest = null;
        double minDistance = Double.POSITIVE_INFINITY;
        double pad = Math.clamp(inflation / size, 0, .04);
        for (AABB part : PlateHit.PARTS) {
            AABB box = part.inflate(pad);
            Vec3 hit = box.contains(a) ? a : box.clip(a, b).orElse(null);
            if (hit != null && a.distanceToSqr(hit) < minDistance) {
                closest = hit;
                minDistance = a.distanceToSqr(hit);
            }
        }
        if (closest == null) return Optional.empty();
        return Optional.of(position().add(right.scale(closest.x * size)).add(0, closest.y * size, 0)
                .add(front.scale(closest.z * size)));
    }

    /** Unpadded surface of the straw bundles at the displayed position of the target. */
    public record PlateHit(Vec3 point, Vec3 normal) {
        private static final List<AABB> PARTS = List.of(
                new AABB(-.255, .16, -.127, .255, .91, .127),
                new AABB(-.27, .80, -.15, .27, 1.60, .16),
                new AABB(-.5625, .86, -.127, -.25, 1.60, .127),
                new AABB(.25, .86, -.127, .5625, 1.60, .127),
                new AABB(-.25, 1.60, -.25, .25, 2.10, .25));

        @Nullable
        public static PlateHit clip(Vec3 start, Vec3 end, Vec3 origin, float yaw, double size) {
            Vec3 front = Vec3.directionFromRotation(0, yaw);
            Vec3 right = new Vec3(front.z, 0, -front.x);
            Vec3 a = toBoard(start, origin, front, right, size);
            Vec3 b = toBoard(end, origin, front, right, size);
            var hit = AABB.clip(PARTS, a, b, BlockPos.ZERO);
            if (hit == null) return null;
            Vec3 local = hit.getLocation();
            Vec3 point = origin.add(right.scale(local.x * size)).add(0, local.y * size, 0)
                    .add(front.scale(local.z * size));
            var face = hit.getDirection();
            Vec3 normal = right.scale(face.getStepX()).add(0, face.getStepY(), 0)
                    .add(front.scale(face.getStepZ()));
            return new PlateHit(point, normal);
        }

        private static Vec3 toBoard(Vec3 world, Vec3 origin, Vec3 front, Vec3 right, double size) {
            Vec3 local = world.subtract(origin);
            return new Vec3(local.dot(right) / size, local.y / size, local.dot(front) / size);
        }
    }

    @Override public boolean isPushable() { return false; }
    @Override protected void pushEntities() {}
    @Override public boolean canBeLeashed() { return false; }

    @Override public boolean hurt(DamageSource source, float amount) {
        if (folding()) {
            if (!source.is(DamageTypes.GENERIC_KILL) && !source.is(DamageTypes.FELL_OUT_OF_WORLD)) return false;
            setHealth(getMaxHealth());
            entityData.set(HIT_TIME, -1L);
        }
        healthLost = 0;
        invulnerableTime = 0;
        return super.hurt(source, amount);
    }

    @Override protected void actuallyHurt(DamageSource source, float amount) {
        float before = getHealth();
        super.actuallyHurt(source, amount);
        healthLost = Math.max(0, before - getHealth());
        if (healthLost > 0 && getHealth() <= 0 && !level().isClientSide
                && !source.is(DamageTypes.GENERIC_KILL) && !source.is(DamageTypes.FELL_OUT_OF_WORLD)) {
            tip(source);
        }
    }

    public float lastHealthLost() { return healthLost; }

    @Override public void remove(RemovalReason reason) {
        var cart = getVehicle() instanceof StrawTargetCart straw ? straw : null;
        super.remove(reason);
        if (reason.shouldDestroy() && cart != null && !cart.isRemoved() && !level().isClientSide) cart.discard();
    }

    @Override public ItemStack getPickResult() {
        if (getVehicle() instanceof StrawTargetCart cart) return cart.getPickResult();
        var stack = new ItemStack(GwoMod.TRAINING_DUMMY.get());
        settings().write(stack);
        return stack;
    }

    @Override public InteractionResult interactAt(Player player, Vec3 hit, InteractionHand hand) {
        if (player.isSpectator() || !player.mayBuild() || isRemoved()) return InteractionResult.PASS;
        ItemStack held = player.getItemInHand(hand);
        if (held.is(Items.NAME_TAG)) {
            if (!blankTag(held)) {
                if (!level().isClientSide) player.displayClientMessage(Component.translatable("item.gwo.training_dummy.settings"), true);
                return InteractionResult.sidedSuccess(level().isClientSide);
            }
            if (player instanceof ServerPlayer serverPlayer) {
                var current = settings();
                PacketDistributor.sendToPlayer(serverPlayer, new ModPayloads.OpenDummySettingsPayload(
                        getId(), current.maxHealth()));
            }
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        if (held.isEmpty() && player.isShiftKeyDown()) {
            if (!level().isClientSide) {
                for (EquipmentSlot slot : EquipmentSlot.values()) {
                    var equipped = getItemBySlot(slot);
                    if (equipped.isEmpty()) continue;
                    setItemSlot(slot, ItemStack.EMPTY);
                    giveBack(player, equipped);
                }
                giveBack(player, getPickResult());
                discard();
            }
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        EquipmentSlot slot;
        if (held.getItem() instanceof ArmorItem armor && armor.getEquipmentSlot() != EquipmentSlot.BODY) {
            slot = armor.getEquipmentSlot();
        } else if (held.isEmpty()) {
            double y = hit.y / getScale();
            slot = y >= 1.60 ? EquipmentSlot.HEAD : y >= 1.0 ? EquipmentSlot.CHEST
                    : y >= .53 ? EquipmentSlot.LEGS : EquipmentSlot.FEET;
        } else {
            return InteractionResult.PASS;
        }
        if (folding()) return InteractionResult.PASS;
        var old = getItemBySlot(slot);
        if (old.isEmpty() && held.isEmpty()) return InteractionResult.PASS;
        if (!level().isClientSide) {
            var replacement = held.copyWithCount(1);
            held.consume(1, player);
            setItemSlot(slot, replacement);
            if (!old.isEmpty()) {
                if (held.isEmpty()) player.setItemInHand(hand, old);
                else giveBack(player, old);
            }
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    private static void giveBack(Player player, ItemStack stack) {
        if (!player.addItem(stack)) player.drop(stack, false);
    }
}
