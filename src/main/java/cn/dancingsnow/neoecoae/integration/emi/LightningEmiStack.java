package cn.dancingsnow.neoecoae.integration.emi;

import appeng.api.integrations.emi.EmiStackConverter;
import appeng.api.stacks.GenericStack;
import com.moakiee.ae2lt.me.key.LightningKey;
import dev.emi.emi.api.stack.EmiStack;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** The wrapper supplies the icon and tooltip. AE2 transfers the voltage key and EMI ingredient amount. */
final class LightningEmiStack extends EmiStack {
    static final EmiStackConverter CONVERTER = new EmiStackConverter() {
        @Override
        public Class<?> getKeyType() {
            return LightningKey.class;
        }

        @Override
        public @Nullable EmiStack toEmiStack(GenericStack stack) {
            return stack.what() instanceof LightningKey key ? new LightningEmiStack(key, stack.amount()) : null;
        }

        @Override
        public @Nullable GenericStack toGenericStack(EmiStack stack) {
            var key = stack.getKeyOfType(LightningKey.class);
            return key == null ? null : new GenericStack(key, stack.getAmount());
        }
    };

    private final LightningKey key;

    private LightningEmiStack(LightningKey key, long amount) {
        this.key = key;
        this.amount = amount;
    }

    @Override
    public LightningKey getKey() {
        return key;
    }

    @Override
    public ResourceLocation getId() {
        return key.getId();
    }

    @Override
    public DataComponentPatch getComponentChanges() {
        return DataComponentPatch.EMPTY;
    }

    @Override
    public boolean isEmpty() {
        return amount <= 0;
    }

    @Override
    public EmiStack copy() {
        return new LightningEmiStack(key, amount).setChance(chance).comparison(comparison).setRemainder(getRemainder().copy());
    }

    private EmiStack display() {
        return EmiStack.of(GenericStack.wrapInItemStack(key, amount));
    }

    @Override
    public Component getName() {
        return key.getDisplayName();
    }

    @Override
    public List<Component> getTooltipText() {
        return display().getTooltipText();
    }

    @Override
    public void render(GuiGraphics graphics, int x, int y, float delta, int flags) {
        display().render(graphics, x, y, delta, flags);
    }
}
