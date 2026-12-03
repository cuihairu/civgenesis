package io.github.cuihairu.civgenesis.transport.netty.ws;

import io.github.cuihairu.civgenesis.codec.tlv.TlvFrameCodec;
import io.github.cuihairu.civgenesis.core.observability.CivMetrics;
import io.github.cuihairu.civgenesis.core.protocol.Frame;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.MessageToMessageDecoder;
import io.netty.handler.codec.http.websocketx.BinaryWebSocketFrame;

import java.util.List;

final class NettyWsFrameDecoder extends MessageToMessageDecoder<BinaryWebSocketFrame> {
    private final CivMetrics metrics;
    private final int maxTlvCount;
    private final int maxTlvValueBytes;

    NettyWsFrameDecoder(CivMetrics metrics) {
        this(metrics, TlvFrameCodec.DEFAULT_MAX_TLV_COUNT, TlvFrameCodec.DEFAULT_MAX_TLV_VALUE_BYTES);
    }

    NettyWsFrameDecoder(CivMetrics metrics, int maxTlvCount, int maxTlvValueBytes) {
        this.metrics = metrics == null ? CivMetrics.noop() : metrics;
        this.maxTlvCount = maxTlvCount;
        this.maxTlvValueBytes = maxTlvValueBytes;
    }

    @Override
    protected void decode(ChannelHandlerContext ctx, BinaryWebSocketFrame msg, List<Object> out) {
        int bytes = msg.content().readableBytes();
        Frame frame = TlvFrameCodec.decode(msg.content().duplicate(), maxTlvCount, maxTlvValueBytes);
        metrics.onFrameIn("ws", frame.type(), frame.msgId(), bytes);
        out.add(frame);
    }
}
