package com.example.treasure_and_battle.manager.game;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class AssetConfigLoaderTest {
    private static final String ASSET_PATH = "configs/example.json";

    @Test
    public void readsUtf8AndClosesSource() throws Exception {
        RecordingStream source = new RecordingStream("{\"name\":\"设置\"}");
        Config config = AssetConfigLoader.read(source, ASSET_PATH, Config.class, value -> {});
        assertEquals("设置", config.name);
        assertTrue(source.closed);
    }

    @Test
    public void rejectsMalformedNullAndTrailingJson() {
        for (String document : new String[] {"{\"name\":", "null", "{} {}", "{ name: 7 }"}) {
            RecordingStream source = new RecordingStream(document);
            AssetConfigLoader.ConfigException error = assertThrows(AssetConfigLoader.ConfigException.class,
                    () -> AssetConfigLoader.read(source, ASSET_PATH, Config.class, value -> {}));
            assertTrue(error.getMessage().contains(ASSET_PATH));
            assertTrue(source.closed);
        }
    }

    @Test
    public void wrapsSchemaErrorWithAssetName() {
        RecordingStream source = new RecordingStream("{}");
        AssetConfigLoader.ConfigException error = assertThrows(AssetConfigLoader.ConfigException.class,
                () -> AssetConfigLoader.read(source, ASSET_PATH, Config.class, value -> {
                    if (value.name == null) {
                        throw new IllegalArgumentException("Required field name is missing");
                    }
                }));
        assertTrue(error.getMessage().contains(ASSET_PATH));
        assertTrue(error.getMessage().contains("Required field name is missing"));
        assertTrue(source.closed);
    }

    private static class Config {
        String name;
    }

    private static class RecordingStream extends ByteArrayInputStream {
        boolean closed;

        RecordingStream(String document) {
            super(document.getBytes(StandardCharsets.UTF_8));
        }

        @Override
        public void close() throws IOException {
            closed = true;
            super.close();
        }
    }
}
