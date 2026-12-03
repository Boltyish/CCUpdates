package com.clarkcounty.ccupdates;

import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.PluginDescriptionFile;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

/** Regression: the shipped resources must parse with the same loaders the server uses. */
class ShippedResourcesTest {
    private InputStream res(String name) { return getClass().getResourceAsStream("/" + name); }

    @Test void pluginYmlParsesWithBukkitAndDeclaresWhatWeUse() throws Exception {
        PluginDescriptionFile d = new PluginDescriptionFile(res("plugin.yml"));
        assertEquals("CCUpdates", d.getName());
        assertEquals("1.0.0", d.getVersion(), "maven filtering must have replaced ${project.version}");
        assertEquals("com.clarkcounty.ccupdates.CCUpdatesPlugin", d.getMain());
        assertTrue(d.getCommands().containsKey("updates") && d.getCommands().containsKey("changelog"));
        assertTrue(d.getSoftDepend().contains("ZNPCsPlus"));
        assertEquals("1.16", d.getAPIVersion());
        @SuppressWarnings("unchecked")
        java.util.Map<String, java.util.Map<String, Object>> perms = (java.util.Map<String, java.util.Map<String, Object>>)
                ((java.util.Map<String, Object>) new org.yaml.snakeyaml.Yaml().load(res("plugin.yml"))).get("permissions");
        assertEquals(java.util.Set.of("ccupdates.use", "ccupdates.reload", "ccupdates.owner"), perms.keySet());
        assertEquals("op", perms.get("ccupdates.owner").get("default"));
        assertEquals(true, perms.get("ccupdates.use").get("default"));
        Class.forName(d.getMain(), false, getClass().getClassLoader());
    }

    @Test void configAndSeedParseWithBukkitYaml() throws Exception {
        YamlConfiguration c = YamlConfiguration.loadConfiguration(new InputStreamReader(res("config.yml"), StandardCharsets.UTF_8));
        assertEquals("auto", c.getString("npc.provider"));
        assertFalse(c.getStringList("hologram.new-lines").isEmpty());
        assertTrue(c.getStringList("owner.uuids").isEmpty());
        assertEquals(Math.min(100, c.getInt("book.max-pages")), c.getInt("book.max-pages"));
        YamlConfiguration u = YamlConfiguration.loadConfiguration(new InputStreamReader(res("updates.yml"), StandardCharsets.UTF_8));
        assertTrue(u.isConfigurationSection("updates"));
    }
}
