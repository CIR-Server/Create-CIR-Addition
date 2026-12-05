package com.cirserver.createciraddition.i18n;

import com.cirserver.createciraddition.CreateCIRAddition;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.GsonHelper;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * Built-in server-side translations for Create CIR Addition.
 *
 * <p>The catalog is bundled in the jar under {@code /create_cir_addition/lang/}. A player picks a
 * language with {@code /cir language}; {@code auto} follows the client's own language. When a
 * client language has no catalog (e.g. {@code de_de}) we fall back by stripping subtags and
 * finally land on {@code en_us}.
 *
 * <p>Chat text produced here is already translated on the server, then handed to
 * {@link Component#translatableWithFallback} so argument substitution still happens on the
 * client. Players who have the matching key in their own resources see their version; everyone
 * else sees the server-rendered fallback.
 */
public final class CirLanguage {
    public static final String AUTO = "auto";
    private static final String RESOURCE_DIR = "/create_cir_addition/lang/";

    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, CreateCIRAddition.MOD_ID);

    private static final Supplier<AttachmentType<String>> PREFERENCE = ATTACHMENTS.register("language",
            () -> AttachmentType.builder(() -> AUTO).serialize(Codec.STRING).copyOnDeath().build());

    private static final Map<String, CirLanguage> LANGUAGES;
    private static final List<CirLanguage> SUPPORTED;
    private static final List<String> OPTIONS;
    private static final CirLanguage ENGLISH;

    static {
        Map<String, CirLanguage> languages = new HashMap<>();
        List<CirLanguage> supported = new ArrayList<>();
        List<String> options = new ArrayList<>();
        options.add(AUTO);
        for (var definition : readJson("languages.json").entrySet()) {
            String code = definition.getKey();
            Map<String, String> messages = new HashMap<>();
            // Language-menu strings live in their own directory...
            loadInto(messages, RESOURCE_DIR + code + ".json");
            // ...while every gameplay string reuses the vanilla client lang files.
            loadInto(messages, "/assets/create_cir_addition/lang/" + code + ".json");
            CirLanguage language = new CirLanguage(code, Map.copyOf(messages));
            languages.put(code, language);
            for (JsonElement alias : definition.getValue().getAsJsonArray()) {
                languages.put(alias.getAsString(), language);
            }
            supported.add(language);
            options.add(code);
        }
        LANGUAGES = Map.copyOf(languages);
        SUPPORTED = List.copyOf(supported);
        OPTIONS = List.copyOf(options);
        ENGLISH = Objects.requireNonNull(LANGUAGES.get("en_us"), "Missing en_us language catalog");
    }

    private final String code;
    private final Map<String, String> messages;

    private CirLanguage(String code, Map<String, String> messages) {
        this.code = code;
        this.messages = messages;
    }

    public static void register(IEventBus modBus) {
        ATTACHMENTS.register(modBus);
    }

    public static List<CirLanguage> supported() {
        return SUPPORTED;
    }

    public static List<String> options() {
        return OPTIONS;
    }

    public String code() {
        return code;
    }

    /** Human readable name of this language, in this language. */
    public String name() {
        return string("language.name");
    }

    public static CirLanguage byCode(String code) {
        return code == null ? null : LANGUAGES.get(normalize(code));
    }

    /** The player's explicit pick, or {@code null} when following the client. */
    public static CirLanguage preference(ServerPlayer player) {
        return byCode(player.getExistingDataOrNull(PREFERENCE));
    }

    public static boolean followsClient(ServerPlayer player) {
        return preference(player) == null;
    }

    public static void setPreference(ServerPlayer player, CirLanguage language) {
        if (language == null) {
            player.removeData(PREFERENCE);
        } else {
            player.setData(PREFERENCE, language.code);
        }
    }

    public static CirLanguage forSource(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        return player == null ? ENGLISH : forPlayer(player);
    }

    /**
     * Explicit pick first, then the client language, degrading {@code zh_tw -> zh -> en_us}.
     */
    public static CirLanguage forPlayer(ServerPlayer player) {
        CirLanguage selected = preference(player);
        if (selected != null) {
            return selected;
        }
        CirLanguage fromCarpet = carpetLanguage();
        if (fromCarpet != null) {
            return fromCarpet;
        }
        String code = normalize(player.getLanguage());
        while (true) {
            CirLanguage language = LANGUAGES.get(code);
            if (language != null) {
                return language;
            }
            int separator = code.lastIndexOf('_');
            if (separator < 0) {
                return ENGLISH;
            }
            code = code.substring(0, separator);
        }
    }

    /**
     * NeoForge Carpet's server-wide {@code language} rule when that mod is installed and not set to
     * {@code auto}. Read reflectively so this mod never needs a compile-time dependency on Carpet.
     */
    public static CirLanguage carpetLanguage() {
        if (!ModList.get().isLoaded("neoforge_carpet")) {
            return null;
        }
        try {
            Class<?> settings = Class.forName("neoforge_carpet.settings.CarpetSettings");
            Object rule = settings.getField("language").get(null);
            Object value = rule.getClass().getMethod("value").invoke(rule);
            String code = String.valueOf(value);
            if (code.isBlank() || AUTO.equalsIgnoreCase(code)) {
                return null;
            }
            return byCode(code);
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static boolean carpetInstalled() {
        return ModList.get().isLoaded("neoforge_carpet");
    }

    /**
     * Chat text for one player: translated on the server using that player's effective language.
     */
    public static MutableComponent chat(ServerPlayer player, String key, Object... arguments) {
        return forPlayer(player).text(key, arguments);
    }

    /**
     * Chat text for a command source: uses the player's language when there is one, otherwise the
     * English catalog (console / command blocks).
     */
    public static MutableComponent chat(CommandSourceStack source, String key, Object... arguments) {
        return forSource(source).text(key, arguments);
    }

    public String string(String key) {
        return string(key, key);
    }

    public String string(String key, String fallback) {
        return messages.getOrDefault(key, ENGLISH.messages.getOrDefault(key, fallback));
    }

    /**
     * A chat component for {@code key}. Without arguments this is a plain literal; with arguments
     * the already-translated template travels inside a translatable component so the client can
     * substitute while keeping its own rendering.
     */
    public MutableComponent text(String key, Object... arguments) {
        String template = string(key);
        if (arguments.length == 0) {
            return Component.literal(template);
        }
        return Component.translatableWithFallback(CreateCIRAddition.MOD_ID + ".server." + key, template, arguments);
    }

    private static String normalize(String code) {
        return code.strip().toLowerCase(Locale.ROOT).replace('-', '_');
    }

    private static boolean loadInto(Map<String, String> target, String path) {
        try (var input = CirLanguage.class.getResourceAsStream(path)) {
            if (input == null) {
                return false;
            }
            JsonObject json = GsonHelper.parse(new InputStreamReader(input, StandardCharsets.UTF_8));
            json.entrySet().forEach(e -> target.put(e.getKey(), e.getValue().getAsString()));
            return true;
        } catch (Exception ex) {
            CreateCIRAddition.LOGGER.warn("Create CIR Addition: could not load language resource {}", path, ex);
            return false;
        }
    }

    private static JsonObject readJson(String file) {
        try (var input = CirLanguage.class.getResourceAsStream(RESOURCE_DIR + file)) {
            if (input == null) {
                throw new IllegalStateException("Missing Create CIR Addition language resource " + file);
            }
            return GsonHelper.parse(new InputStreamReader(input, StandardCharsets.UTF_8));
        } catch (IOException ex) {
            throw new UncheckedIOException("Could not read Create CIR Addition language resource " + file, ex);
        }
    }
}
