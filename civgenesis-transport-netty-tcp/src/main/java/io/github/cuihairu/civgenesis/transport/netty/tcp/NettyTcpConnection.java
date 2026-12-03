package io.github.cuihairu.civgenesis.transport.netty.tcp;

import io.github.cuihairu.civgenesis.core.protocol.Frame;
import io.github.cuihairu.civgenesis.core.transport.Connection;
import io.netty.buffer.ByteBufAllocator;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.EventLoop;

import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

final class NettyTcpConnection implements Connection {
    // grace period a consumer gets to drain the outbound buffer once it stays
    // above the high water mark; past that the connection is closed so the
    // buffer cannot grow without bound
    private static final long SLOW_CONSUMER_GRACE_MILLIS = 10_000;

    private final long id;
    private final Channel channel;
    private final long slowConsumerGraceMillis;
    private final AtomicBoolean slowConsumerWatchdog = new AtomicBoolean();

    NettyTcpConnection(long id, Channel channel) {
        this(id, channel, SLOW_CONSUMER_GRACE_MILLIS);
    }

    NettyTcpConnection(long id, Channel channel, long slowConsumerGraceMillis) {
        this.id = id;
        this.channel = Objects.requireNonNull(channel, "channel");
        this.slowConsumerGraceMillis = slowConsumerGraceMillis;
        // the outbound buffer can cross the high water mark long after send()
        // returned (writes are drained by the event loop), so arm the
        // watchdog from the writability flip itself
        channel.pipeline().addLast(new ChannelInboundHandlerAdapter() {
            @Override
            public void channelWritabilityChanged(ChannelHandlerContext ctx) throws Exception {
                scheduleSlowConsumerClose();
                super.channelWritabilityChanged(ctx);
            }
        });
    }

    @Override
    public long id() {
        return id;
    }

    @Override
    public boolean isActive() {
        return channel.isActive();
    }

    @Override
    public ByteBufAllocator alloc() {
        return channel.alloc();
    }

    @Override
    public void send(Frame frame) {
        channel.writeAndFlush(frame);
    }

    @Override
    public void close() {
        channel.close();
    }

    private void scheduleSlowConsumerClose() {
        if (!channel.isActive() || channel.isWritable()) {
            return;
        }
        if (slowConsumerWatchdog.compareAndSet(false, true)) {
            EventLoop loop = channel.eventLoop();
            loop.schedule(() -> {
                slowConsumerWatchdog.set(false);
                if (channel.isActive() && !channel.isWritable()) {
                    channel.close();
                }
            }, slowConsumerGraceMillis, TimeUnit.MILLISECONDS);
        }
    }
}
