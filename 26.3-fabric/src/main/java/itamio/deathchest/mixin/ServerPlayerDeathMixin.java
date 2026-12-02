package itamio.deathchest.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Containers;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.List;

@Mixin(ServerPlayer.class)
public class ServerPlayerDeathMixin {
    @Unique
    private static int deathchest$dieCalls = 0;

    @Unique
    public static int getDeathChestDieCalls() {
        return deathchest$dieCalls;
    }

    @Inject(method = "die", at = @At("HEAD"))
    private void deathchest$onDie(DamageSource damageSource, CallbackInfo ci) {
        deathchest$dieCalls++;
        ServerPlayer self = (ServerPlayer) (Object) this;
        ServerLevel level = (ServerLevel) self.level();

        // Gather all items from the player's inventory (main, armor, offhand).
        Inventory inv = self.getInventory();
        List<ItemStack> items = new ArrayList<>();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (!s.isEmpty()) {
                items.add(s.copy());
                inv.setItem(i, ItemStack.EMPTY);
            }
        }
        if (items.isEmpty()) return;

        // Find a spot to place the chest (death pos, or above if occupied).
        BlockPos base = self.blockPosition();
        BlockPos p1 = base;
        if (!level.getBlockState(p1).canBeReplaced()) {
            p1 = base.above();
            if (!level.getBlockState(p1).canBeReplaced()) {
                // Can't place a chest; drop everything on the ground.
                for (ItemStack it : items) Containers.dropItemStack(level, base.getX() + 0.5, base.getY() + 0.5, base.getZ() + 0.5, it);
                return;
            }
        }

        // Place a double chest: two adjacent chests.
        Direction facing = Direction.NORTH;
        BlockPos p2 = p1.relative(facing.getClockWise()); // east-ish neighbor
        // ensure p2 is also replaceable; if not, fall back to single chest
        boolean doubleChest = level.getBlockState(p2).canBeReplaced();

        if (doubleChest) {
            BlockState chestStateL = Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, facing).setValue(ChestBlock.TYPE, ChestType.LEFT);
            BlockState chestStateR = Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, facing).setValue(ChestBlock.TYPE, ChestType.RIGHT);
            level.setBlock(p1, chestStateL, 3);
            level.setBlock(p2, chestStateR, 3);
        } else {
            BlockState chestState = Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, facing).setValue(ChestBlock.TYPE, ChestType.SINGLE);
            level.setBlock(p1, chestState, 3);
        }

        // Get the container (compound for double chest).
        net.minecraft.world.Container container = null;
        if (doubleChest) {
            container = ChestBlock.getContainer((ChestBlock) Blocks.CHEST, level.getBlockState(p1), level, p1, true);
        }
        if (container == null) {
            BlockEntity be = level.getBlockEntity(p1);
            container = (be instanceof ChestBlockEntity cbe) ? cbe : null;
        }
        if (container == null) {
            // Fallback: drop items.
            for (ItemStack it : items) Containers.dropItemStack(level, p1.getX() + 0.5, p1.getY() + 0.5, p1.getZ() + 0.5, it);
            return;
        }

        // Fill the container.
        int slot = 0;
        int size = container.getContainerSize();
        for (ItemStack it : items) {
            while (slot < size && !container.getItem(slot).isEmpty()) slot++;
            if (slot >= size) {
                // overflow: drop remaining
                Containers.dropItemStack(level, p1.getX() + 0.5, p1.getY() + 0.5, p1.getZ() + 0.5, it);
                continue;
            }
            container.setItem(slot, it);
            slot++;
        }
    }
}
