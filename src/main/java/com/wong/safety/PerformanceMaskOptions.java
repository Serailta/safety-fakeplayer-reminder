package com.wong.safety;

/** 客户端性能卡的自选打码项，全部默认关闭。 */
final class PerformanceMaskOptions {
    boolean player;
    boolean server;
    boolean avatar;
    boolean cpu;
    boolean gpu;
    boolean system;
    boolean memory;
    boolean java;
    boolean fps;
    boolean ping;
    boolean network;
    boolean game;
    boolean comment;

    boolean all() {
        return player && server && avatar && cpu && gpu && system && memory && java
                && fps && ping && network && game && comment;
    }

    int count() {
        int n = 0;
        if (player) n++;
        if (server) n++;
        if (avatar) n++;
        if (cpu) n++;
        if (gpu) n++;
        if (system) n++;
        if (memory) n++;
        if (java) n++;
        if (fps) n++;
        if (ping) n++;
        if (network) n++;
        if (game) n++;
        if (comment) n++;
        return n;
    }

    void setAll(boolean value) {
        player = value;
        server = value;
        avatar = value;
        cpu = value;
        gpu = value;
        system = value;
        memory = value;
        java = value;
        fps = value;
        ping = value;
        network = value;
        game = value;
        comment = value;
    }

    void copyFrom(PerformanceMaskOptions other) {
        player = other.player;
        server = other.server;
        avatar = other.avatar;
        cpu = other.cpu;
        gpu = other.gpu;
        system = other.system;
        memory = other.memory;
        java = other.java;
        fps = other.fps;
        ping = other.ping;
        network = other.network;
        game = other.game;
        comment = other.comment;
    }
}
