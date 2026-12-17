package plz.lizi.sxpl;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Properties;

public final class Settings {
    public static final String FILE_NAME = "sxpl.properties";
    private final File file;
    private final Properties props = new Properties();

    public Settings(File file) {
        this.file = file;
    }

    public static Settings load() {
        return load(new File(System.getProperty("user.dir", "."), FILE_NAME));
    }

    public static Settings load(File file) {
        Settings settings = new Settings(file);
        if (file != null && file.isFile()) {
            try (InputStreamReader in = new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8)) {
                settings.props.load(in);
            } catch (Exception ignored) {
            }
        }
        return settings;
    }

    public File file() {
        return file;
    }

    public String get(String key, String fallback) {
        String value = props.getProperty(key);
        return value != null ? value : fallback;
    }

    public int getInt(String key, int fallback) {
        try {
            return Integer.parseInt(get(key, String.valueOf(fallback)).trim());
        } catch (Exception e) {
            return fallback;
        }
    }

    public boolean getBoolean(String key, boolean fallback) {
        String value = get(key, null);
        if (value == null) {
            return fallback;
        }
        value = value.trim();
        return value.equalsIgnoreCase("true") || value.equals("1") || value.equalsIgnoreCase("yes");
    }

    public void set(String key, String value) {
        if (value == null) {
            props.remove(key);
        } else {
            props.setProperty(key, value);
        }
    }

    public void setInt(String key, int value) {
        set(key, String.valueOf(value));
    }

    public void setBoolean(String key, boolean value) {
        set(key, value ? "true" : "false");
    }

    public boolean save() {
        try {
            File parent = file.getAbsoluteFile().getParentFile();
            if (parent != null) {
                parent.mkdirs();
            }
            List<String> keys = new ArrayList<String>(props.stringPropertyNames());
            Collections.sort(keys);
            try (Writer out = new OutputStreamWriter(new FileOutputStream(file), StandardCharsets.UTF_8)) {
                out.write("# SXPL settings.");
                out.write(System.lineSeparator());
                for (String key : keys) {
                    out.write(key);
                    out.write('=');
                    out.write(plain(props.getProperty(key, "")));
                    out.write(System.lineSeparator());
                }
            }
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private static String plain(String value) {
        return value.replace('\\', '/').replace('\r', ' ').replace('\n', ' ');
    }
}
