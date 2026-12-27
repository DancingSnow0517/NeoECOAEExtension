package cn.dancingsnow.neoecoae.integration.jade.provider;

import appeng.api.stacks.AmountFormat;
import appeng.api.stacks.GenericStack;
import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.block.entity.workstation.LargeIntegratedWorkingStationBlockEntity;
import cn.dancingsnow.neoecoae.block.entity.workstation.LargeIntegratedWorkingStationBlockEntity.ActiveJob;
import cn.dancingsnow.neoecoae.block.entity.workstation.LargeWorkstationInterfaceBlockEntity;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.IServerDataProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.TooltipPosition;
import snownee.jade.api.config.IPluginConfig;

/**
 * Displays active queued batch outputs on the Large Workstation Smart Pattern Bus.
 */
public final class EcoLargeWorkstationInterfaceProvider {
    public static final Identifier UID = NeoECOAE.id("large_workstation_active_tasks");
    private static final String TAG_TASKS = "workstationActiveTasks";
    private static final int MAX_DISPLAY_TASKS = 5;

    private EcoLargeWorkstationInterfaceProvider() {
    }

    public enum Data implements IServerDataProvider<BlockAccessor> {
        INSTANCE;

        @Override
        public void appendServerData(CompoundTag data, BlockAccessor accessor) {
            if (!(accessor.getBlockEntity() instanceof LargeWorkstationInterfaceBlockEntity iface)
                || iface.getLevel() == null) {
                return;
            }
            LargeIntegratedWorkingStationBlockEntity controller = iface.findController();
            if (controller == null || !controller.isMultiblockFormed()) {
                return;
            }
            var ops = iface.getLevel().registryAccess().createSerializationContext(NbtOps.INSTANCE);
            ListTag encodedTasks = new ListTag();
            List<ActiveJob> jobs = controller.activeJobs();
            int count = Math.min(MAX_DISPLAY_TASKS, jobs.size());
            for (int i = 0; i < count; i++) {
                ActiveJob job = jobs.get(i);
                if (job.outputs().isEmpty()) {
                    continue;
                }
                GenericStack primary = job.outputs().getFirst();
                long totalAmount = Math.max(1L, primary.amount()) * Math.max(1L, job.craftCount());
                GenericStack scaled = new GenericStack(primary.what(), totalAmount);
                GenericStack.CODEC.encodeStart(ops, scaled).result().ifPresent(encodedTasks::add);
            }
            data.put(TAG_TASKS, encodedTasks);
        }

        @Override
        public Identifier getUid() {
            return UID;
        }
    }

    public enum Tooltip implements IBlockComponentProvider {
        INSTANCE;

        @Override
        public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
            CompoundTag data = accessor.getServerData();
            if (!data.contains(TAG_TASKS) || accessor.getLevel() == null) {
                return;
            }
            tooltip.add(Component.translatable("jade.neoecoae.large_workstation.active_tasks")
                .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD));
            ListTag tasks = data.getListOrEmpty(TAG_TASKS);
            if (tasks.isEmpty()) {
                tooltip.add(Component.translatable("jade.neoecoae.large_workstation.active_tasks.empty")
                    .withStyle(ChatFormatting.GRAY));
                return;
            }
            var ops = accessor.getLevel().registryAccess().createSerializationContext(NbtOps.INSTANCE);
            for (int i = 0; i < tasks.size(); i++) {
                GenericStack stack = GenericStack.CODEC.parse(ops, tasks.get(i)).result().orElse(null);
                if (stack == null || stack.amount() <= 0L) {
                    continue;
                }
                MutableComponent line = stack.what().getDisplayName().copy().withStyle(ChatFormatting.WHITE);
                line.append(Component.literal(" × " + stack.what().formatAmount(stack.amount(), AmountFormat.SLOT))
                    .withStyle(ChatFormatting.YELLOW));
                tooltip.add(line);
            }
        }

        @Override
        public int getDefaultPriority() {
            return TooltipPosition.TAIL;
        }

        @Override
        public Identifier getUid() {
            return UID;
        }
    }
}
