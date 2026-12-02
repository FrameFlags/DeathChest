package itamio.deathchest.mixin;

import net.minecraft.block.Blocks;
import net.minecraft.block.ChestBlock;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.block.enums.ChestType;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.inventory.Inventory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.List;

@Mixin(ServerPlayerEntity.class)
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
        ServerPlayerEntity self = (ServerPlayerEntity) (Object) this;
        ServerWorld world = (ServerWorld) self.getEntityWorld();

        PlayerInventory inv = self.getInventory();
        List<ItemStack> items = new ArrayList<>();
        for (int i = 0; i < inv.size(); i++) {
            ItemStack s = inv.getStack(i);
            if (!s.isEmpty()) {
                items.add(s.copy());
                inv.setStack(i, ItemStack.EMPTY);
            }
        }
        if (items.isEmpty()) return;

        BlockPos base = self.getBlockPos();
        BlockPos p1 = base;
        if (!world.getBlockState(p1).isReplaceable()) {
            p1 = base.up();
            if (!world.getBlockState(p1).isReplaceable()) {
                for (ItemStack it : items) {
                    net.minecraft.entity.ItemEntity ie = new net.minecraft.entity.ItemEntity(world, base.getX() + 0.5, base.getY() + 0.5, base.getZ() + 0.5, it);
                    world.spawnEntity(ie);
                }
                return;
            }
        }

        Direction facing = Direction.NORTH;
        BlockPos p2 = p1.offset(facing.rotateYClockwise());
        boolean doubleChest = world.getBlockState(p2).isReplaceable();

        if (doubleChest) {
            net.minecraft.block.BlockState chestStateL = Blocks.CHEST.getDefaultState().with(ChestBlock.FACING, facing).with(ChestBlock.CHEST_TYPE, ChestType.LEFT);
            net.minecraft.block.BlockState chestStateR = Blocks.CHEST.getDefaultState().with(ChestBlock.FACING, facing).with(ChestBlock.CHEST_TYPE, ChestType.RIGHT);
            world.setBlockState(p1, chestStateL, 3);
            world.setBlockState(p2, chestStateR, 3);
        } else {
            net.minecraft.block.BlockState chestState = Blocks.CHEST.getDefaultState().with(ChestBlock.FACING, facing).with(ChestBlock.CHEST_TYPE, ChestType.SINGLE);
            world.setBlockState(p1, chestState, 3);
        }

        Inventory container = null;
        if (doubleChest) {
            container = ChestBlock.getInventory((ChestBlock) Blocks.CHEST, world.getBlockState(p1), world, p1, true);
        }
        if (container == null) {
            BlockEntity be = world.getBlockEntity(p1);
            container = (be instanceof ChestBlockEntity cbe) ? cbe : null;
        }
        if (container == null) {
            for (ItemStack it : items) {
                net.minecraft.entity.ItemEntity ie = new net.minecraft.entity.ItemEntity(world, p1.getX() + 0.5, p1.getY() + 0.5, p1.getZ() + 0.5, it);
                world.spawnEntity(ie);
            }
            return;
        }

        int slot = 0;
        int size = container.size();
        for (ItemStack it : items) {
            while (slot < size && !container.getStack(slot).isEmpty()) slot++;
            if (slot >= size) {
                net.minecraft.entity.ItemEntity ie = new net.minecraft.entity.ItemEntity(world, p1.getX() + 0.5, p1.getY() + 0.5, p1.getZ() + 0.5, it);
                world.spawnEntity(ie);
                continue;
            }
            container.setStack(slot, it);
            slot++;
        }
    }
}
