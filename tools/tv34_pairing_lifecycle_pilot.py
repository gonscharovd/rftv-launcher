import re, subprocess, time, xml.etree.ElementTree as ET

def adb(*args, timeout=15):
    p = subprocess.run(["adb", *args], capture_output=True, text=True, timeout=timeout)
    if p.returncode != 0:
        raise RuntimeError("ADB command failed: " + args[0])
    return p.stdout

def shell(*args):
    return adb("shell", *args)

def screen():
    # Keep the pairing code and the UI hierarchy out of CI logs/artifacts.
    for _ in range(3):
        try:
            shell("uiautomator", "dump", "/data/local/tmp/rftv-lifecycle.xml")
            raw = shell("cat", "/data/local/tmp/rftv-lifecycle.xml")
            shell("rm", "/data/local/tmp/rftv-lifecycle.xml")
            return ET.fromstring(raw)
        except (RuntimeError, ET.ParseError):
            time.sleep(1)
    raise RuntimeError("UI hierarchy unavailable")

def nodes(tree, label):
    return [n for n in tree.iter("node") if n.get("text", "").strip().casefold() == label.casefold()]

def click(tree, node):
    parents = {c: p for p in tree.iter() for c in p}
    target = node
    while target.get("clickable") != "true" and target in parents:
        target = parents[target]
    if target.get("clickable") != "true":
        target = node
    b = [int(x) for x in re.findall(r"\d+", target.get("bounds", ""))]
    if len(b) != 4 or b[2] <= b[0] or b[3] <= b[1]:
        raise RuntimeError("UI item has no visible bounds")
    shell("input", "tap", str((b[0]+b[2])//2), str((b[1]+b[3])//2))
    time.sleep(1.5)

def find(label, scroll=False):
    for _ in range(36 if scroll else 5):
        tree = screen()
        hits = nodes(tree, label)
        if len(hits) == 1:
            return tree, hits[0]
        if scroll:
            shell("input", "keyevent", "KEYCODE_DPAD_DOWN")
        time.sleep(.25)
    return None

def result(s):
    print("PAIRING_LIFECYCLE_RESULT=" + s, flush=True)

def listeners(port):
    try:
        # ss only, no active connection or authentication attempt.
        out = shell("ss", "-ltn")
        if "State" not in out and "Local Address" not in out:
            return None
        return any(re.search(r":%d(?:\s|$)" % port, line) for line in out.splitlines())
    except RuntimeError:
        return None

def wifi_state():
    # AOSP WifiShellCommand status. Never print SSID/BSSID, addresses or raw output.
    try:
        value = shell("cmd", "wifi", "status")
        connected = bool(re.search(r"(?m)^Wifi is connected to ", value))
        fixture = bool(re.search(r'(?m)^Wifi is connected to "?AndroidWifi"?(?:\\s|$)', value))
        return connected, fixture
    except RuntimeError:
        return False, False

def prepare_fixture_wifi():
    before, fixture = wifi_state()
    print("WIFI_CONNECTED_BEFORE=" + str(before).lower(), flush=True)
    if not before:
        # Official emulator's simulated open AP, test setup only.
        # This is not a debug access grant; the native consent remains required.
        try:
            shell("cmd", "wifi", "set-wifi-enabled", "enabled")
            time.sleep(2)
            shell("cmd", "wifi", "connect-network", "AndroidWifi", "open")
        except RuntimeError:
            pass
    for _ in range(12):
        connected, fixture = wifi_state()
        if connected:
            break
        time.sleep(1)
    print("WIFI_CONNECTED_AFTER=" + str(connected).lower(), flush=True)
    print("EMULATOR_AP_CONNECTED=" + str(fixture).lower(), flush=True)
    return connected and fixture

def enable_with_consent():
    consent_seen = False
    for _ in range(10):
        if shell("settings", "get", "global", "adb_wifi_enabled").strip() == "1":
            print("NATIVE_CONSENT_OBSERVED=" + str(consent_seen).lower(), flush=True)
            return True
        tree = screen()
        text = " ".join(n.get("text", "") for n in tree.iter("node")).casefold()
        if "allow wireless debugging on this network" in text:
            consent_seen = True
            hits = nodes(tree, "Allow")
            # User's test authorization covers this isolated emulator's AP only.
            # Do not toggle persistent authorization, bypass consent, or click unknown dialogs.
            if len(hits) == 1 and wifi_state() == (True, True):
                click(tree, hits[0])
        time.sleep(1)
    print("NATIVE_CONSENT_OBSERVED=" + str(consent_seen).lower(), flush=True)
    return shell("settings", "get", "global", "adb_wifi_enabled").strip() == "1"

def main():
    sdk = shell("getprop", "ro.build.version.sdk").strip()
    if sdk != "34" or shell("getprop", "ro.kernel.qemu").strip() != "1" or "feature:android.software.leanback" not in shell("pm", "list", "features"):
        raise RuntimeError("unexpected test environment")
    if not prepare_fixture_wifi():
        return result("EMULATOR_WIFI_ASSOCIATION_NOT_CONFIRMED")
    shell("am", "start", "-a", "android.settings.APPLICATION_DEVELOPMENT_SETTINGS")
    time.sleep(2)
    item = find("Wireless debugging", scroll=True)
    if not item:
        return result("WIRELESS_DEBUG_MENU_NOT_OBSERVED")
    click(*item)
    print("WIRELESS_DEBUG_MENU_OBSERVED=true", flush=True)
    if shell("settings", "get", "global", "adb_wifi_enabled").strip() != "1":
        item = find("Enabled")
        if not item:
            return result("WIRELESS_DEBUG_ENABLE_UI_NOT_OBSERVED")
        click(*item)
        if not enable_with_consent():
            return result("WIRELESS_DEBUG_ACCESS_NOT_ENABLED_ON_CONFIRMED_WIFI")
    item = find("Pair device with pairing code")
    if not item:
        return result("PAIRING_CODE_MENU_NOT_OBSERVED")
    click(*item)
    # AOSP uses numeric code and IP:port within the pairing guidance. Only retain port in memory.
    port = None
    for _ in range(6):
        tree = screen()
        for node in tree.iter("node"):
            m = re.search(r"(?:\d{1,3}\.){3}\d{1,3}:(\d{2,5})\b", node.get("text", ""))
            if m:
                port = int(m.group(1))
                break
        if port:
            break
        time.sleep(.5)
    if not port:
        return result("PAIRING_ENDPOINT_NOT_OBSERVED")
    before = listeners(port)
    print("PAIRING_ENDPOINT_OBSERVED=true", flush=True)
    if before is not True:
        return result("PAIRING_LISTENER_NOT_OBSERVABLE_WHILE_RESUMED")
    # This first check isolates the native Settings lifecycle; it does not install or open RFTV.
    before_activity = [line.strip() for line in shell("dumpsys", "activity", "activities").splitlines() if "mResumedActivity" in line or "topResumedActivity" in line]
    shell("input", "keyevent", "KEYCODE_HOME")
    time.sleep(2)
    after_activity = [line.strip() for line in shell("dumpsys", "activity", "activities").splitlines() if "mResumedActivity" in line or "topResumedActivity" in line]
    if not before_activity or not after_activity or before_activity == after_activity:
        return result("NATIVE_HOME_TRANSITION_NOT_OBSERVED")
    print("NATIVE_HOME_TRANSITION_OBSERVED=true", flush=True)
    after = []
    for _ in range(3):
        after.append(listeners(port))
        time.sleep(1)
    if all(v is False for v in after):
        return result("PAIRING_LISTENER_CLOSED_AFTER_NATIVE_HOME")
    if all(v is True for v in after):
        return result("PAIRING_LISTENER_PERSISTED_AFTER_NATIVE_HOME")
    return result("PAIRING_LISTENER_AFTER_NATIVE_HOME_INCONCLUSIVE")

try:
    main()
except (RuntimeError, subprocess.TimeoutExpired, ET.ParseError):
    # No exception text or raw device output could expose a code.
    result("DIAGNOSTIC_INCONCLUSIVE")
