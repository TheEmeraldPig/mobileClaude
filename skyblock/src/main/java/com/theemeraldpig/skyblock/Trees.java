package com.theemeraldpig.skyblock;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.List;
import java.util.Queue;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;

public final class Trees {
    private static final int MAX_LOGS = 200;

    private Trees() {}

    /**
     * The other logs of the tree that has a log at start, or nothing when it isn't a tree.
     * A tree needs leaves that grew by themselves, so log houses are safe.
     */
    public static List<BlockPos> logs(ServerLevel level, BlockPos start) {
        Set<BlockPos> seen = new HashSet<>(Set.of(start)), leaves = new HashSet<>();
        Queue<BlockPos> open = new ArrayDeque<>(Set.of(start));
        while (!open.isEmpty()) {
            for (BlockPos near : BlockPos.betweenClosed(open.peek().offset(-1, -1, -1), open.poll().offset(1, 1, 1))) {
                if (seen.contains(near) || Math.abs(near.getX() - start.getX()) > 6 || Math.abs(near.getZ() - start.getZ()) > 6) continue;
                BlockState s = level.getBlockState(near);
                if (s.getBlock() instanceof LeavesBlock && !s.getValue(LeavesBlock.PERSISTENT)) leaves.add(near.immutable());
                if (!s.is(BlockTags.LOGS)) continue;
                if (seen.size() >= MAX_LOGS) return List.of();
                seen.add(near.immutable());
                open.add(near.immutable());
            }
        }
        seen.remove(start);
        return leaves.size() < 5 ? List.of() : List.copyOf(seen);
    }
}
