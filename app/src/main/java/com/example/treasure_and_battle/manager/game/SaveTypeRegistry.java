package com.example.treasure_and_battle.manager.game;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.TypeAdapter;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonWriter;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

/** Associates persistent type IDs with model classes and explicit legacy aliases. */
public final class SaveTypeRegistry<T> {
    private final Map<Class<?>, String> ids = new HashMap<>();
    private final Map<String, Class<? extends T>> types = new HashMap<>();

    public void register(String id, String legacyId, Class<? extends T> type) {
        ids.put(type, id);
        types.put(id, type);
        types.put(legacyId, type);
    }

    /** Adapts a polymorphic field, checking that the type belongs to its declared hierarchy. */
    public TypeAdapter<T> adapter(Gson gson, Class<?> declaredType) {
        return new TypeAdapter<T>() {
            @Override
            public void write(JsonWriter out, T value) throws IOException {
                String id = ids.get(value.getClass());
                if (id == null) {
                    throw new JsonParseException("Unregistered save type: " + value.getClass().getName());
                }
                JsonObject json = gson.toJsonTree(value, value.getClass()).getAsJsonObject();
                json.addProperty("_type", id);
                gson.toJson(json, out);
            }

            @Override
            public T read(JsonReader in) throws IOException {
                JsonObject json = gson.fromJson(in, JsonObject.class);
                JsonElement id = json.get("_type");
                if (id == null || !id.isJsonPrimitive() || !id.getAsJsonPrimitive().isString()) {
                    throw new JsonParseException("Missing save type for " + declaredType.getSimpleName());
                }
                Class<? extends T> type = types.get(id.getAsString());
                if (type == null || !declaredType.isAssignableFrom(type)) {
                    throw new JsonParseException("Unknown " + declaredType.getSimpleName()
                            + " save type: " + id.getAsString());
                }
                return gson.fromJson(json, type);
            }
        }.nullSafe();
    }
}
