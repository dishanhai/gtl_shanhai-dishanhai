package com.dishanhai.gt_shanhai.config;

import com.electronwill.nightconfig.core.file.CommentedFileConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AsteriaSkyPreferenceTest {
    @Test void everyButtonSurvivesClosingAndLoadingAFreshConfig(@TempDir Path directory) {
        Path file = directory.resolve("ui.toml");
        for (int choice : new int[]{12, 11, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10}) {
            try (var config = CommentedFileConfig.builder(file).sync().build()) {
                config.load();
                ShanhaiUiClientConfig.SPEC.setConfig(config);
                ShanhaiUiClientConfig.setAsteriaSky(choice);
                ShanhaiUiClientConfig.setAsteriaSky(13);
                assertEquals(choice, ShanhaiUiClientConfig.asteriaSky());
            } finally {
                ShanhaiUiClientConfig.SPEC.setConfig(null);
            }
            try (var reloaded = CommentedFileConfig.builder(file).sync().build()) {
                reloaded.load();
                assertEquals(choice, reloaded.getInt("asteriaSky"));
                ShanhaiUiClientConfig.SPEC.setConfig(reloaded);
                assertEquals(choice, ShanhaiUiClientConfig.asteriaSky());
            } finally {
                ShanhaiUiClientConfig.SPEC.setConfig(null);
            }
        }
        assertEquals(10, ShanhaiUiClientConfig.asteriaSky());
    }
}
