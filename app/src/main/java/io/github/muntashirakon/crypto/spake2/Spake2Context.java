package io.github.muntashirakon.crypto.spake2;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

/**
 * Small API adapter for Kadb 1.2.1. The underlying implementation is the
 * Apache-2.0 pure Kotlin SPAKE2 implementation wire-compatible with ADB/BoringSSL.
 */
public final class Spake2Context {
    private final Object delegate;

    @SuppressWarnings({"unchecked", "rawtypes"})
    public Spake2Context(Spake2Role role, byte[] name, byte[] peerName) {
        try {
            Class<?> roleType = Class.forName("io.github.dinbtechit.spake2.Spake2Role");
            Class<?> contextType = Class.forName("io.github.dinbtechit.spake2.Spake2Context");
            Enum mappedRole = Enum.valueOf((Class<? extends Enum>) roleType,
                    role == Spake2Role.Alice ? "ALICE" : "BOB");
            Constructor<?> constructor = contextType.getConstructor(
                    roleType, byte[].class, byte[].class);
            delegate = constructor.newInstance(mappedRole, name, peerName);
        } catch (Throwable error) {
            throw propagate("Could not initialize the ADB SPAKE2 context", error);
        }
    }

    public byte[] generateMessage(byte[] password) {
        return invokeBytes("generateMessage", password);
    }

    public byte[] processMessage(byte[] peerMessage) {
        return invokeBytes("processMessage", peerMessage);
    }

    public void destroy() {
        // The upstream context is single-use. Call its wipe/close hook when present.
        for (String methodName : new String[]{"destroy", "close"}) {
            try {
                Method method = delegate.getClass().getMethod(methodName);
                method.invoke(delegate);
                return;
            } catch (NoSuchMethodException ignored) {
                // Older compatible versions expose no explicit destruction hook.
            } catch (Throwable error) {
                throw propagate("Could not destroy the ADB SPAKE2 context", error);
            }
        }
    }

    private byte[] invokeBytes(String methodName, byte[] input) {
        try {
            Object value = delegate.getClass().getMethod(methodName, byte[].class)
                    .invoke(delegate, (Object) input);
            return (byte[]) value;
        } catch (Throwable error) {
            throw propagate("SPAKE2 " + methodName + " failed", error);
        }
    }

    private static RuntimeException propagate(String message, Throwable error) {
        Throwable cause = error instanceof InvocationTargetException && error.getCause() != null
                ? error.getCause() : error;
        if (cause instanceof RuntimeException) return (RuntimeException) cause;
        return new IllegalStateException(message, cause);
    }
}
