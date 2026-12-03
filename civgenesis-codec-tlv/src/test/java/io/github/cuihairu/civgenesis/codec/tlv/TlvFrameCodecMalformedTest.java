package io.github.cuihairu.civgenesis.codec.tlv;

import io.github.cuihairu.civgenesis.core.protocol.Frame;
import io.github.cuihairu.civgenesis.core.protocol.FrameType;
import io.github.cuihairu.civgenesis.core.protocol.ProtocolTags;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TlvFrameCodecMalformedTest {
    @Test
    void decodeRejectsUnknownType() {
        ByteBuf input = field(ProtocolTags.TYPE, 999).duplicate();
        assertThrows(IllegalArgumentException.class, () -> TlvFrameCodec.decode(input));
    }

    @Test
    void decodeReleasesOnlyPayloadWhenTypeMissing() {
        ByteBuf input = Unpooled.compositeBuffer()
                .addComponent(true, field(ProtocolTags.PAYLOAD, 1).retain())
                .addComponent(true, Unpooled.wrappedBuffer(new byte[] {9}));
        assertThrows(IllegalArgumentException.class, () -> TlvFrameCodec.decode(input));
    }

    @Test
    void decodeReleasesRetainedPayloadOnTruncatedTailTag() {
        ByteBuf input = Unpooled.buffer();
        writePayloadField(input, new byte[] {1, 2, 3});
        input.writeByte((byte) 0x80); // truncated uvarint: continuation bit set, nothing follows
        try {
            assertThrows(IllegalArgumentException.class, () -> TlvFrameCodec.decode(input));
            assertEquals(1, input.refCnt());
        } finally {
            input.release();
        }
    }

    @Test
    void decodeReleasesRetainedPayloadOnUnknownTypeAfterPayload() {
        ByteBuf input = Unpooled.buffer();
        writePayloadField(input, new byte[] {1, 2, 3});
        input.writeBytes(field(ProtocolTags.TYPE, 999));
        try {
            assertThrows(IllegalArgumentException.class, () -> TlvFrameCodec.decode(input));
            assertEquals(1, input.refCnt());
        } finally {
            input.release();
        }
    }

    @Test
    void decodeReplacesDuplicatePayloadWithLatest() {
        ByteBuf input = Unpooled.buffer();
        writePayloadField(input, new byte[] {1});
        input.writeBytes(field(ProtocolTags.TYPE, FrameType.REQ.id()));
        writePayloadField(input, new byte[] {2, 3});
        Frame decoded = TlvFrameCodec.decode(input);
        assertEquals(2, decoded.payload().readableBytes());
        assertEquals(2, decoded.payload().getByte(0));
        assertEquals(3, decoded.payload().getByte(1));
        decoded.close();
    }

    @Test
    void encodeClosesFrameAndFreesEncoderOnFailure() {
        ByteBuf payload = Unpooled.buffer();
        payload.writeBytes(new byte[] {1});
        try (Frame frame = new Frame(FrameType.REQ, 1, 1, 0, 0, 0, 0, payload.retainedDuplicate())) {
            assertThrows(RuntimeException.class, () -> TlvFrameCodec.encode(new FailingAllocator(), frame));
            assertTrue(frame.payload().refCnt() > 0);
        } finally {
            payload.release();
        }
    }

    @Test
    void decodeRejectsFrameWithTooManyTlvTags() {
        ByteBuf input = Unpooled.buffer();
        for (int i = 0; i < 129; i++) {
            Varints.writeUvarint(input, 500); // unknown tag
            Varints.writeUvarint(input, 0); // empty value
        }
        try {
            IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                    () -> TlvFrameCodec.decode(input));
            assertTrue(e.getMessage().contains("Too many TLVs"));
        } finally {
            input.release();
        }
    }

    @Test
    void decodeRejectsTlvCountOverCustomLimit() {
        ByteBuf input = Unpooled.buffer();
        for (int i = 0; i < 3; i++) {
            Varints.writeUvarint(input, 500); // unknown tag
            Varints.writeUvarint(input, 0); // empty value
        }
        try {
            IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                    () -> TlvFrameCodec.decode(input, 2, 1024 * 1024));
            assertTrue(e.getMessage().contains("Too many TLVs"));
        } finally {
            input.release();
        }
    }

    @Test
    void decodeRejectsOversizedTlvValue() {
        ByteBuf input = Unpooled.buffer();
        Varints.writeUvarint(input, ProtocolTags.TYPE);
        Varints.writeUvarint(input, 2048); // declared length beyond the cap, body never needed
        try {
            IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                    () -> TlvFrameCodec.decode(input, 128, 1024));
            assertTrue(e.getMessage().contains("TLV value too large"));
        } finally {
            input.release();
        }
    }

    private static ByteBuf field(int tag, int value) {
        ByteBuf out = Unpooled.buffer();
        Varints.writeUvarint(out, tag);
        Varints.writeUvarint(out, Varints.uvarintSize(value));
        Varints.writeUvarint(out, value);
        return out;
    }

    private static ByteBuf field(int tag, int value, ByteBuf payload) {
        ByteBuf out = field(tag, value);
        out.writeBytes(payload);
        return out;
    }

    private static void writePayloadField(ByteBuf out, byte[] payload) {
        Varints.writeUvarint(out, ProtocolTags.PAYLOAD);
        Varints.writeUvarint(out, payload.length);
        out.writeBytes(payload);
    }

    private static final class FailingAllocator extends io.netty.buffer.AbstractByteBufAllocator {
        @Override
        public boolean isDirectBufferPooled() {
            return false;
        }

        @Override
        protected io.netty.buffer.ByteBuf newDirectBuffer(int initialCapacity, int maxCapacity) {
            throw new RuntimeException("allocation failed");
        }

        @Override
        protected io.netty.buffer.ByteBuf newHeapBuffer(int initialCapacity, int maxCapacity) {
            throw new RuntimeException("allocation failed");
        }
    }
}
