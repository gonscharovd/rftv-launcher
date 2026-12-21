package com.rftv.launcher;

import android.content.Context;
import android.net.nsd.NsdManager;
import android.net.nsd.NsdServiceInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.system.Os;
import android.system.OsConstants;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.Socket;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.math.BigInteger;

import kotlin.ResultKt;
import kotlin.coroutines.Continuation;
import kotlin.coroutines.CoroutineContext;
import kotlin.coroutines.EmptyCoroutineContext;
import kotlin.coroutines.intrinsics.IntrinsicsKt;

/**
 * In-process ADB host bridge. The ADB implementation is pure Kotlin/JVM (Kadb);
 * no adb executable or ABI-specific native library is bundled by RFTV.
 *
 * The private host identity is kept in the app-private filesDir/adb directory.
 * Only the fixed package-state operation is exposed to TV Manager's Binder API.
 */
public final class LocalAdbShellBridge {
    private static final String PAIRING_SERVICE = "_adb-tls-pairing._tcp.";
    private static final String CONNECT_SERVICE = "_adb-tls-connect._tcp.";
    private static final String PACKAGE_PATTERN = "[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+";

    private final Context context;
    private final Object lock = new Object();
    private volatile Object client;
    private volatile String status = "Локальный ADB ещё не проверялся";
    private volatile boolean connected;
    private volatile int connectedUid = -1;
    private final ITvManagerShellService.Stub binder = new ITvManagerShellService.Stub() {
        @Override public void destroy() { disconnect(); }
        @Override public int getUid() { return isConnected() ? connectedUid : -1; }
        @Override public String setEnabledSetting(String packageName, int enabledState, int userId) {
            return executePackageState(packageName, enabledState, userId);
        }
    };

    public LocalAdbShellBridge(Context context) {
        this.context = context.getApplicationContext();
    }

    public ITvManagerShellService getBinderService() { return binder; }
    public boolean isConnected() { return connected && client != null; }
    public String getStatus() { return status; }
    public int getConnectedUid() { return isConnected() ? connectedUid : -1; }

    /** True only when both halves of a previously persisted ADB identity exist. */
    public boolean hasPersistentIdentity() {
        File directory = new File(context.getFilesDir(), "adb");
        File certificate = new File(directory, "adbcert");
        File privateKey = new File(directory, "adbkey");
        return certificate.isFile() && certificate.length() > 0 &&
                privateKey.isFile() && privateKey.length() > 0;
    }

    /** Android 7–10: connect only to an already enabled local adbd TCP listener. */
    public boolean connectLegacy() {
        // The UI can request an explicit reconnect while an older transport is still cached.
        disconnectClient();
        if (Build.VERSION.SDK_INT >= 30) {
            status = "На Android 11+ требуется сопряжение через «Отладку по Wi‑Fi».";
            return false;
        }
        try {
            // Probe first so a closed OEM port fails immediately without RSA key generation.
            // A short connect timeout also bounds firmware builds that silently drop loopback SYNs.
            if (!isLoopbackAdbPortOpen()) {
                status = "Локальное отключение недоступно на этой прошивке. Анализ пакетов и светофор продолжают работать.";
                return false;
            }
            configurePersistentIdentity();
            // Kadb retries a failed connection five times; keep each loopback attempt short.
            connectTo("127.0.0.1", 5555, 250, 750);
            status = "Локальный ADB подключён · UID shell";
            return true;
        } catch (Throwable error) {
            disconnectClient();
            status = "Локальное отключение недоступно на этой прошивке. Анализ пакетов и светофор продолжают работать.";
            return false;
        }
    }

    /** Reconnect after a previous successful pairing without asking for the code again. */
    public boolean connectPaired() {
        if (Build.VERSION.SDK_INT < 30) return connectLegacy();
        if (!hasPersistentIdentity()) {
            status = "Сопряжение ещё не выполнено. Один раз введи шестизначный код с экрана «Отладка по Wi‑Fi».";
            return false;
        }
        try {
            configurePersistentIdentity();
            Endpoint connect = discover(CONNECT_SERVICE, 4);
            if (connect == null) {
                status = "ADB не подключён. Включи «Отладку по Wi‑Fi» и выполни сопряжение один раз.";
                return false;
            }
            connectTo(connect.host, connect.port);
            status = "Локальный ADB подключён · сохранённый ключ подтверждён";
            return true;
        } catch (Throwable error) {
            disconnectClient();
            status = "Локальный ADB пока недоступен. Анализ пакетов и светофор продолжают работать.";
            return false;
        }
    }

