package dev.kissoo.proxy;

import dev.kissoo.core.impl.CommandManager;
import dev.kissoo.Forever;
import net.minecraft.client.MinecraftClient;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.TimeUnit;

public final class ProxyManager {

    private ProxyManager() {}

    public enum State { STOPPED, INSTALLING, STARTING, LOGIN_REQUIRED, CONNECTING, READY, FAILED }

    private static final String RES_BASE = "assets/forever/zenithproxy/";
    private static final String[] TEMPLATE_FILES = {
            "launch.bat", "launcher-py.zip", "requirements.txt", "launch_config.json", "config.json"
    };

    private static boolean enabled       = true;
    private static String  targetHost    = "example.com";
    private static int     targetPort    = 25565;
    private static int     listenPort    = 25565;
    private static String  zenithDirCfg  = "";
    private static String  launchCommand = "launch.bat";
    private static boolean configLoaded  = false;

    private static volatile State   state     = State.STOPPED;
    private static volatile String  loginUrl  = "";
    private static volatile String  loginCode = "";
    private static volatile Process proc;
    private static volatile boolean starting  = false;
    private static volatile boolean watcherUp = false;
    private static volatile boolean directOnce = false;


    public static void requestDirectConnect() { directOnce = true; }

    public static boolean consumeDirectOnce() {
        if (directOnce) { directOnce = false; return true; }
        return false;
    }

    public static boolean isProxiedTarget(String host, int port) {
        loadConfigOnce();
        return enabled && host != null && host.equalsIgnoreCase(targetHost) && port == targetPort;
    }

    public static String redirectIfProxied(String host, int port) {
        if (!isProxiedTarget(host, port)) return host + ":" + port;
        if (!isReady()) return host + ":" + port;
        return "localhost:" + listenPort;
    }

    public static boolean isReady() {
        return state == State.READY && isPortOpen(listenPort);
    }

    public static State  getState()    { return state; }
    public static String getLoginUrl() { return loginUrl; }
    public static String getLoginCode(){ return loginCode; }
    public static int    getListenPort() { loadConfigOnce(); return listenPort; }
    public static String getTargetHost() { loadConfigOnce(); return targetHost; }
    public static int    getTargetPort() { loadConfigOnce(); return targetPort; }
    public static boolean isEnabled()    { loadConfigOnce(); return enabled; }

    public static void ensureStartedAsync() {
        loadConfigOnce();
        if (!enabled) return;
        if (state == State.FAILED) return;
        ensureWatcher();
        if (starting) return;
        if (isPortOpen(listenPort)) return;
        starting = true;
        Forever.THREAD.execute(ProxyManager::startSequence);
    }

    public static synchronized void switchAccount() {
        stopProxy();
        starting  = false;
        watcherUp = false;
        state     = State.STOPPED;
        loginUrl  = "";
        loginCode = "";

        Path dir = installDir();
        String[] cacheFiles = {
            "mc_auth_cache.json",
            "MSAcache.json",
            "accounts.json",
        };
        for (String rel : cacheFiles) {
            Path f = dir.resolve(rel);
            try {
                if (Files.deleteIfExists(f)) {
                    System.out.println("[ProxyManager] deleted auth cache: " + f);
                }
            } catch (IOException e) {
                System.err.println("[ProxyManager] failed to delete " + f + ": " + e.getMessage());
            }
        }
    }

    public static synchronized void stopProxy() {
        loadConfigOnce();
        Process p = proc;
        proc = null;
        starting = false;
        loginUrl = "";
        loginCode = "";
        state = State.STOPPED;
        if (p == null || !p.isAlive()) {
            if (isWindows() && isPortOpen(listenPort)) {
                killWindowsZenithListeners();
                waitForPortClose();
            }
            return;
        }

        long pid = p.pid();
        boolean isWindows = System.getProperty("os.name", "").toLowerCase().contains("win");
        boolean killedByWindows = false;
        if (isWindows) {
            try {
                killedByWindows = killWindowsTree(pid);
                waitForPortClose();
            } catch (Exception e) {
                System.err.println("[ProxyManager] taskkill failed, falling back: " + e.getMessage());
            }
        }
        if (!killedByWindows) {
            p.descendants().forEach(ProcessHandle::destroyForcibly);
            p.destroyForcibly();
        }
        if (isWindows && isPortOpen(listenPort)) {
            killWindowsZenithListeners();
            waitForPortClose();
        }
    }


