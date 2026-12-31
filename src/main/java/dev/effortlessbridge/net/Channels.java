package dev.effortlessbridge.net;

import java.util.List;

public final class Channels {
    private static final String NAMESPACE = "effortlessbuilding:";

    // client -> server
    public static final String PLACE = NAMESPACE + "place_build_mode";
    public static final String BREAK = NAMESPACE + "break_build_mode";
    public static final String UNDO = NAMESPACE + "undo";
    public static final String REDO = NAMESPACE + "redo";
    public static final String UPDATE_MODIFIERS = NAMESPACE + "update_modifiers";
    public static final String UPDATE_CONFIG = NAMESPACE + "update_server_config";
    public static final String QUERY_AE2 = NAMESPACE + "query_ae2_count";
    public static final String MODE_HINT = NAMESPACE + "build_mode_hint";

    // server -> client
    public static final String SYNC_MODIFIERS = NAMESPACE + "sync_modifiers";
    public static final String SYNC_CONFIG = NAMESPACE + "sync_server_config";
    public static final String SYNC_AE2 = NAMESPACE + "sync_ae2_count";

    public static final List<String> SERVERBOUND =
            List.of(PLACE, BREAK, UNDO, REDO, UPDATE_MODIFIERS, UPDATE_CONFIG, QUERY_AE2, MODE_HINT);
    public static final List<String> CLIENTBOUND = List.of(SYNC_MODIFIERS, SYNC_CONFIG, SYNC_AE2);

    private Channels() {}

    public static boolean isOurs(String channel) {
        return channel.startsWith(NAMESPACE);
    }
}