    /** Android 11+: discover the pairing endpoint, pair with the six-digit code, then connect. */
    public boolean pairAndConnect(String pairingCode) {
        if (Build.VERSION.SDK_INT < 30) {
            status = "Сопряжение по Wi‑Fi доступно начиная с Android 11.";
            return false;
        }
        if (!isValidPairingCode(pairingCode)) {
            status = "Введи ровно 6 цифр кода сопряжения.";
            return false;
        }
        try {
            configurePersistentIdentity();
            Endpoint pairing = discover(PAIRING_SERVICE, 12);
            if (pairing == null) {
                throw new IllegalStateException("Не найден сервис сопряжения. Включи «Отладку по Wi‑Fi» и открой экран сопряжения.");
            }
            runPair(pairing.host, pairing.port, pairingCode);
            Endpoint connect = discover(CONNECT_SERVICE, 12);
            if (connect == null) {
                throw new IllegalStateException("Сопряжение выполнено, но ADB-порт подключения не обнаружен. Проверь, что «Отладка по Wi‑Fi» включена.");
            }
            connectTo(connect.host, connect.port);
            status = "ADB сопряжён и подключён · ключ сохранён локально";
            return true;
        } catch (Throwable error) {
            disconnectClient();
            Throwable cause = error.getCause() == null ? error : error.getCause();
            status = "Не удалось подключить ADB: " +
                    (cause.getMessage() == null ? cause.getClass().getSimpleName() : cause.getMessage());
            return false;
        }
    }

    public void disconnect() {
        disconnectClient();
        status = "Локальный ADB отключён. Анализ пакетов и светофор доступны.";
    }

    private boolean isLoopbackAdbPortOpen() {
        try (Socket probe = new Socket()) {
            probe.connect(new InetSocketAddress("127.0.0.1", 5555), 250);
            return probe.isConnected();
        } catch (Exception ignored) {
            return false;
        }
    }

    private void connectTo(String host, int port) throws Exception {
        connectTo(host, port, 2000, 4000);
    }

    private void connectTo(String host, int port, int connectTimeoutMs, int socketTimeoutMs) throws Exception {
        Class<?> adbClass = Class.forName("com.flyfishxu.kadb.Kadb");
        Constructor<?> constructor = adbClass.getConstructor(
                String.class, int.class, int.class, int.class);
        Object candidate = constructor.newInstance(host, port, connectTimeoutMs, socketTimeoutMs);
        try {
            Object uidResponse = adbClass.getMethod("shell", String.class)
                    .invoke(candidate, "id -u");
            String uidOutput = (String) uidResponse.getClass().getMethod("getAllOutput").invoke(uidResponse);
            int uidExitCode = (Integer) uidResponse.getClass().getMethod("getExitCode").invoke(uidResponse);
            int shellUid = uidExitCode == 0 ? parseShellUid(uidOutput) : -1;
            if (shellUid != 0 && shellUid != 2000) {
                throw new IllegalStateException("ADB подключён, но UID shell/root не подтверждён");
            }

            Object response = adbClass.getMethod("shell", String.class)
                    .invoke(candidate, "echo RFTV_ADB_READY");
            String output = (String) response.getClass().getMethod("getAllOutput").invoke(response);
            int exitCode = (Integer) response.getClass().getMethod("getExitCode").invoke(response);
            if (exitCode != 0 || output == null || !output.contains("RFTV_ADB_READY")) {
                throw new IllegalStateException("ADB не подтвердил выполнение тестовой команды");
            }
            synchronized (lock) {
                closeClientLocked();
                client = candidate;
                connected = true;
                connectedUid = shellUid;
            }
        } catch (Throwable error) {
            try { adbClass.getMethod("close").invoke(candidate); } catch (Throwable ignored) { }
            if (error instanceof Exception) throw (Exception) error;
            throw new Exception(error);
        }
    }

