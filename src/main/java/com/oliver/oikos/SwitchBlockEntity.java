package com.oliver.oikos;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.core.HolderGetter;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.core.BlockPos;
import org.jetbrains.annotations.Nullable;

/** One wall plate owns up to four independent circuits. Only their names go to render clients. */
public final class SwitchBlockEntity extends BlockEntity {
    private final SwitchData[] circuits = new SwitchData[SwitchLayout.MAX];
    private final String[] labels = new String[SwitchLayout.MAX];

    public SwitchBlockEntity(BlockPos pos, BlockState state) {
        super(Oikos.SWITCH_ENTITY, pos, state);
    }

    @Nullable public SwitchData data() { return data(0); }
    @Nullable public SwitchData data(int key) { return circuits[key]; }
    @Nullable public String label(int key) { return labels[key]; }

    public void setData(@Nullable SwitchData data) { setData(0, data); }

    public void setData(int key, @Nullable SwitchData data) {
        circuits[key] = data;
        labels[key] = data == null ? null : data.name();
        setChanged();
        if (level != null && !level.isClientSide()) {
            var state = getBlockState();
            level.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_CLIENTS);
        }
    }

    // Keep the original single-switch format in the first position.
    private static String circuit(int i) { return i == 0 ? "Circuit" : "Circuit" + (i + 1); }

    @Override protected void saveAdditional(net.minecraft.world.level.storage.ValueOutput tag) {
        super.saveAdditional(tag);
        for (int i = 0; i < circuits.length; i++) {
            if (circuits[i] != null) tag.store(circuit(i), CompoundTag.CODEC, circuits[i].toNbt());
        }
    }

    @Override public CompoundTag getUpdateTag(HolderGetter.Provider registries) {
        var tag = new CompoundTag();
        for (int i = 0; i < labels.length; i++) {
            if (labels[i] != null) tag.putString("Label" + i, labels[i]);
        }
        return tag;
    }

    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override public void loadAdditional(net.minecraft.world.level.storage.ValueInput tag) {
        super.loadAdditional(tag);
        for (int i = 0; i < circuits.length; i++) {
            circuits[i] = SwitchData.fromNbt(tag.read(circuit(i), CompoundTag.CODEC).orElse(null));
            String name = circuits[i] != null ? circuits[i].name() : tag.getStringOr("Label" + i, "");
            labels[i] = SwitchData.validName(name) ? name : null;
        }
    }
}
