package com.example.treasure_and_battle.manager.game;

import android.content.Context;
import android.content.res.AssetManager;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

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

    @Test
    public void buildsCompleteReadOnlyIndexFromAsset() throws Exception {
        RecordingStream source = new RecordingStream("{\"entries\":[{\"name\":\"a\"},{\"name\":\"b\"}]}");
        Map<String, Config> index = AssetConfigLoader.readIndex(assetsWith(source), ASSET_PATH,
                Catalog.class, catalog -> catalog.entries, entry -> entry.name);
        assertEquals(2, index.size());
        assertEquals("b", index.get("b").name);
        assertThrows(UnsupportedOperationException.class, () -> index.remove("a"));
        assertTrue(source.closed);
    }

    @Test
    public void rejectsDuplicateTemplateKeysInsteadOfPublishingPartialCatalog() throws Exception {
        RecordingStream source = new RecordingStream("{\"entries\":[{\"name\":\"a\"},{\"name\":\"a\"}]}");
        Context context = assetsWith(source);
        AssetConfigLoader.ConfigException error = assertThrows(AssetConfigLoader.ConfigException.class,
                () -> AssetConfigLoader.readIndex(context, ASSET_PATH, Catalog.class,
                        catalog -> catalog.entries, entry -> entry.name));
        assertTrue(error.getMessage().contains(ASSET_PATH));
        assertTrue(error.getMessage().contains("Duplicate template key: a"));
        assertTrue(source.closed);
    }

    @Test
    public void rejectsMissingTemplateListAndBlankKeys() throws Exception {
        for (String document : new String[]{"{}", "{\"entries\":[{\"name\":\" \"}]}"}) {
            RecordingStream source = new RecordingStream(document);
            Context context = assetsWith(source);
            assertThrows(AssetConfigLoader.ConfigException.class,
                    () -> AssetConfigLoader.readIndex(context, ASSET_PATH, Catalog.class,
                            catalog -> catalog.entries, entry -> entry.name));
            assertTrue(source.closed);
        }
    }

    private static Context assetsWith(RecordingStream stream) throws IOException {
        Context context = mock(Context.class);
        AssetManager assets = mock(AssetManager.class);
        when(context.getAssets()).thenReturn(assets);
        when(assets.open(ASSET_PATH)).thenReturn(stream);
        return context;
    }

    private static class Config {
        String name;
    }

    private static class Catalog {
        List<Config> entries;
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