    private static void startSequence() {
        try {
            if (isPortOpen(listenPort)) return;
            setState(State.INSTALLING);
            ensureInstalled();
            setState(State.STARTING);
            launchProcess();
        } catch (Exception e) {
            setState(State.FAILED);
            log("§c代理启动失败: " + e.getMessage());
            System.err.println("[ProxyManager] start failed: " + e);
        } finally {
            starting = false;
        }
    }

    private static void ensureInstalled() throws IOException {
        Path dir = installDir();
        Files.createDirectories(dir);
        for (String name : TEMPLATE_FILES) {
            Path target = dir.resolve(name);
            boolean refresh = name.equals("launch.bat");
            if (Files.exists(target) && !refresh) continue;
            try (InputStream in = ProxyManager.class.getClassLoader()
                    .getResourceAsStream(RES_BASE + name)) {
                if (in == null) {
                    throw new IOException("bundled resource missing: " + RES_BASE + name);
                }
                if (refresh) {
                    Files.copy(in, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                    System.out.println("[ProxyManager] refreshed " + name + " -> " + target);
                    continue;
                }
                Files.copy(in, target);
            }
            System.out.println("[ProxyManager] extracted " + name + " -> " + target);
        }
    }

    private static void launchProcess() throws IOException {
        Path dir = installDir();
        String cmd = launchCommand == null || launchCommand.isBlank() ? "launch.bat" : launchCommand.trim();
        List<String> raw = new ArrayList<>();
        for (String part : cmd.split("\\s+")) {
            if (!part.isEmpty()) raw.add(part);
        }
        if (raw.isEmpty()) {
            throw new IOException("launchCommand is empty or invalid: " + launchCommand);
        }

        List<String> cmdList = new ArrayList<>();
        boolean isWindows = System.getProperty("os.name", "").toLowerCase().contains("win");
        String first = raw.get(0).toLowerCase();
        if (isWindows && (first.endsWith(".bat") || first.endsWith(".cmd"))) {
            cmdList.add("cmd");
            cmdList.add("/c");
        }
        cmdList.addAll(raw);

        Path logDir = dir.resolve("log");
        Files.createDirectories(logDir);
        Path launchLog = logDir.resolve("mod-launch.log");

        ProcessBuilder pb = new ProcessBuilder(cmdList);
        pb.directory(dir.toFile());
        pb.redirectErrorStream(true);
        pb.redirectOutput(launchLog.toFile());

        System.out.println("[ProxyManager] launching: " + String.join(" ", cmdList)
                + "  (cwd=" + dir + ")");
        proc = pb.start();
    }


    private static synchronized void ensureWatcher() {
        if (watcherUp) return;
        watcherUp = true;
        Thread t = new Thread(ProxyManager::watchLoop, "zenith-status-watch");
        t.setDaemon(true);
        t.start();
    }

    private static void watchLoop() {
        while (true) {
            try {
                updateStateFromLogs();
            } catch (Exception ignored) {}
            try { Thread.sleep(1000); } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    private static void updateStateFromLogs() {
        if (state == State.STOPPED) return;

        Path dir = installDir();
        String text = readTail(dir.resolve("log").resolve("mod-launch.log"), 64 * 1024);
        if (text.isEmpty()) {
            text = readTail(dir.resolve("log").resolve("latest.log"), 64 * 1024);
        }
        if (text.isEmpty()) return;

        State newState = null;
        String url = null, code = null;
        String connectedMarker = "Connected to " + targetHost;

        for (String line : text.split("\n")) {
            int li = line.indexOf("Login Here:");
            if (li >= 0) {
                url = line.substring(li + "Login Here:".length()).trim();
                newState = State.LOGIN_REQUIRED;
                continue;
            }
            int ci = line.indexOf("Code:");
            if (ci >= 0 && newState == State.LOGIN_REQUIRED) {
                code = line.substring(ci + "Code:".length()).trim();
                continue;
            }
            if (line.contains(connectedMarker)) { newState = State.READY; continue; }
            if (line.contains("Connecting to " + targetHost)) { newState = State.CONNECTING; continue; }
        }

        if (url != null)  loginUrl  = url;
        if (code != null) loginCode = code;
        if (newState != null && newState != state) {
            setState(newState);
        }
    }


    private static synchronized void loadConfigOnce() {
        if (configLoaded) return;
        configLoaded = true;
        Path cfg = gameDir().resolve("forever").resolve("zenith.properties");
        try {
            if (Files.notExists(cfg)) {
                writeDefaultConfig(cfg);
            } else {
                Properties p = new Properties();
                try (InputStream in = Files.newInputStream(cfg)) { p.load(in); }
                enabled       = Boolean.parseBoolean(p.getProperty("enabled", "true").trim());
                targetHost    = p.getProperty("targetHost", "example.com").trim();
                targetPort    = parseInt(p.getProperty("targetPort", "25565"), 25565);
                listenPort    = parseInt(p.getProperty("listenPort", "25565"), 25565);
                zenithDirCfg  = p.getProperty("zenithDir", "").trim();
                launchCommand = p.getProperty("launchCommand", "launch.bat").trim();
            }
            System.out.println("[ProxyManager] config: enabled=" + enabled
                    + " target=" + targetHost + ":" + targetPort + " listen=" + listenPort
                    + " dir=" + installDir());
        } catch (IOException e) {
            System.err.println("[ProxyManager] config read failed: " + e.getMessage());
        }
    }

    private static void writeDefaultConfig(Path cfg) throws IOException {
        Files.createDirectories(cfg.getParent());
        String content = """
                # ── ZenithProxy session-persistence (auto-managed) ───────────────
                # The mod bundles & launches ZenithProxy for you; you only need to
                # complete the one-time browser login with your own account.

                enabled=true

                # Server tunnelled through ZenithProxy.
                targetHost=example.com
                targetPort=25565

                # Local port ZenithProxy listens on (matches bundled config.json).
                listenPort=25565

                # Install dir. Blank = <gameDir>/zenithproxy (recommended).
                zenithDir=

                # Launch command (run inside the install dir).
                launchCommand=launch.bat
                """;
        Files.writeString(cfg, content);
    }


    private static Path gameDir() {
        return MinecraftClient.getInstance().runDirectory.toPath();
    }

    private static Path installDir() {
        loadConfigOnce();
        if (zenithDirCfg != null && !zenithDirCfg.isBlank()) return Path.of(zenithDirCfg);
        return gameDir().resolve("zenithproxy");
    }

    private static boolean isPortOpen(int port) {
        try (Socket s = new Socket()) {
            s.connect(new InetSocketAddress("127.0.0.1", port), 400);
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    private static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase().contains("win");
    }

    private static boolean killWindowsTree(long pid) {
        try {
            Process taskkill = new ProcessBuilder("taskkill", "/F", "/T", "/PID", String.valueOf(pid))
                    .redirectErrorStream(true)
                    .start();
            boolean exited = taskkill.waitFor(5, TimeUnit.SECONDS);
            return exited && taskkill.exitValue() == 0;
        } catch (Exception e) {
            System.err.println("[ProxyManager] taskkill failed for pid " + pid + ": " + e.getMessage());
            return false;
        }
    }

    private static void killWindowsZenithListeners() {
        Path dir = installDir().toAbsolutePath().normalize();
        for (Long pid : findWindowsListenPids(listenPort)) {
            if (pid == ProcessHandle.current().pid()) continue;
            if (isZenithProcess(pid, dir)) {
                killWindowsTree(pid);
            } else {
                System.err.println("[ProxyManager] skip listener pid " + pid
                        + " because it does not look like " + dir);
            }
        }
    }

    private static Set<Long> findWindowsListenPids(int port) {
        Set<Long> pids = new LinkedHashSet<>();
        String command = "Get-NetTCPConnection -LocalPort " + port
                + " -State Listen -ErrorAction SilentlyContinue"
                + " | Select-Object -ExpandProperty OwningProcess -Unique";
        try {
            Process ps = new ProcessBuilder("powershell", "-NoProfile", "-Command", command)
                    .redirectErrorStream(true)
                    .start();
            String out;
            try (InputStream in = ps.getInputStream()) {
                out = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            }
            ps.waitFor(5, TimeUnit.SECONDS);
            for (String line : out.split("\\R")) {
                try {
                    if (!line.isBlank()) pids.add(Long.parseLong(line.trim()));
                } catch (NumberFormatException ignored) {}
            }
        } catch (Exception e) {
            System.err.println("[ProxyManager] failed to inspect listen port " + port + ": " + e.getMessage());
        }
        return pids;
    }

    private static boolean isZenithProcess(long pid, Path dir) {
        String command = "$p = Get-CimInstance Win32_Process -Filter \"ProcessId=" + pid + "\";"
                + " if ($p) { ($p.ExecutablePath + ' ' + $p.CommandLine) }";
        try {
            Process ps = new ProcessBuilder("powershell", "-NoProfile", "-Command", command)
                    .redirectErrorStream(true)
                    .start();
            String out;
            try (InputStream in = ps.getInputStream()) {
                out = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            }
            ps.waitFor(5, TimeUnit.SECONDS);
            String normalized = out.toLowerCase().replace('/', '\\');
            String dirText = dir.toString().toLowerCase().replace('/', '\\');
            return normalized.contains(dirText)
                    || normalized.contains("launcher-py.zip")
                    || normalized.contains("zenithproxy.jar");
        } catch (Exception e) {
            System.err.println("[ProxyManager] failed to inspect pid " + pid + ": " + e.getMessage());
            return false;
        }
    }

    private static void waitForPortClose() {
        for (int i = 0; i < 10; i++) {
            if (!isPortOpen(listenPort)) return;
            try {
                Thread.sleep(200);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    private static String readTail(Path file, int maxBytes) {
        try {
            if (Files.notExists(file)) return "";
            long size = Files.size(file);
            byte[] data;
            if (size <= maxBytes) {
                data = Files.readAllBytes(file);
            } else {
                data = new byte[maxBytes];
                try (var ch = Files.newByteChannel(file)) {
                    ch.position(size - maxBytes);
                    java.nio.ByteBuffer buf = java.nio.ByteBuffer.wrap(data);
                    while (buf.hasRemaining() && ch.read(buf) > 0) {  }
                }
            }
            return new String(data, StandardCharsets.UTF_8);
        } catch (IOException e) {
            return "";
        }
    }

    private static void setState(State s) {
        state = s;
        switch (s) {
            case INSTALLING     -> log("§e正在安装排队代理组件…（首次较慢，需下载）");
            case STARTING       -> log("§e正在启动排队代理…");
            case LOGIN_REQUIRED -> log("§b请在浏览器中登录你的正版账号以启用排队代理");
            case CONNECTING     -> log("§e排队代理正在连接 " + targetHost + " …");
            case READY          -> log("§a排队代理已就绪");
            case FAILED         -> log("§c排队代理启动失败，请查看 zenithproxy/log");
            default -> {}
        }
    }

    private static void log(String msg) {
        try { CommandManager.sendMessage(msg); } catch (Throwable ignored) {}
    }

    private static int parseInt(String s, int def) {
        try { return Integer.parseInt(s.trim()); } catch (NumberFormatException e) { return def; }
    }
}
