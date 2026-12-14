package com.sgr792.gwo.entity.target;

import com.sgr792.gwo.GwoMod;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** Converts targets stored as entities into their current two-block form on the first server tick. */
public final class TrainingTargetEntity extends Entity {
    public TrainingTargetEntity(EntityType<? extends TrainingTargetEntity> type, Level level) {
        super(type, level);
        setNoGravity(true);
    }

    @Override public void tick() {
        super.tick();
        if (level().isClientSide) return;
        var pos = blockPosition();
        var facing = Direction.fromYRot(getYRot());
        var item = new ItemStack(GwoMod.TRAINING_TARGET.get());
        if (TargetBlock.canPlace(level(), pos, facing, this)) {
            var block = TargetRegistration.BLOCK.get();
            var state = block.defaultBlockState().setValue(TargetBlock.FACING, facing);
            level().setBlock(pos, state, 3);
            block.setPlacedBy(level(), pos, state, null, item);
        } else spawnAtLocation(item);
        discard();
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {}
    @Override protected void readAdditionalSaveData(CompoundTag tag) {}
    @Override protected void addAdditionalSaveData(CompoundTag tag) {}
}