    private void runPair(String host, int port, String code) throws Exception {
        Class<?> adbClass = Class.forName("com.flyfishxu.kadb.Kadb");
        Field companionField = adbClass.getField("Companion");
        Object companion = companionField.get(null);
        Method pair = null;
        for (Method method : companion.getClass().getMethods()) {
            if (method.getName().equals("pair") && method.getParameterTypes().length == 5) {
                pair = method;
                break;
            }
        }
        if (pair == null) throw new NoSuchMethodException("Kadb pairing API is unavailable");

        CountDownLatch completed = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Continuation<Object> continuation = new Continuation<Object>() {
            @Override public CoroutineContext getContext() { return EmptyCoroutineContext.INSTANCE; }
            @Override public void resumeWith(Object result) {
                try { ResultKt.throwOnFailure(result); }
                catch (Throwable error) { failure.set(error); }
                completed.countDown();
            }
        };
        Object returned = pair.invoke(companion, host, port, code, "RFTV Launcher", continuation);
        if (returned != IntrinsicsKt.getCOROUTINE_SUSPENDED()) {
            try { ResultKt.throwOnFailure(returned); }
            catch (Throwable error) { failure.set(error); }
            completed.countDown();
        }
        if (!completed.await(35, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Истекло время сопряжения ADB");
        }
        if (failure.get() != null) throw new Exception("Сопряжение ADB отклонено", failure.get());
    }

    private void configurePersistentIdentity() throws Exception {
        File directory = new File(context.getFilesDir(), "adb");
        if (!directory.exists() && !directory.mkdirs()) {
            throw new IllegalStateException("Не удалось создать каталог ключа ADB");
        }
        File certificateFile = new File(directory, "adbcert");
        File privateKeyFile = new File(directory, "adbkey");
        Class<?> certClass = Class.forName("com.flyfishxu.kadb.cert.KadbCert");
        Object certSingleton = certClass.getField("INSTANCE").get(null);

        if (certificateFile.isFile() && privateKeyFile.isFile()) {
            certClass.getMethod("set", byte[].class, byte[].class).invoke(
                    certSingleton, readBytes(certificateFile), readBytes(privateKeyFile));
            return;
        }

        long expiresAt = System.currentTimeMillis() + TimeUnit.DAYS.toMillis(3650);
        certClass.getMethod("get", int.class, String.class, String.class, String.class,
                String.class, String.class, String.class, long.class, BigInteger.class)
                .invoke(certSingleton, 2048, "RFTV Launcher", "RFTV", "Android",
                        "", "", "US", expiresAt, BigInteger.ONE);
        Object pair = certClass.getMethod("getOrError").invoke(certSingleton);
        byte[] certificate = (byte[]) pair.getClass().getMethod("getFirst").invoke(pair);
        byte[] privateKey = (byte[]) pair.getClass().getMethod("getSecond").invoke(pair);
        writeBytesAtomic(certificateFile, certificate);
        writeBytesAtomic(privateKeyFile, privateKey);
        Os.chmod(certificateFile.getAbsolutePath(), OsConstants.S_IRUSR | OsConstants.S_IWUSR);
        Os.chmod(privateKeyFile.getAbsolutePath(), OsConstants.S_IRUSR | OsConstants.S_IWUSR);
    }

    private static byte[] readBytes(File file) throws Exception {
        try (FileInputStream input = new FileInputStream(file);
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int count;
            while ((count = input.read(buffer)) >= 0) output.write(buffer, 0, count);
            return output.toByteArray();
        }
    }

    private static void writeBytesAtomic(File destination, byte[] bytes) throws Exception {
        File temporary = new File(destination.getParentFile(), destination.getName() + ".tmp");
        try (FileOutputStream output = new FileOutputStream(temporary)) {
            output.write(bytes);
            output.getFD().sync();
        }
        Os.chmod(temporary.getAbsolutePath(), OsConstants.S_IRUSR | OsConstants.S_IWUSR);
        Os.rename(temporary.getAbsolutePath(), destination.getAbsolutePath());
    }

    private Endpoint discover(String serviceType, int timeoutSeconds) throws Exception {
        NsdManager nsd = (NsdManager) context.getSystemService(Context.NSD_SERVICE);
        if (nsd == null) return null;
        WifiManager wifi = (WifiManager) context.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        WifiManager.MulticastLock multicast = null;
        if (wifi != null) {
            multicast = wifi.createMulticastLock("rftv-adb-mdns");
            multicast.setReferenceCounted(false);
            multicast.acquire();
        }
        CountDownLatch resolved = new CountDownLatch(1);
        AtomicReference<Endpoint> endpoint = new AtomicReference<>();
        AtomicReference<NsdManager.DiscoveryListener> listenerRef = new AtomicReference<>();
        NsdManager.DiscoveryListener listener = new NsdManager.DiscoveryListener() {
            @Override public void onDiscoveryStarted(String type) { }
            @Override public void onServiceFound(NsdServiceInfo service) {
                if (endpoint.get() != null) return;
                nsd.resolveService(service, new NsdManager.ResolveListener() {
                    @Override public void onResolveFailed(NsdServiceInfo ignored, int errorCode) { }
                    @Override public void onServiceResolved(NsdServiceInfo info) {
                        InetAddress address = info.getHost();
                        // This app pairs with its own adbd, never with an unrelated device on the LAN.
                        if (address != null && isLocalAddress(address) && endpoint.compareAndSet(null,
                                new Endpoint(address.getHostAddress(), info.getPort()))) {
                            resolved.countDown();
                        }
                    }
                });
            }
            @Override public void onServiceLost(NsdServiceInfo service) { }
            @Override public void onDiscoveryStopped(String type) { }
            @Override public void onStartDiscoveryFailed(String type, int errorCode) { resolved.countDown(); }
            @Override public void onStopDiscoveryFailed(String type, int errorCode) { }
        };
        listenerRef.set(listener);
        try {
            nsd.discoverServices(serviceType, NsdManager.PROTOCOL_DNS_SD, listener);
            resolved.await(timeoutSeconds, TimeUnit.SECONDS);
            return endpoint.get();
        } finally {
            try { nsd.stopServiceDiscovery(listenerRef.get()); } catch (Throwable ignored) { }
            if (multicast != null && multicast.isHeld()) multicast.release();
        }
    }

    private static boolean isLocalAddress(InetAddress candidate) {
        try {
            java.util.Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
            while (interfaces != null && interfaces.hasMoreElements()) {
                NetworkInterface network = interfaces.nextElement();
                java.util.Enumeration<InetAddress> addresses = network.getInetAddresses();
                while (addresses.hasMoreElements()) {
                    if (candidate.equals(addresses.nextElement())) return true;
                }
            }
        } catch (Exception ignored) {
            // Fail closed: never pair with a non-local mDNS endpoint.
        }
        return false;
    }

    private String executePackageState(String packageName, int enabledState, int userId) {
        if (!isConnected()) return "ERROR: локальный ADB не подключён";
        if (packageName == null || !packageName.matches(PACKAGE_PATTERN) ||
                "com.rftv.launcher".equals(packageName)) {
            return "ERROR: недопустимый идентификатор пакета";
        }
        if (userId != 0) return "ERROR: поддерживается только основной пользователь Android (0)";
        String command = packageCommandForState(enabledState);
        if (command == null) return "ERROR: неизвестное состояние пакета";
        if (enabledState >= 2 && isHardProtectedPackage(packageName)) {
            return "ERROR: пакет запрещён политикой защиты TV Manager";
        }
        try {
            Object response = runShell("cmd package " + command + " --user 0 " + packageName);
            int exit = (Integer) response.getClass().getMethod("getExitCode").invoke(response);
            String output = (String) response.getClass().getMethod("getAllOutput").invoke(response);
            if (exit != 0) {
                response = runShell("pm " + command + " --user 0 " + packageName);
                exit = (Integer) response.getClass().getMethod("getExitCode").invoke(response);
                output = (String) response.getClass().getMethod("getAllOutput").invoke(response);
            }
            return exit == 0 ? "OK: " + (output == null ? "" : output.trim()) :
                    "ERROR (exit " + exit + "): " + (output == null ? "" : output.trim());
        } catch (Throwable error) {
            return "ERROR: " + (error.getMessage() == null ? "ADB shell failed" : error.getMessage());
        }
    }

    private Object runShell(String command) throws Exception {
        Object current = client;
        if (current == null) throw new IllegalStateException("ADB connection is closed");
        return current.getClass().getMethod("shell", String.class).invoke(current, command);
    }

    public static boolean isValidPairingCode(String pairingCode) {
        return pairingCode != null && pairingCode.matches("[0-9]{6}");
    }

    /** Accept only the two privileged Android identities supported by TV Manager. */
    public static int parseShellUid(String output) {
        if (output == null) return -1;
        String value = output.trim();
        if (!value.matches("[0-9]{1,6}")) return -1;
        try {
            int uid = Integer.parseInt(value);
            return uid == 0 || uid == 2000 ? uid : -1;
        } catch (NumberFormatException ignored) {
            return -1;
        }
    }

    public static String packageCommandForState(int enabledState) {
        switch (enabledState) {
            case 0: return "default-state";
            case 1: return "enable";
            case 2: return "disable";
            case 3: return "disable-user";
            case 4: return "disable-until-used";
            default: return null;
        }
    }

    public static boolean isHardProtectedPackage(String packageName) {
        if (packageName == null) return true;
        String id = packageName.toLowerCase(java.util.Locale.ROOT);
        return id.equals("com.rftv.launcher") ||
                id.equals("com.android.systemui") ||
                id.equals("com.android.settings") ||
                id.equals("com.android.packageinstaller") ||
                id.equals("com.google.android.packageinstaller") ||
                id.equals("com.android.permissioncontroller") ||
                id.startsWith("com.android.providers.") ||
                id.startsWith("com.android.inputmethod.") ||
                id.startsWith("com.google.android.inputmethod.") ||
                id.startsWith("com.mediatek.") ||
                id.startsWith("com.cvte.") ||
                id.startsWith("com.droidlogic.") ||
                id.contains("bluetooth") || id.contains("wifi") ||
                id.contains("remote") || id.contains("tvinput");
    }

    private void disconnectClient() {
        synchronized (lock) {
            closeClientLocked();
            connected = false;
            connectedUid = -1;
        }
    }

    private void closeClientLocked() {
        Object old = client;
        client = null;
        if (old != null) {
            try { old.getClass().getMethod("close").invoke(old); } catch (Throwable ignored) { }
        }
    }

    private static final class Endpoint {
        final String host;
        final int port;
        Endpoint(String host, int port) { this.host = host; this.port = port; }
    }
}
