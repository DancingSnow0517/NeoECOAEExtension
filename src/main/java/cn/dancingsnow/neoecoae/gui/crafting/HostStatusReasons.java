package cn.dancingsnow.neoecoae.gui.crafting;

import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;

final class HostStatusReasons {
    private HostStatusReasons() {
    }

    static Map<String, Object[]> parse(Component status, String reasonPrefix) {
        var reasons = new LinkedHashMap<String, Object[]>();
        for (var sibling : status.getSiblings()) {
            if (sibling.getContents() instanceof TranslatableContents contents
                    && contents.getKey().startsWith(reasonPrefix)) {
                reasons.put(contents.getKey().substring(reasonPrefix.length()), contents.getArgs());
            }
        }
        return reasons;
    }

    static int intArg(Object[] args, int index, int fallback) {
        if (index >= args.length) {
            return fallback;
        }
        var arg = args[index];
        if (arg instanceof Number number) {
            return number.intValue();
        }

        String text = arg instanceof Component component ? component.getString() : String.valueOf(arg);
        try {
            return Integer.parseInt(text.trim());
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }
}
