package com.rftv.launcher;

import static org.junit.Assert.assertArrayEquals;

import io.github.muntashirakon.crypto.spake2.Spake2Context;
import io.github.muntashirakon.crypto.spake2.Spake2Role;
import java.nio.charset.StandardCharsets;
import org.junit.Test;

public class AdbSpake2CompatibilityTest {
    @Test
    public void aliceAndBobDeriveTheSameAesKeyForTheAdbPairingNames() {
        byte[] clientName = withTerminatingNul("adb pair client");
        byte[] serverName = withTerminatingNul("adb pair server");
        byte[] password = "123456".getBytes(StandardCharsets.UTF_8);
        Spake2Context alice = new Spake2Context(Spake2Role.Alice, clientName, serverName);
        Spake2Context bob = new Spake2Context(Spake2Role.Bob, serverName, clientName);
        try {
            byte[] aliceMessage = alice.generateMessage(password);
            byte[] bobMessage = bob.generateMessage(password);
            assertArrayEquals(alice.processMessage(bobMessage), bob.processMessage(aliceMessage));
        } finally {
            alice.destroy();
            bob.destroy();
        }
    }

    private static byte[] withTerminatingNul(String value) {
        byte[] text = value.getBytes(StandardCharsets.UTF_8);
        byte[] result = java.util.Arrays.copyOf(text, text.length + 1);
        result[result.length - 1] = 0;
        return result;
    }
}
