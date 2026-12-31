package shanhaiscroll.mixin;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * Pure-Java pre-launch mixin configuration tree with zero MC/Forge dependencies.
 * Resolution precedence:
 *   mixin.<group>.<SimpleMixinName> > mixin.<group> > mixin.enabled > true
 */
public final class MixinGuardConfig {
    private static final String KEY_GLOBAL_ENABLED = "mixin.enabled";
    private static final String KEY_PREFLIGHT = "mixin.preflight";
    private static final String PREFIX_MIXIN = "mixin.";

    private static final String DEFAULT_TEMPLATE = """
            # ShanhaiScroll pre-launch mixin guard configuration
            # Precedence: mixin.<group>.<SimpleMixinName> > mixin.<group> > mixin.enabled > true
            # Restart the game after changing this file.
            #
            # Global switch (default: true)
            # mixin.enabled=true
            #
            # Zero-classload ASM signature preflight check (default: true)
            # Skips any mixin whose required target class/method/field is missing (Fail-Open).
            # mixin.preflight=true
            #
            # Per-group switches (default: true)
            # mixin.mts=true
            # mixin.tacz=true
            # mixin.geckolib=true
            # mixin.sbm=true
            # mixin.tlm=true
            # mixin.ysm=true
            # mixin.hud=true
            #
            # Per-mixin leaf override example:
            # mixin.hud.HudJourneyMapMiniMapMixin=false
            """;

    private final boolean globalEnabled;
    private final boolean preflightEnabled;
    private final Map<String, Boolean> overrides;

    private MixinGuardConfig(boolean globalEnabled, boolean preflightEnabled, Map<String, Boolean> overrides) {
        this.globalEnabled = globalEnabled;
        this.preflightEnabled = preflightEnabled;
        this.overrides = overrides;
    }

    public static MixinGuardConfig defaults() {
        return new MixinGuardConfig(true, true, Collections.emptyMap());
    }

    public static MixinGuardConfig load(Path file) {
        if (file == null) {
            return defaults();
        }
        try {
            if (!Files.exists(file)) {
                try {
                    Path parent = file.getParent();
                    if (parent != null) {
                        Files.createDirectories(parent);
                    }
                    Files.writeString(file, DEFAULT_TEMPLATE, StandardCharsets.UTF_8);
                } catch (Throwable ignored) {
                }
                return defaults();
            }
            String content = Files.readString(file, StandardCharsets.UTF_8);
            return parse(content);
        } catch (Throwable ignored) {
            return defaults();
        }
    }

    public static MixinGuardConfig parse(String content) {
        if (content == null || content.isEmpty()) {
            return defaults();
        }
        boolean globalEnabled = true;
        boolean preflightEnabled = true;
        Map<String, Boolean> overrides = new HashMap<>();

        String normalized = content.charAt(0) == '\uFEFF' ? content.substring(1) : content;
        String[] lines = normalized.split("\\R");
        for (String rawLine : lines) {
            String line = rawLine.trim();
            if (line.isEmpty() || line.startsWith("#") || line.startsWith("!")) {
                continue;
            }
            int eq = line.indexOf('=');
            if (eq <= 0) {
                continue;
            }
            String key = line.substring(0, eq).trim();
            String val = line.substring(eq + 1).trim();
            Boolean parsed = parseBoolean(val);
            if (parsed == null) {
                continue;
            }
            if (KEY_GLOBAL_ENABLED.equals(key)) {
                globalEnabled = parsed;
            } else if (KEY_PREFLIGHT.equals(key)) {
                preflightEnabled = parsed;
            } else if (key.startsWith(PREFIX_MIXIN)) {
                overrides.put(key, parsed);
            }
        }
        return new MixinGuardConfig(globalEnabled, preflightEnabled, overrides);
    }

    private static Boolean parseBoolean(String value) {
        if ("true".equalsIgnoreCase(value)) {
            return Boolean.TRUE;
        }
        if ("false".equalsIgnoreCase(value)) {
            return Boolean.FALSE;
        }
        return null;
    }

    public boolean isGlobalEnabled() {
        return globalEnabled;
    }

    public boolean isPreflightEnabled() {
        return preflightEnabled;
    }

    public boolean isGroupEnabled(String group) {
        if (group != null && !group.isEmpty()) {
            Boolean groupVal = overrides.get(PREFIX_MIXIN + group);
            if (groupVal != null) {
                return groupVal;
            }
        }
        return globalEnabled;
    }

    public boolean isEnabled(String group, String simpleName) {
        if (group != null && !group.isEmpty()) {
            if (simpleName != null && !simpleName.isEmpty()) {
                Boolean leafVal = overrides.get(PREFIX_MIXIN + group + "." + simpleName);
                if (leafVal != null) {
                    return leafVal;
                }
            }
            Boolean groupVal = overrides.get(PREFIX_MIXIN + group);
            if (groupVal != null) {
                return groupVal;
            }
        }
        return globalEnabled;
    }
}
