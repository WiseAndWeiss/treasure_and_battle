package com.example.treasure_and_battle.manager.game;

import android.content.Context;

import com.google.gson.Gson;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;

/** Loads a UTF-8 JSON asset and validates it before callers publish any of its data. */
public final class AssetConfigLoader {
    private static final Gson GSON = new Gson();

    private AssetConfigLoader() {}

    /**
     * @throws ConfigException if the asset cannot be read, is invalid JSON, or fails validation
     */
    public static <T> T read(Context context, String assetPath, Class<T> type,
                             Consumer<T> validator) throws ConfigException {
        return readAsset(context, assetPath, type, config -> {
            validator.accept(config);
            return config;
        });
    }

    /** Rejects a missing list, invalid keys and duplicate keys before exposing the index. */
    public static <T, K, V> Map<K, V> readIndex(Context context, String assetPath, Class<T> type,
                                                Function<T, List<V>> entries, Function<V, K> keyFor)
            throws ConfigException {
        return readAsset(context, assetPath, type, config -> {
            List<V> values = entries.apply(config);
            if (values == null) throw new IllegalArgumentException("Missing template list");
            Map<K, V> index = new HashMap<>();
            for (V value : values) {
                if (value == null) throw new IllegalArgumentException("Null template");
                K key = keyFor.apply(value);
                if (key == null || key instanceof String && ((String) key).trim().isEmpty()) {
                    throw new IllegalArgumentException("Missing template key");
                }
                if (index.putIfAbsent(key, value) != null) {
                    throw new IllegalArgumentException("Duplicate template key: " + key);
                }
            }
            return Collections.unmodifiableMap(index);
        });
    }

    private static <T, R> R readAsset(Context context, String assetPath, Class<T> type,
                                      Function<T, R> convert) throws ConfigException {
        try {
            return decode(context.getAssets().open(assetPath), assetPath, type, convert);
        } catch (ConfigException e) {
            throw e;
        } catch (IOException | RuntimeException e) {
            throw new ConfigException(assetPath, e);
        }
    }

    /** Reads and closes the stream, including when parsing or validation fails. */
    public static <T> T read(InputStream source, String assetPath, Class<T> type,
                             Consumer<T> validator) throws ConfigException {
        return decode(source, assetPath, type, config -> {
            validator.accept(config);
            return config;
        });
    }

    private static <T, R> R decode(InputStream source, String assetPath, Class<T> type,
                                    Function<T, R> convert) throws ConfigException {
        try (JsonReader reader = new JsonReader(new InputStreamReader(source, StandardCharsets.UTF_8))) {
            T config = GSON.getAdapter(type).read(reader);
            if (config == null || reader.peek() != JsonToken.END_DOCUMENT) {
                throw new IllegalArgumentException("Expected one non-null JSON document");
            }
            return convert.apply(config);
        } catch (RuntimeException | IOException e) {
            throw new ConfigException(assetPath, e);
        }
    }

    /** Includes the asset path and parse or schema failure in the reported error. */
    public static final class ConfigException extends IOException {
        private ConfigException(String path, Exception cause) {
            super("Invalid configuration " + path + ": " + cause.getMessage(), cause);
        }
    }
}
