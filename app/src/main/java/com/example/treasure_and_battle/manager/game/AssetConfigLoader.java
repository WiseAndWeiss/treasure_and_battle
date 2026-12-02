package com.example.treasure_and_battle.manager.game;

import android.content.Context;

import com.google.gson.Gson;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;

/** Loads a UTF-8 JSON asset and validates it before callers publish any of its data. */
public final class AssetConfigLoader {
    private static final Gson GSON = new Gson();

    private AssetConfigLoader() {}

    /**
     * @throws ConfigException if the asset cannot be read, is invalid JSON, or fails validation
     */
    public static <T> T read(Context context, String assetPath, Class<T> type,
                             Consumer<T> validator) throws ConfigException {
        try {
            return read(context.getAssets().open(assetPath), assetPath, type, validator);
        } catch (ConfigException e) {
            throw e;
        } catch (IOException e) {
            throw new ConfigException(assetPath, e);
        }
    }

    /** Reads and closes the stream, including when parsing or validation fails. */
    public static <T> T read(InputStream source, String assetPath, Class<T> type,
                             Consumer<T> validator) throws ConfigException {
        try (JsonReader reader = new JsonReader(new InputStreamReader(source, StandardCharsets.UTF_8))) {
            T config = GSON.getAdapter(type).read(reader);
            if (config == null || reader.peek() != JsonToken.END_DOCUMENT) {
                throw new IllegalArgumentException("Expected one non-null JSON document");
            }
            validator.accept(config);
            return config;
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
