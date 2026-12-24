package cn.dancingsnow.neoecoae.integration.thunderbolt;

import appeng.api.crafting.IPatternDetails;
import appeng.api.networking.crafting.ICraftingService;
import cn.dancingsnow.neoecoae.api.me.network.ECOCraftingNetworkSettings;
import cn.dancingsnow.neoecoae.grid.crafting.pattern.ECOComponentInsensitiveProcessingPattern;
import com.moakiee.thunderbolt.api.crafting.PlanningRequest;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/** Captures live interface settings on the Grid thread and adapts only a foreign calculation's pattern view. */
public final class ECOThunderboltPlanningBridge {
    private ECOThunderboltPlanningBridge() {}

    public record Captured(@Nullable Object engineInput, Set<ResourceLocation> items) {
        public PlanningRequest adapt(PlanningRequest request) {
            var service = forCalculation(request.craftingService(), items);
            return new PlanningRequest(
                    request.level(), service, request.networkInventory(),
                    request.output(), request.requestedAmount(),
                    request.strategy(), request.requester()
            );
        }
    }

    public static @Nullable Object capture(PlanningRequest request, @Nullable Object engineInput) {
        if (!(request.craftingService() instanceof ECOCraftingNetworkSettings settings)) {
            return engineInput;
        }

        var items = settings.neoecoae$getFuzzyPlanningItemIds();
        return items.isEmpty() ? engineInput : new Captured(engineInput, Set.copyOf(items));
    }

    private static ICraftingService forCalculation(ICraftingService service, Set<ResourceLocation> snapshot) {
        Map<IPatternDetails, IPatternDetails> patterns = new IdentityHashMap<>();
        return (ICraftingService) Proxy.newProxyInstance(ICraftingService.class.getClassLoader(),
            new Class<?>[] {ICraftingService.class}, (proxy, method, args) -> {
                if (method.getDeclaringClass() == Object.class) {
                    return switch (method.getName()) {
                        case "equals" -> proxy == args[0];
                        case "hashCode" -> System.identityHashCode(proxy);
                        default -> service.toString();
                    };
                }
                try {
                    Object result = method.invoke(service, args);
                    if (method.getName().equals("getCraftingFor") && result instanceof Collection<?> offered) {
                        return offered.stream().map(IPatternDetails.class::cast).map(pattern ->
                            patterns.computeIfAbsent(pattern,
                                source -> ECOComponentInsensitiveProcessingPattern.of(source, snapshot))).toList();
                    }
                    return result;
                } catch (InvocationTargetException failed) {
                    throw failed.getCause();
                }
            });
    }
}
