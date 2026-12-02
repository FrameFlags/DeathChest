package itamio.deathchest;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.ChestBlock;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.block.enums.ChestType;
import net.minecraft.entity.ItemEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.world.GameMode;

import itamio.deathchest.mixin.ServerPlayerDeathMixin;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

public final class DeathChestSelfTest {
    private static final AtomicBoolean STARTED = new AtomicBoolean(false);
    private static final AtomicBoolean FINISHED = new AtomicBoolean(false);
    private static String variant = "unknown";
    private static String caseName = "double";
    private static ServerPlayerEntity target;
    private static int startTick = -1;
    private static int actionTick = -1;
    private static int dieCallsBefore = -1;
    private static BlockPos chestPos;
    private static boolean doubleChest;
    private static List<ItemStack> expected = new ArrayList<>();

    private DeathChestSelfTest() {}

    public static void init(String variantId) {
        variant = variantId;
        caseName = System.getProperty("deathchest.selftest.case", "double").trim().toLowerCase();
        DeathChestMod.LOGGER.info("[DeathChestSelfTest] enabled variant={} case={}", variant, caseName);
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            if (STARTED.compareAndSet(false, true)) {
                target = handler.getPlayer();
                startTick = server.getTicks();
                DeathChestMod.LOGGER.info("[DeathChestSelfTest] player joined, scheduling test");
            }
        });
        ServerTickEvents.END_SERVER_TICK.register(DeathChestSelfTest::onTick);
    }

    private static void onTick(MinecraftServer server) {
        if (FINISHED.get() || !STARTED.get()) return;
        int tick = server.getTicks();
        if (startTick >= 0 && tick - startTick > 20 * 90) {
            fail("timeout");
            return;
        }
        ServerPlayerEntity player = target;
        if (player == null || player.isRemoved()) {
            if (tick - startTick > 20 * 30) fail("player_missing");
            return;
        }
        ServerWorld world = (ServerWorld) player.getEntityWorld();
        if (actionTick < 0) {
            if (tick - startTick < 40) return; // let world settle
            try {
                runScenario(world, player);
                actionTick = tick;
            } catch (Throwable t) {
                fail("scenario_error:" + sanitize(t));
            }
            return;
        }
        if (tick < actionTick + 20) return; // wait for death/chest processing
        try {
            verify(world, player);
        } catch (Throwable t) {
            fail("verify_error:" + sanitize(t));
        }
    }

    private static void runScenario(ServerWorld world, ServerPlayerEntity player) {
        player.changeGameMode(GameMode.SURVIVAL);
        player.setHealth(20.0F);
        player.getInventory().clear();
        player.clearStatusEffects();
        BlockPos base = player.getBlockPos();
        if (base.getY() < world.getBottomY() + 5) base = new BlockPos(base.getX(), world.getBottomY() + 5, base.getZ());
        BlockPos p1 = base;
        BlockPos p2 = p1.offset(Direction.EAST);
        clearArea(world, p1, 3);

        expected = new ArrayList<>();
        if ("overflow".equals(caseName)) {
            world.setBlockState(p2, Blocks.BEDROCK.getDefaultState(), 3);
            for (int i = 0; i < 30; i++) {
                ItemStack stack = overflowStack(i);
                expected.add(stack.copy());
                placeInInventory(player, i, stack.copy());
            }
            doubleChest = false;
        } else {
            caseName = "double";
            expected.add(new ItemStack(Items.DIAMOND, 7));
            expected.add(new ItemStack(Items.IRON_INGOT, 32));
            expected.add(new ItemStack(Items.GOLDEN_APPLE, 3));
            for (int i = 0; i < expected.size(); i++) {
                placeInInventory(player, i, expected.get(i).copy());
            }
            doubleChest = true;
        }
        chestPos = p1.toImmutable();
        player.teleport(world, p1.getX() + 0.5, p1.getY(), p1.getZ() + 0.5, java.util.Set.of(), player.getYaw(), player.getPitch(), false);
        dieCallsBefore = ServerPlayerDeathMixin.getDeathChestDieCalls();
        DeathChestMod.LOGGER.info("[DeathChestSelfTest] triggering death at {} case={} inv={}", p1, caseName, countInventory(player));

        boolean damaged = player.damage(world, world.getDamageSources().generic(), 1000.0F);
        if (!damaged && player.isAlive()) {
            DeathChestMod.LOGGER.warn("[DeathChestSelfTest] damage() returned false; player still alive");
        }
    }

    private static ItemStack overflowStack(int i) {
        ItemStack[] choices = new ItemStack[] {
            new ItemStack(Items.DIAMOND), new ItemStack(Items.IRON_INGOT), new ItemStack(Items.GOLD_INGOT), new ItemStack(Items.EMERALD),
            new ItemStack(Items.COAL), new ItemStack(Items.REDSTONE), new ItemStack(Items.LAPIS_LAZULI), new ItemStack(Items.QUARTZ),
            new ItemStack(Items.STICK), new ItemStack(Items.APPLE), new ItemStack(Items.BREAD), new ItemStack(Items.ARROW),
            new ItemStack(Items.BONE), new ItemStack(Items.STRING), new ItemStack(Items.FEATHER), new ItemStack(Items.GUNPOWDER),
            new ItemStack(Items.ROTTEN_FLESH), new ItemStack(Items.ENDER_PEARL), new ItemStack(Items.BLAZE_ROD), new ItemStack(Items.SLIME_BALL),
            new ItemStack(Items.COPPER_INGOT), new ItemStack(Items.AMETHYST_SHARD), new ItemStack(Items.GOLD_NUGGET), new ItemStack(Items.IRON_NUGGET),
            new ItemStack(Items.PAPER), new ItemStack(Items.BOOK), new ItemStack(Items.CLAY_BALL), new ItemStack(Items.FLINT),
            new ItemStack(Items.SUGAR), new ItemStack(Items.EGG)
        };
        return choices[i % choices.length].copy();
    }

    private static void placeInInventory(ServerPlayerEntity player, int slot, ItemStack stack) {
        player.getInventory().setStack(slot, stack);
    }

    private static void clearArea(ServerWorld world, BlockPos base, int radius) {
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dy = -2; dy <= 4; dy++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    BlockPos p = base.add(dx, dy, dz);
                    if (Math.abs(dx) <= 1 && Math.abs(dz) <= 1 && dy <= 1) {
                        world.setBlockState(p, Blocks.AIR.getDefaultState(), 3);
                    }
                }
            }
        }
        world.setBlockState(base.down(), Blocks.STONE.getDefaultState(), 3);
        world.setBlockState(base.down().east(), Blocks.STONE.getDefaultState(), 3);
    }

    private static void verify(ServerWorld world, ServerPlayerEntity player) {
        if (ServerPlayerDeathMixin.getDeathChestDieCalls() <= dieCallsBefore) {
            fail("mixin_not_invoked");
            return;
        }
        BlockState state1 = world.getBlockState(chestPos);
        if (!state1.isOf(Blocks.CHEST)) {
            fail("missing_chest");
            return;
        }
        ChestType type1 = state1.contains(ChestBlock.CHEST_TYPE) ? state1.get(ChestBlock.CHEST_TYPE) : ChestType.SINGLE;
        BlockPos p2 = chestPos.offset(Direction.EAST);
        BlockState state2 = world.getBlockState(p2);
        boolean hasSecond = state2.isOf(Blocks.CHEST);

        List<ItemStack> found = new ArrayList<>();
        Box box = new Box(chestPos).expand(4.0);
        List<ItemEntity> drops = world.getEntitiesByClass(ItemEntity.class, box, e -> true);

        if ("overflow".equals(caseName)) {
            if (hasSecond) { fail("overflow_should_be_single_chest"); return; }
            if (type1 != ChestType.SINGLE) { fail("single_chest_type_wrong:" + type1); return; }
            Inventory c = getContainer(world, chestPos);
            if (c == null) { fail("missing_container"); return; }
            collectContainer(c, found);
            if (!inventoryEmpty(player)) { fail("player_inventory_not_cleared"); return; }
            if (!containsAll(expected, found)) { fail("chest_missing_expected"); return; }
            List<ItemStack> remaining = subtract(expected, found);
            if (!containsAll(remaining, stacksFromEntities(drops))) { fail("overflow_drops_missing"); return; }
            if (!containsAll(stacksFromEntities(drops), remaining)) { fail("unexpected_drops"); return; }
            pass();
            return;
        }

        // double case
        if (!hasSecond) { fail("missing_second_chest"); return; }
        ChestType type2 = state2.contains(ChestBlock.CHEST_TYPE) ? state2.get(ChestBlock.CHEST_TYPE) : ChestType.SINGLE;
        if (type1 != ChestType.LEFT || type2 != ChestType.RIGHT) {
            fail("bad_chest_types:" + type1 + "/" + type2);
            return;
        }
        Inventory c = ChestBlock.getInventory((ChestBlock) Blocks.CHEST, state1, world, chestPos, true);
        if (c == null) { fail("missing_double_container"); return; }
        if (c.size() < 54) { fail("container_too_small:" + c.size()); return; }
        collectContainer(c, found);
        if (!inventoryEmpty(player)) { fail("player_inventory_not_cleared"); return; }
        if (!containsAll(expected, found)) { fail("chest_missing_expected"); return; }
        if (!containsAll(found, expected)) { fail("chest_has_unexpected"); return; }
        pass();
    }

    private static Inventory getContainer(ServerWorld world, BlockPos pos) {
        BlockState state = world.getBlockState(pos);
        if (state.getBlock() instanceof ChestBlock chest) {
            Inventory c = ChestBlock.getInventory(chest, state, world, pos, true);
            if (c != null) return c;
        }
        if (world.getBlockEntity(pos) instanceof ChestBlockEntity be) return be;
        return null;
    }

    private static void collectContainer(Inventory c, List<ItemStack> out) {
        for (int i = 0; i < c.size(); i++) {
            ItemStack s = c.getStack(i);
            if (!s.isEmpty()) out.add(s.copy());
        }
    }

    private static boolean inventoryEmpty(ServerPlayerEntity player) {
        for (int i = 0; i < player.getInventory().size(); i++) {
            if (!player.getInventory().getStack(i).isEmpty()) return false;
        }
        return true;
    }

    private static int countInventory(ServerPlayerEntity player) {
        int n = 0;
        for (int i = 0; i < player.getInventory().size(); i++) {
            if (!player.getInventory().getStack(i).isEmpty()) n += player.getInventory().getStack(i).getCount();
        }
        return n;
    }

    private static List<ItemStack> stacksFromEntities(List<ItemEntity> entities) {
        List<ItemStack> out = new ArrayList<>();
        for (ItemEntity e : entities) out.add(e.getStack().copy());
        return out;
    }

    private static boolean containsAll(List<ItemStack> required, List<ItemStack> available) {
        List<ItemStack> avail = copyList(available);
        outer:
        for (ItemStack req : required) {
            for (int i = 0; i < avail.size(); i++) {
                ItemStack a = avail.get(i);
                if (ItemStack.areItemsAndComponentsEqual(req, a) && a.getCount() == req.getCount()) {
                    avail.remove(i);
                    continue outer;
                }
            }
            int need = req.getCount();
            for (int i = 0; i < avail.size() && need > 0; i++) {
                ItemStack a = avail.get(i);
                if (ItemStack.areItemsAndComponentsEqual(req, a)) {
                    int take = Math.min(need, a.getCount());
                    a.decrement(take);
                    need -= take;
                    if (a.isEmpty()) { avail.remove(i); i--; }
                }
            }
            if (need != 0) return false;
        }
        return true;
    }

    private static List<ItemStack> subtract(List<ItemStack> all, List<ItemStack> taken) {
        List<ItemStack> rem = copyList(all);
        for (ItemStack t : taken) {
            int need = t.getCount();
            for (int i = 0; i < rem.size() && need > 0; i++) {
                ItemStack r = rem.get(i);
                if (ItemStack.areItemsAndComponentsEqual(r, t)) {
                    int take = Math.min(need, r.getCount());
                    r.decrement(take);
                    need -= take;
                    if (r.isEmpty()) { rem.remove(i); i--; }
                }
            }
        }
        rem.removeIf(ItemStack::isEmpty);
        return rem;
    }

    private static List<ItemStack> copyList(List<ItemStack> in) {
        List<ItemStack> out = new ArrayList<>();
        for (ItemStack s : in) out.add(s.copy());
        return out;
    }

    private static String sanitize(Throwable t) {
        String m = t.getClass().getSimpleName();
        String msg = t.getMessage();
        if (msg != null && !msg.isBlank()) m += ":" + msg.replaceAll("[^A-Za-z0-9_.,:-]", "_");
        if (m.length() > 120) m = m.substring(0, 120);
        return m;
    }

    private static void pass() {
        emit("PASS", "ok");
    }

    private static void fail(String reason) {
        emit("FAIL", reason);
    }

    private static void emit(String verdict, String reason) {
        if (!FINISHED.compareAndSet(false, true)) return;
        String line = "DEATHCHEST_TEST_RESULT: " + verdict + " variant=" + variant + " case=" + caseName + " reason=" + reason;
        DeathChestMod.LOGGER.info(line);
        System.out.println(line);
        try {
            Path out = Path.of(System.getProperty("deathchest.result", "deathchest-result.txt"));
            Path tmp = out.resolveSibling(out.getFileName().toString() + ".tmp");
            Files.writeString(tmp, line + System.lineSeparator(), StandardCharsets.UTF_8);
            Files.move(tmp, out, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (Throwable t) {
            try {
                Files.writeString(Path.of("deathchest-result.txt"), line + System.lineSeparator(), StandardCharsets.UTF_8);
            } catch (Throwable ignored) {}
        }
    }
}
