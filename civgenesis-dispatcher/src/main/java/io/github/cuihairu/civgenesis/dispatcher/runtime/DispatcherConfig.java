package io.github.cuihairu.civgenesis.dispatcher.runtime;

public record DispatcherConfig(
        int maxInFlightPerConnection,
        int maxInFlightPerShard,
        RawPayloadMode rawPayloadMode,
        boolean closeOnNeedLogin,
        long requestTimeoutMillis,
        long slowRequestMillis,
        boolean dedupEnabled,
        int dedupMaxEntries,
        long dedupTtlMillis,
        int maxBufferedPushCount,
        long maxBufferedPushAgeMillis,
        long gzipMaxDecompressedBytes
) {
    /** Default gzip decompression cap: 32 MiB per payload. */
    public static final long DEFAULT_GZIP_MAX_DECOMPRESSED_BYTES = 32L * 1024 * 1024;

    public static DispatcherConfig defaults() {
        return new DispatcherConfig(
                64,
                2048,
                RawPayloadMode.RETAIN,
                false,
                5_000,
                200,
                true,
                1024,
                30_000,
                2000,
                60_000,
                DEFAULT_GZIP_MAX_DECOMPRESSED_BYTES
        );
    }
}
