package plz.lizi.sxpl;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

public class Ldr extends ClassLoader {
    private final Map<String, byte[]> classes = new HashMap<String, byte[]>();
    private final Map<String, byte[]> resources = new HashMap<String, byte[]>();

    public Ldr(byte[] zip) {
        super(Ldr.class.getClassLoader());
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(zip))) {
            ZipEntry e;
            while ((e = in.getNextEntry()) != null) {
                if (e.isDirectory()) {
                    continue;
                }
                String name = e.getName();
                byte[] data = readAll(in);
                if (name.endsWith(".class")) {
                    classes.put(name.substring(0, name.length() - 6).replace('/', '.'), data);
                } else {
                    resources.put(name, data);
                }
            }
        } catch (Exception ignored) {
        }
    }

    private static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) {
            out.write(buf, 0, n);
        }
        return out.toByteArray();
    }

    @Override
    protected Class<?> findClass(String name) throws ClassNotFoundException {
        byte[] b = classes.get(name);
        if (b != null) {
            return defineClass(name, b, 0, b.length);
        }
        throw new ClassNotFoundException(name);
    }

    public Class<?> defineTarget() throws ClassNotFoundException {
        String self = getClass().getName();
        String target = self.endsWith("$Ldr") ? self.substring(0, self.length() - 4) : self;
        try (InputStream in = getParent().getResourceAsStream(target.replace('.', '/') + ".class")) {
            if (in == null) {
                throw new ClassNotFoundException(target);
            }
            byte[] b = readAll(in);
            return defineClass(target, b, 0, b.length);
        } catch (IOException e) {
            throw new ClassNotFoundException(target, e);
        }
    }

    @Override
    public InputStream getResourceAsStream(String name) {
        byte[] b = resources.get(name);
        if (b != null) {
            return new ByteArrayInputStream(b);
        }
        return super.getResourceAsStream(name);
    }

    @Override
    protected URL findResource(String name) {
        byte[] b = resources.get(name);
        if (b == null) {
            return null;
        }
        try {
            File dir = new File(System.getProperty("java.io.tmpdir", "."), "sxpl");
            dir.mkdirs();
            File f = new File(dir, name.replace('/', '_'));
            try (FileOutputStream out = new FileOutputStream(f)) {
                out.write(b);
            }
            f.deleteOnExit();
            return f.toURI().toURL();
        } catch (Exception e) {
            return null;
        }
    }
}
