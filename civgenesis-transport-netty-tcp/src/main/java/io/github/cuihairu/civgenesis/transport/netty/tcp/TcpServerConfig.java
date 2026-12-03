package io.github.cuihairu.civgenesis.transport.netty.tcp;

import io.github.cuihairu.civgenesis.codec.tlv.TlvFrameCodec;

public record TcpServerConfig(
        int bossThreads,
        int workerThreads,
        String host,
        int port,
        int soBacklog,
        int recvBufBytes,
        int sendBufBytes,
        boolean pooledAllocator,
        int maxFrameBytes,
        int idleTimeoutSeconds,
        int maxTlvCount,
        int maxTlvValueBytes,
        int lowWaterMarkBytes,
        int highWaterMarkBytes
) {
    public static TcpServerConfig defaults() {
        return new TcpServerConfig(
                1,
                0,
                "0.0.0.0",
                9999,
                1024,
                0,
                0,
                true,
                1024 * 1024,
                30,
                TlvFrameCodec.DEFAULT_MAX_TLV_COUNT,
                TlvFrameCodec.DEFAULT_MAX_TLV_VALUE_BYTES,
                64 * 1024,
                256 * 1024
        );
    }
}

