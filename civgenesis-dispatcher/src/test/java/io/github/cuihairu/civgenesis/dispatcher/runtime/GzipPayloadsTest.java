package io.github.cuihairu.civgenesis.dispatcher.runtime;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.buffer.UnpooledByteBufAllocator;
import org.junit.jupiter.api.Test;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class GzipPayloadsTest {

    @Test
    void decompressRejectsOutputBeyondCap() throws Exception {
        UnpooledByteBufAllocator alloc = UnpooledByteBufAllocator.DEFAULT;
        ByteBuf bomb = Unpooled.buffer();
        byte[] zeros = new byte[64 * 1024];
        for (int i = 0; i < 256; i++) {
            bomb.writeBytes(zeros); // 16 MiB of zeros compresses to a few KiB
        }
        ByteBuf gz = GzipPayloads.compress(alloc, bomb);
        bomb.release();
        try {
            assertThrows(IOException.class, () -> GzipPayloads.decompress(alloc, gz, 1024 * 1024));
        } finally {
            gz.release();
        }
    }

    @Test
    void decompressAllowsOutputWithinCap() throws Exception {
        UnpooledByteBufAllocator alloc = UnpooledByteBufAllocator.DEFAULT;
        ByteBuf src = Unpooled.buffer();
        byte[] zeros = new byte[64 * 1024];
        for (int i = 0; i < 8; i++) {
            src.writeBytes(zeros); // 512 KiB
        }
        ByteBuf gz = GzipPayloads.compress(alloc, src);
        src.release();
        try {
            ByteBuf out = GzipPayloads.decompress(alloc, gz, 1024 * 1024);
            try {
                assertEquals(512 * 1024, out.readableBytes());
            } finally {
                out.release();
            }
        } finally {
            gz.release();
        }
    }

    @Test
    void zeroCapMeansUnlimited() throws Exception {
        UnpooledByteBufAllocator alloc = UnpooledByteBufAllocator.DEFAULT;
        ByteBuf src = Unpooled.copiedBuffer(new byte[]{1, 2, 3, 4});
        ByteBuf gz = GzipPayloads.compress(alloc, src);
        src.release();
        try {
            ByteBuf out = GzipPayloads.decompress(alloc, gz, 0);
            try {
                assertEquals(4, out.readableBytes());
            } finally {
                out.release();
            }
        } finally {
            gz.release();
        }
    }
}
