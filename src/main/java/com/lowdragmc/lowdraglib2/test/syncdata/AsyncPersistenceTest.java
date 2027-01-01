package com.lowdragmc.lowdraglib2.test.syncdata;

import com.lowdragmc.lowdraglib2.LDLib2;
import com.lowdragmc.lowdraglib2.async.AsyncThreadData;
import com.lowdragmc.lowdraglib2.syncdata.ref.IRef;
import com.lowdragmc.lowdraglib2.test.syncdata.bench.SyncBenchBlock;
import com.lowdragmc.lowdraglib2.test.syncdata.bench.SyncBenchBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.concurrent.locks.LockSupport;

/**
 * Persistence of a block entity synced by the async thread, which runs on real time rather than on ticks.
 */
@GameTestHolder(LDLib2.MOD_ID)
public class AsyncPersistenceTest {
    private static final int PERIODS = 5;
    private static final long GIVE_UP_NANOS = 5_000_000_000L;
    private static final long TICK_NANOS = 2_000_000L;

    @GameTest(template = "empty", batch = "ldlib2_async_persistence", timeoutTicks = 6000)
    @PrefixGameTestTemplate(false)
    public static void changesFoundInOnePeriodMarkTheBlockEntityChangedOnce(GameTestHelper helper) {
        var pos = new BlockPos(1, 2, 1);
        helper.setBlock(pos, SyncBenchBlock.BLOCK);
        SyncBenchBlockEntity be = helper.getBlockEntity(pos);
        var step = new int[1];
        var periods = new Periods(helper);
        var changedAt = new long[1];
        helper.onEachTick(() -> {
            long now = System.nanoTime();
            periods.tick();
            if (step[0] == 0 && periods.passed(PERIODS)) {
                be.setChangedCalls = 0;
                be.tier++;
                be.energy--;
                be.logic.progress++;
                be.logic.working = !be.logic.working;
                step[0] = 1;
                changedAt[0] = now;
            } else if (step[0] == 1 && (be.setChangedCalls > 0 || now - changedAt[0] >= GIVE_UP_NANOS)) {
                step[0] = 2;
                periods.restart();
            } else if (step[0] == 2 && periods.passed(PERIODS)) {
                // normally found in one period, in two if a period starts between the writes
                if (be.setChangedCalls < 1 || be.setChangedCalls > 2) {
                    helper.fail("four persisted changes found by the async thread caused " + be.setChangedCalls + " setChanged calls");
                }
                be.setChangedCalls = 0;
                be.markDirty("tier");
                if (be.setChangedCalls != 1) {
                    helper.fail("markDirty on the server thread caused " + be.setChangedCalls + " setChanged calls right away");
                }
                helper.setBlock(pos, Blocks.AIR);
                helper.succeed();
                return;
            }
            long wait;
            while ((wait = now + TICK_NANOS - System.nanoTime()) > 0) {
                LockSupport.parkNanos(wait);
            }
        });
    }

    @GameTest(template = "empty", batch = "ldlib2_async_persistence", timeoutTicks = 6000)
    @PrefixGameTestTemplate(false)
    public static void unwatchedChangesWaitUnsentButArePersisted(GameTestHelper helper) {
        var pos = new BlockPos(3, 2, 1);
        helper.setBlock(pos, SyncBenchBlock.BLOCK);
        SyncBenchBlockEntity be = helper.getBlockEntity(pos);
        var chunk = helper.getLevel().getChunkAt(be.getBlockPos());
        var step = new int[1];
        var periods = new Periods(helper);
        // a first change gets the chunk looked at, and found unwatched, since no player is in a gametest
        be.energy--;
        helper.onEachTick(() -> {
            long now = System.nanoTime();
            periods.tick();
            if (step[0] == 0 && periods.passed(PERIODS)) {
                chunk.setUnsaved(false);
                be.setChangedCalls = 0;
                be.tier++;
                be.logic.progress++;
                step[0] = 1;
                periods.restart();
            } else if (step[0] == 1 && periods.passed(2 * PERIODS)) {
                if (!chunk.isUnsaved()) helper.fail("changes nobody watched were not persisted");
                if (be.setChangedCalls < 1 || be.setChangedCalls > 2) {
                    helper.fail("two changes, waiting unsent for ten periods, caused " + be.setChangedCalls + " setChanged calls");
                }
                for (var name : new String[]{"tier", "logic"}) {
                    if (!syncRef(be, name).isSyncDirty()) helper.fail(name + " was sent or dropped instead of waiting for a watcher");
                }
                helper.setBlock(pos, Blocks.AIR);
                helper.succeed();
                return;
            }
            long wait;
            while ((wait = now + TICK_NANOS - System.nanoTime()) > 0) {
                LockSupport.parkNanos(wait);
            }
        });
    }

    /**
     * Counts the async periods whose work for the server thread is done. The thread may start late on a busy machine and
     * then catch up with several periods at once.
     */
    private static final class Periods {
        private final AsyncThreadData async;
        private long start, seen, done;

        private Periods(GameTestHelper helper) {
            async = AsyncThreadData.getOrCreate(helper.getLevel());
            restart();
            seen = done = start;
        }

        private void restart() {
            start = async.getPeriodID();
        }

        private void tick() {
            done = seen;
            seen = async.getPeriodID();
        }

        private boolean passed(int count) {
            return done - start >= count;
        }
    }

    private static IRef<?> syncRef(SyncBenchBlockEntity be, String name) {
        for (var ref : be.getSyncStorage().getSyncFields()) {
            if (ref.getKey().getName().equals(name)) return ref;
        }
        throw new IllegalArgumentException(name);
    }
}
