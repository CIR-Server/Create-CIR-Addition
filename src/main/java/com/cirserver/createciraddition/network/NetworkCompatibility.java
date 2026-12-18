package com.cirserver.createciraddition.network;

import com.cirserver.createciraddition.CreateCIRAddition;
import java.util.Objects;

/** CIR protocol allowlist; all other namespaces keep NeoForge's equality rule. */
public final class NetworkCompatibility {
    private NetworkCompatibility() {}

    public static boolean matches(String namespace, String left, String right) {
        if (!CreateCIRAddition.MOD_ID.equals(namespace)) {
            return Objects.equals(left, right);
        }
        String protocol = CreateCIRAddition.NETWORK_VERSION;
        return protocol.equals(left) && protocol.equals(right);
    }
}
