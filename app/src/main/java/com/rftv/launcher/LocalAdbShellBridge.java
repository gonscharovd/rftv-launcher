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
import java.net.Inet4Address;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.util.ArrayList;
import java.util.List;
import java.net.NetworkInterface;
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
    private Socket pendingLegacySocket;
    private volatile String status = "Локальный ADB ещё не проверялся";
    private volatile boolean connected;
    private volatile int connectedUid = -1;
    private volatile int connectedPort = -1;
    private volatile boolean legacyListenerReached;
    private volatile boolean pairingMayBeNeeded;

    public boolean shouldOfferPairing() { return pairingMayBeNeeded; }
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
    public int getConnectedPort() { return isConnected() ? connectedPort : -1; }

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
        legacyListenerReached = false;
        try {
            // A vendor may bind adbd only to the TV's own LAN interface, not loopback.
            // Never scan the LAN or accept a remote device; only addresses assigned to this TV.
            Exception lastTransportFailure = null;
            List<InetAddress> endpoints = legacyLocalAddresses();
            for (InetAddress address : endpoints) {
                if (Thread.currentThread().isInterrupted()) return false;
                if (!address.isLoopbackAddress() && !isLocalAddress(address)) continue;
                Socket socket = new Socket();
                try {
                    socket.connect(new InetSocketAddress(address, 5555), 500);
                } catch (Exception failure) {
                    socket.close();
                    if (!canRetryEndpoint(failure) && !(failure instanceof SocketTimeoutException)) throw failure;
                    lastTransportFailure = failure;
                    continue;
                }
                try {
                    legacyListenerReached = true;
                    connectLegacySocket(socket, 4000, 25000);
                    status = "Доступ получен";
                    // The installed transport now owns the connected socket.
                    return true;
                } catch (Throwable failure) {
                    socket.close();
                    throw failure;
                }
            }
            status = "Отладка по сети недоступна. Открой настройки ТВ.";
            if (lastTransportFailure != null) {
                android.util.Log.w("RFTVManager", "No reachable local ADB transport");
            }
            return false;
        } catch (Throwable error) {
            disconnectClient();
            status = "ADB: " + legacyFailureReason(error) + ".";
            android.util.Log.w("RFTVManager", "Legacy local ADB connection failed: " + legacyFailureReason(error));
            return false;
        }
    }

    // The same verified path is exercised by a loopback daemon fixture on Android.
    void connectLegacySocket(Socket socket, int responseMs, int consentMs) throws Exception {
        InetAddress address = socket.getInetAddress();
        if (address == null || (!address.isLoopbackAddress() && !isLocalAddress(address))) {
            socket.close();
            throw new SecurityException("ADB endpoint must belong to this device");
        }
        synchronized (lock) {
            if (Thread.currentThread().isInterrupted()) {
                socket.close();
                throw new InterruptedException();
            }
            pendingLegacySocket = socket;
        }
        try {
            configurePersistentIdentity();
            LegacyAdbTransport candidate = LegacyAdbTransport.authorize(socket, responseMs, consentMs);
            verifyAndInstall(candidate, socket.getPort());
        } catch (Throwable error) {
            socket.close();
            throw error;
        } finally {
            synchronized (lock) {
                if (pendingLegacySocket == socket) pendingLegacySocket = null;
            }
        }
    }

    /**
     * OEM TVs on Android 11+ may still use ordinary TCP/5555 and never
     * advertise wireless-debug pairing. Try only this device's own addresses.
     * An actual RSA refusal/timeout stays visible; do not silently try to
     * bypass it. If no legacy listener exists, try the paired TLS path.
     */
    public boolean connectAvailable() {
        pairingMayBeNeeded = false;
        if (connectLegacy()) return true;
        if (!canUsePairedFallback(Build.VERSION.SDK_INT, legacyListenerReached, Thread.currentThread().isInterrupted())) return false;
        if (connectPaired()) return true;
        pairingMayBeNeeded = !Thread.currentThread().isInterrupted();
        if (pairingMayBeNeeded) {
            android.util.Log.i("RFTVManager", "Optional paired ADB unavailable: " + status);
            status = "Доступ не получен. Включи «Отладка по USB» или «Отладка по сети» в настройках ТВ, если она есть. " +
                    "Если ТВ требует код в разделе «Отладка по Wi-Fi», выбери сопряжение в настройках ТВ-менеджера.";
        }
        return false;
    }

    static boolean canUsePairedFallback(int sdk, boolean listenerReached, boolean interrupted) {
        return sdk >= 30 && !listenerReached && !interrupted;
    }

    /** Reconnect after a previous successful pairing without asking for the code again. */
    public boolean connectPaired() {
        if (Build.VERSION.SDK_INT < 30) return connectLegacy();
        disconnectClient();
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
            status = "ADB: " + legacyFailureReason(error) + ". Проверь отладку по Wi‑Fi и повтори сопряжение.";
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
                throw new ConnectionFailure("Не найден сервис сопряжения. Включи «Отладку по Wi‑Fi» и открой экран сопряжения.");
            }
            runPair(pairing.host, pairing.port, pairingCode);
            Endpoint connect = discover(CONNECT_SERVICE, 12);
            if (connect == null) {
                throw new ConnectionFailure("Сопряжение выполнено, но ADB-порт подключения не обнаружен. Проверь, что «Отладка по Wi‑Fi» включена.");
            }
            connectTo(connect.host, connect.port);
            status = "ADB сопряжён и подключён · ключ сохранён локально";
            return true;
        } catch (Throwable error) {
            disconnectClient();
            status = error instanceof ConnectionFailure ? error.getMessage() :
                    "Не удалось подключить ADB: " + legacyFailureReason(error) +
                    ". Проверь отладку по Wi‑Fi и запроси новый код.";
            return false;
        }
    }

    public void disconnect() {
        disconnectClient();
        status = "Локальный ADB отключён. Анализ пакетов и светофор доступны.";
    }

    private List<InetAddress> legacyLocalAddresses() {
        List<InetAddress> candidates = new ArrayList<>();
        try {
            candidates.add(InetAddress.getByName("127.0.0.1"));
            java.util.Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
            while (interfaces != null && interfaces.hasMoreElements()) {
                NetworkInterface network = interfaces.nextElement();
                if (!network.isUp() || network.isLoopback()) continue;
                java.util.Enumeration<InetAddress> addresses = network.getInetAddresses();
                while (addresses.hasMoreElements()) {
                    InetAddress address = addresses.nextElement();
                    if (address instanceof Inet4Address && !address.isAnyLocalAddress() &&
                            !address.isMulticastAddress() && !address.isLoopbackAddress()) {
                        candidates.add(address);
                    }
                }
            }
        } catch (Exception ignored) {
            // Loopback can still be checked if the underlying firmware denies enumeration.
        }
        List<InetAddress> unique = new ArrayList<>(new java.util.LinkedHashSet<>(candidates));
        return unique.subList(0, Math.min(4, unique.size()));
    }

    // Only a TCP refusal or missing route proves authorization never began.
    static boolean canRetryEndpoint(Throwable error) {
        Throwable cause = error instanceof java.lang.reflect.InvocationTargetException ? error.getCause() : error;
        return cause instanceof java.net.ConnectException || cause instanceof java.net.NoRouteToHostException;
    }

    static ConnectionFailure stageFailure(String stage, Throwable error) {
        String reason = legacyFailureReason(error);
        if (stage.startsWith("Проверка") && reason.contains("RSA")) reason = "ТВ не ответил вовремя";
        return new ConnectionFailure(stage + ": " + reason);
    }

    // Only messages authored by this bridge are safe to surface. Library errors
    // may contain transport details or pairing data.
    static final class ConnectionFailure extends IllegalStateException {
        ConnectionFailure(String message) { super(message); }
    }

    static String legacyFailureReason(Throwable error) {
        Throwable cause = error;
        for (int depth = 0; cause != null && depth < 8; depth++) {
            if (cause instanceof ConnectionFailure) return cause.getMessage();
            if (cause instanceof SocketTimeoutException) return "истекло время ожидания ответа или разрешения RSA";
            if (cause instanceof SecurityException) return "прошивка запретила доступ";
            if (cause instanceof ClassNotFoundException || cause instanceof NoSuchMethodException ||
                    cause instanceof LinkageError) return "ошибка совместимости ADB-клиента";
            if (cause instanceof java.security.GeneralSecurityException) return "не удалось проверить ключ ADB";
            if (cause.getCause() == null || cause.getCause() == cause) break;
            cause = cause.getCause();
        }
        return cause == null ? "неизвестная ошибка" : cause.getClass().getSimpleName();
    }

    private void connectTo(String host, int port) throws Exception {
        connectTo(host, port, 2000, 4000);
    }

    private void connectTo(String host, int port, int connectTimeoutMs, int socketTimeoutMs) throws Exception {
        InetAddress local = InetAddress.getByName(host);
        if (!local.isLoopbackAddress() && !isLocalAddress(local)) {
            throw new SecurityException("ADB endpoint is no longer local to this TV");
        }
        Class<?> adbClass = Class.forName("com.flyfishxu.kadb.Kadb");
        Constructor<?> constructor = adbClass.getConstructor(
                String.class, int.class, int.class, int.class);
        Object candidate = constructor.newInstance(host, port, connectTimeoutMs, socketTimeoutMs);
        String stage = "Подключение и разрешение ADB";
        boolean authorized = false;
        try {
            // Kadb connects lazily. This read starts the handshake before sending shell commands.
            adbClass.getMethod("supportsFeature", String.class).invoke(candidate, "shell_v2");
            authorized = true;
            verifyAndInstall(candidate, port);
        } catch (Throwable error) {
            closeTransport(candidate);
            if (!authorized && canRetryEndpoint(error) && error instanceof java.lang.reflect.InvocationTargetException)
                throw (java.lang.reflect.InvocationTargetException) error;
            throw stageFailure(stage, error);
        }
    }

    private void verifyAndInstall(Object candidate, int port) throws Exception {
        String stage = "Проверка пользователя ADB";
        try {
            if (Thread.currentThread().isInterrupted()) throw new InterruptedException();
            LegacyAdbTransport.Result uid = shellOn(candidate, "id -u");
            int shellUid = uid.getExitCode() == 0 ? parseShellUid(uid.getOutput()) : -1;
            if (shellUid != 0 && shellUid != 2000)
                throw new ConnectionFailure("ТВ не подтвердил пользователя ADB");
            stage = "Проверка команд ADB";
            LegacyAdbTransport.Result response = shellOn(candidate, "echo RFTV_ADB_READY");
            if (response.getExitCode() != 0 || !"RFTV_ADB_READY".equals(response.getOutput() == null ? null : response.getOutput().trim()))
                throw new ConnectionFailure("ТВ не подтвердил тестовую команду ADB");
            synchronized (lock) {
                if (Thread.currentThread().isInterrupted() ||
                        (candidate instanceof LegacyAdbTransport &&
                            (pendingLegacySocket == null || pendingLegacySocket.isClosed()))) throw new InterruptedException();
                closeClientLocked();
                client = candidate;
                connected = true;
                connectedUid = shellUid;
                connectedPort = port;
            }
        } catch (Throwable error) {
            closeTransport(candidate);
            throw stageFailure(stage, error);
        }
    }

    private static LegacyAdbTransport.Result shellOn(Object transport, String command)
            throws Exception {
        if (transport instanceof LegacyAdbTransport) return ((LegacyAdbTransport) transport).shell(command);
        Object result = transport.getClass().getMethod("shell", String.class).invoke(transport, command);
        return new LegacyAdbTransport.Result(
                (int) result.getClass().getMethod("getExitCode").invoke(result),
                (String) result.getClass().getMethod("getAllOutput").invoke(result));
    }

    private static void closeTransport(Object transport) {
        if (transport == null) return;
        try {
            if (transport instanceof AutoCloseable) ((AutoCloseable) transport).close();
            else transport.getClass().getMethod("close").invoke(transport);
        } catch (Exception ignored) { }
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
            throw new ConnectionFailure("Истекло время сопряжения ADB");
        }
        if (failure.get() != null) throw new Exception("Сопряжение ADB отклонено", failure.get());
    }

    private void configurePersistentIdentity() throws Exception {
        File directory = new File(context.getFilesDir(), "adb");
        if (!directory.exists() && !directory.mkdirs()) {
            throw new ConnectionFailure("Не удалось создать каталог ключа ADB");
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
        try {
            nsd.discoverServices(serviceType, NsdManager.PROTOCOL_DNS_SD, listener);
            resolved.await(timeoutSeconds, TimeUnit.SECONDS);
            return endpoint.get();
        } finally {
            try { nsd.stopServiceDiscovery(listener); } catch (Throwable ignored) { }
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

    // HOME recovery is scoped to an existing verified connection, user 0 and
    // real enabled/exported HOME components. No package disable or arbitrary shell API.
    private static final String HOME_COMPONENT_PATTERN =
            "[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+/[A-Za-z0-9_.$]+";

    private static final String HOME_RESOLVE_INFO_PATTERN =
            "priority=-?\\d+ preferredOrder=-?\\d+ match=0x[0-9a-fA-F]+ specificIndex=-?\\d+ isDefault=(true|false)";

    static String parseHomeComponent(String output) {
        if (output == null) return null;
        String[] lines = output.trim().split("\\r?\\n");
        if (lines.length != 2 || !lines[0].trim().matches(HOME_RESOLVE_INFO_PATTERN)) return null;
        String raw = lines[1].trim();
        if (!raw.matches(HOME_COMPONENT_PATTERN)) return null;
        android.content.ComponentName result = android.content.ComponentName.unflattenFromString(raw);
        return result == null ? null : result.flattenToString();
    }

    /** Android 10+ assigns ROLE_HOME by package, not the class passed on the shell.
     * Accept only a complete list with exactly one HOME component in each affected
     * package. Older or OEM-specific output that cannot be parsed fails closed.
     */
    static List<String> parseHomeCandidates(String output) {
        if (output == null) return null;
        String[] lines = output.trim().split("\\r?\\n");
        if (lines.length < 4 || !lines[0].trim().matches("[1-9][0-9]* activities found:")) return null;
        try {
            int count = Integer.parseInt(lines[0].trim().split(" ")[0]);
            if (count != (lines.length - 1) / 3 || (lines.length - 1) % 3 != 0) return null;
            List<String> candidates = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                int offset = i * 3 + 1;
                if (!lines[offset].trim().equals("Activity #" + i + ":") ||
                        !lines[offset + 1].trim().matches(HOME_RESOLVE_INFO_PATTERN)) return null;
                String raw = lines[offset + 2].trim();
                if (!raw.matches(HOME_COMPONENT_PATTERN)) return null;
                android.content.ComponentName component = android.content.ComponentName.unflattenFromString(raw);
                if (component == null || candidates.contains(component.flattenToString())) return null;
                candidates.add(component.flattenToString());
            }
            return candidates;
        } catch (RuntimeException error) { return null; }
    }

    static boolean uniqueHomeForPackage(List<String> candidates, String expected) {
        if (candidates == null || expected == null || !expected.matches(HOME_COMPONENT_PATTERN)) return false;
        android.content.ComponentName requested = android.content.ComponentName.unflattenFromString(expected);
        if (requested == null) return false;
        int count = 0;
        boolean found = false;
        for (String value : candidates) {
            android.content.ComponentName component = android.content.ComponentName.unflattenFromString(value);
            if (component == null) return false;
            if (requested.getPackageName().equals(component.getPackageName())) {
                count++;
                found |= requested.equals(component);
            }
        }
        return count == 1 && found;
    }

    private boolean homeChannelCurrent(Object transport) {
        return transport != null && isConnected() && client == transport &&
                (connectedUid == 0 || connectedUid == 2000);
    }

    static boolean isHomeUserZero(String output) {
        return output != null && "0".equals(output.trim());
    }

    private boolean homeUserZeroOn(Object transport) throws Exception {
        if (!homeChannelCurrent(transport)) return false;
        LegacyAdbTransport.Result user = shellOn(transport, "am get-current-user");
        return user.getExitCode() == 0 && isHomeUserZero(user.getOutput()) && homeChannelCurrent(transport);
    }

    private List<String> queryHomeCandidatesOn(Object transport) throws Exception {
        if (!homeUserZeroOn(transport)) return null;
        LegacyAdbTransport.Result result = shellOn(transport,
                "cmd package query-activities --brief --user 0 -a android.intent.action.MAIN -c android.intent.category.HOME");
        return result.getExitCode() == 0 && homeChannelCurrent(transport) ? parseHomeCandidates(result.getOutput()) : null;
    }

    private String readHomeOwnerOn(Object transport) throws Exception {
        if (!homeUserZeroOn(transport)) return null;
        LegacyAdbTransport.Result home = shellOn(transport, "cmd package resolve-activity --brief --user 0 -a android.intent.action.MAIN -c android.intent.category.HOME");
        return home.getExitCode() == 0 && homeChannelCurrent(transport) ? parseHomeComponent(home.getOutput()) : null;
    }

    String readHomeOwner() {
        try { return readHomeOwnerOn(client); }
        catch (Exception error) { return null; }
    }

    private boolean isLocalHomeCandidate(String value) {
        if (value == null || !value.matches(HOME_COMPONENT_PATTERN)) return false;
        android.content.ComponentName component = android.content.ComponentName.unflattenFromString(value);
        if (component == null || "android".equals(component.getPackageName()) ||
                "com.android.settings".equals(component.getPackageName())) return false;
        String suffix = component.getClassName().substring(component.getClassName().lastIndexOf('.') + 1)
                .toLowerCase(java.util.Locale.ROOT);
        if (suffix.contains("fallback") || suffix.contains("resolver") || suffix.contains("setup") ||
                suffix.contains("factory") || suffix.contains("settings") || suffix.contains("provision")) return false;
        try {
            android.content.Intent intent = new android.content.Intent(android.content.Intent.ACTION_MAIN)
                    .addCategory(android.content.Intent.CATEGORY_HOME);
            for (android.content.pm.ResolveInfo row : context.getPackageManager().queryIntentActivities(intent,
                    android.content.pm.PackageManager.MATCH_DEFAULT_ONLY)) {
                android.content.pm.ActivityInfo info = row.activityInfo;
                if (info != null && info.enabled && info.exported && info.applicationInfo.enabled &&
                        component.equals(new android.content.ComponentName(info.packageName, info.name))) return true;
            }
        } catch (Exception ignored) { }
        return false;
    }

    boolean isHomeCandidate(String value) {
        Object transport = client;
        try {
            return isLocalHomeCandidate(value) &&
                    uniqueHomeForPackage(queryHomeCandidatesOn(transport), value) &&
                    homeChannelCurrent(transport);
        } catch (Exception error) { return false; }
    }

    boolean setVerifiedHome(String expected, String target) {
        Object transport = client;
        if (!isLocalHomeCandidate(expected) || !isLocalHomeCandidate(target)) return false;
        android.content.ComponentName prior = android.content.ComponentName.unflattenFromString(expected);
        android.content.ComponentName next = android.content.ComponentName.unflattenFromString(target);
        if (prior == null || next == null || prior.getPackageName().equals(next.getPackageName())) return false;
        try {
            // Validate both package-level roles against shell-visible HOME candidates,
            // not just app-visible candidates. An ambiguous same-package activity
            // cannot be restored exactly by Android 10+'s package-level setter.
            if (!expected.equals(readHomeOwnerOn(transport))) return false;
            List<String> candidates = queryHomeCandidatesOn(transport);
            if (!uniqueHomeForPackage(candidates, expected) || !uniqueHomeForPackage(candidates, target) ||
                    !isLocalHomeCandidate(expected) || !isLocalHomeCandidate(target)) return false;
            // Last read immediately before the user-confirmed fixed command.
            if (!expected.equals(readHomeOwnerOn(transport)) || !homeChannelCurrent(transport)) return false;
            LegacyAdbTransport.Result result = shellOn(transport, "cmd package set-home-activity --user 0 " + target);
            return result.getExitCode() == 0 && homeChannelCurrent(transport);
        } catch (Exception e) { return false; }
    }

    /** Fixed Android ActivityManager command: only OS-selected safe cached/background processes. */
    public boolean clearCachedProcesses() {
        Object current = client;
        if (!isConnected() || current == null || (connectedUid != 0 && connectedUid != 2000)) return false;
        try {
            // No force-stop, package changes, root escalation, or arbitrary shell input.
            LegacyAdbTransport.Result response = shellOn(current, "am kill-all");
            String output = response.getOutput();
            return response.getExitCode() == 0 && client == current && isConnected() &&
                    (output == null || output.trim().isEmpty());
        } catch (Exception e) {
            return false;
        }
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
            LegacyAdbTransport.Result response = runShell("cmd package " + command + " --user 0 " + packageName);
            int exit = response.getExitCode();
            String output = response.getOutput();
            if (exit != 0) {
                response = runShell("pm " + command + " --user 0 " + packageName);
                exit = response.getExitCode();
                output = response.getOutput();
            }
            return exit == 0 ? "OK: " + (output == null ? "" : output.trim()) :
                    "ERROR (exit " + exit + "): " + (output == null ? "" : output.trim());
        } catch (Throwable error) {
            return "ERROR: " + (error.getMessage() == null ? "ADB shell failed" : error.getMessage());
        }
    }

    private LegacyAdbTransport.Result runShell(String command) throws Exception {
        Object current = client;
        if (current == null) throw new IllegalStateException("ADB connection is closed");
        return shellOn(current, command);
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
                id.equals("com.android.captiveportallogin") ||
                id.equals("com.google.android.captiveportallogin") ||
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
            if (pendingLegacySocket != null) {
                try { pendingLegacySocket.close(); } catch (java.io.IOException ignored) { }
                pendingLegacySocket = null;
            }
            closeClientLocked();
            connected = false;
            connectedUid = -1;
            connectedPort = -1;
        }
    }

    private void closeClientLocked() {
        Object old = client;
        client = null;
        closeTransport(old);
    }

    private static final class Endpoint {
        final String host;
        final int port;
        Endpoint(String host, int port) { this.host = host; this.port = port; }
    }
}
