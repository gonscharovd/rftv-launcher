package com.rftv.launcher;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class LocalAdbShellBridgeTest {
    @Test
    public void pairingCodeMustContainExactlySixAsciiDigits() {
        assertTrue(LocalAdbShellBridge.isValidPairingCode("042619"));
        assertFalse(LocalAdbShellBridge.isValidPairingCode("42619"));
        assertFalse(LocalAdbShellBridge.isValidPairingCode("0426190"));
        assertFalse(LocalAdbShellBridge.isValidPairingCode("04A619"));
        assertFalse(LocalAdbShellBridge.isValidPairingCode(null));
    }

    @Test
    public void packageStateMapsOnlySupportedCommands() {
        assertEquals("default-state", LocalAdbShellBridge.packageCommandForState(0));
        assertEquals("enable", LocalAdbShellBridge.packageCommandForState(1));
        assertEquals("disable", LocalAdbShellBridge.packageCommandForState(2));
        assertEquals("disable-user", LocalAdbShellBridge.packageCommandForState(3));
        assertEquals("disable-until-used", LocalAdbShellBridge.packageCommandForState(4));
        assertNull(LocalAdbShellBridge.packageCommandForState(-1));
        assertNull(LocalAdbShellBridge.packageCommandForState(5));
    }

    @Test
    public void hardProtectedPlatformPackagesCannotBeDisabled() {
        assertTrue(LocalAdbShellBridge.isHardProtectedPackage("com.rftv.launcher"));
        assertTrue(LocalAdbShellBridge.isHardProtectedPackage("com.android.systemui"));
        assertTrue(LocalAdbShellBridge.isHardProtectedPackage("com.android.settings"));
        assertTrue(LocalAdbShellBridge.isHardProtectedPackage("com.android.providers.media"));
        assertTrue(LocalAdbShellBridge.isHardProtectedPackage("com.mediatek.tv.service"));
        assertTrue(LocalAdbShellBridge.isHardProtectedPackage("com.vendor.bluetooth.service"));
        assertTrue(LocalAdbShellBridge.isHardProtectedPackage(null));
        assertFalse(LocalAdbShellBridge.isHardProtectedPackage("com.example.video.player"));
    }
}
