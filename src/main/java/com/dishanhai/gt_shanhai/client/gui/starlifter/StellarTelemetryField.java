package com.dishanhai.gt_shanhai.client.gui.starlifter;

import net.minecraft.network.chat.Component;

/** Values adapted from providers which own their own sampling and synchronization. */
public record StellarTelemetryField(Domain domain, String key, Component value, Visibility visibility) {
    public enum Domain { STRUCTURE, MODULE, NETWORK, TELEMETRY }
    public enum Visibility { PRIMARY, DETAILS, DIAGNOSTICS }
}
