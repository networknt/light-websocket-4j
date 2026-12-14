package com.networknt.websocket.router;

import io.undertow.websockets.core.AbstractReceiveListener;
import io.undertow.websockets.core.BufferedBinaryMessage;
import io.undertow.websockets.core.BufferedTextMessage;
import io.undertow.websockets.core.CloseMessage;
import io.undertow.websockets.core.WebSocketCallback;
import io.undertow.websockets.core.WebSocketChannel;
import io.undertow.websockets.core.WebSocketMessages;
import io.undertow.websockets.core.WebSockets;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.xnio.IoUtils;
import org.xnio.Pooled;

import java.io.IOException;
import java.net.http.WebSocket;
import java.nio.ByteBuffer;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.function.Supplier;
import java.util.concurrent.TimeUnit;

/**
 * Undertow receive listener for the upstream (client-to-proxy) that forwards
 * messages to the downstream (proxy-to-backend) via JDK HttpClient WebSocket.
 */
public class UpstreamReceiveListener extends AbstractReceiveListener {
    private static final Logger LOG = LoggerFactory.getLogger(UpstreamReceiveListener.class);

    // TODO: Implement routing multiple clients to a single downstream channel (i.e. multiple clients using 1 service).
    //  See here for more details: https://github.com/networknt/light-websocket-4j/issues/9
    //  Possible double hashmap solution using session id:
    //   - hashmap A captures session id to service id relation
    //   - hashmap B captures service id to downstream channel relation
    private final String pairId;
    private final WebSocket downstreamChannel;
    private final int maxMessageSize;
    private final int sendTimeoutMs;

    public UpstreamReceiveListener(String pairId, WebSocket downstreamChannel) {
        this(pairId, downstreamChannel, WebSocketRouterConfig.DEFAULT_MAX_MESSAGE_SIZE);
    }

    public UpstreamReceiveListener(String pairId, WebSocket downstreamChannel, int maxMessageSize) {
        this(pairId, downstreamChannel, maxMessageSize, WebSocketRouterConfig.DEFAULT_SEND_TIMEOUT_MS);
    }

    public UpstreamReceiveListener(String pairId, WebSocket downstreamChannel, int maxMessageSize, int sendTimeoutMs) {
        this.maxMessageSize = maxMessageSize;
        this.sendTimeoutMs = sendTimeoutMs;
        this.pairId = pairId;
        this.downstreamChannel = downstreamChannel;
    }

    @Override
    protected long getMaxTextBufferSize() {
        long undertowLimit = super.getMaxTextBufferSize();
        return undertowLimit > 0 ? Math.min(undertowLimit, maxMessageSize) : maxMessageSize;
    }

    @Override
    protected long getMaxBinaryBufferSize() {
        long undertowLimit = super.getMaxBinaryBufferSize();
        return undertowLimit > 0 ? Math.min(undertowLimit, maxMessageSize) : maxMessageSize;
    }

    static CompletionStage<?> closeBackendForOversize(WebSocket downstream) {
        // java.net.http.WebSocket.sendClose disallows 1009.
        return downstream.sendClose(CloseMessage.MSG_VIOLATES_POLICY, "Message too big")
                .whenComplete((socket, failure) -> downstream.abort());
    }

    @Override
    protected void onFullTextMessage(final WebSocketChannel channel, final BufferedTextMessage message) {
        if(downstreamChannel.isOutputClosed()) {
            LOG.warn("Downstream is closed. Cannot forward text message for {}", pairId);
            return;
        }

        String data = message.getData();
        LOG.trace("Forwarding text from upstream to downstream for {}", pairId);
        forward(channel, () -> downstreamChannel.sendText(data, true));
    }

    @Override
    protected void onFullBinaryMessage(final WebSocketChannel channel, final BufferedBinaryMessage message) throws IOException {
        // Coalesce pooled buffers into a single owned ByteBuffer before freeing the pool.
        // sendBinary is asynchronous and may read the buffers after this method returns,
        // so we must not free the pooled buffers until the copy is made.
        Pooled<ByteBuffer[]> pooled = message.getData();
        ByteBuffer copy;
        try {
            if (downstreamChannel.isOutputClosed()) {
                LOG.warn("Downstream is closed. Cannot forward binary message for {}", pairId);
                return;
            }
            ByteBuffer[] buffers = pooled.getResource();
            long totalBytes = 0L;
            for (ByteBuffer buf : buffers) {
                totalBytes += buf.remaining();
            }
            if (totalBytes > Integer.MAX_VALUE) {
                throw new IOException("WebSocket binary message too large: " + totalBytes + " bytes");
            }
            copy = ByteBuffer.allocate((int) totalBytes);
            for (ByteBuffer buf : buffers) {
                copy.put(buf);
            }
            copy.flip();
        } finally {
            pooled.free();
        }

        LOG.trace("Forwarding binary from upstream to downstream for {}", pairId);
        forward(channel, () -> downstreamChannel.sendBinary(copy, true));
    }

    private void forward(WebSocketChannel channel, Supplier<CompletableFuture<WebSocket>> send) {
        channel.suspendReceives();
        CompletableFuture<WebSocket> pending;
        try {
            pending = send.get();
        } catch (RuntimeException failure) {
            onSendFailure(channel, failure);
            return;
        }
        pending.orTimeout(sendTimeoutMs, TimeUnit.MILLISECONDS).whenComplete((socket, failure) -> {
            if (failure != null) {
                onSendFailure(channel, failure);
            } else if (channel.isOpen()) {
                channel.resumeReceives();
            }
        });
    }

    private void onSendFailure(WebSocketChannel channel, Throwable failure) {
        if (downstreamChannel.isOutputClosed() || downstreamChannel.isInputClosed()) {
            LOG.debug("Backend closed during client message send for {}", pairId);
        } else {
            LOG.error("Failed to forward client message to backend for {}", pairId, failure);
        }
        try {
            if (channel.isCloseFrameSent()) {
                IoUtils.safeClose(channel);
            } else if (channel.isOpen()) {
                WebSockets.sendClose(CloseMessage.UNEXPECTED_ERROR, "Backend send failed", channel,
                        new WebSocketCallback<>() {
                            @Override
                            public void complete(WebSocketChannel socket, Void context) {
                                IoUtils.safeClose(socket);
                            }

                            @Override
                            public void onError(WebSocketChannel socket, Void context, Throwable error) {
                                IoUtils.safeClose(socket);
                            }
                        });
            }
        } finally {
            downstreamChannel.abort();
        }
    }

    @Override
    protected void onCloseMessage(CloseMessage cm, WebSocketChannel channel) {
        if(downstreamChannel.isOutputClosed()) {
            return;
        }

        if(!cm.getReason().isEmpty()) {
            LOG.trace("Upstream closed {}. Code: {}. Reason: {}", pairId, cm.getCode(), cm.getReason());
        } else {
            LOG.trace("Upstream closed {}. Code: {}. No reason given", pairId, cm.getCode());
        }
        LOG.trace("Closing downstream for {} due to upstream close", pairId);
        downstreamChannel.sendClose(cm.getCode(), cm.getReason());
    }

    @Override
    protected void onError(final WebSocketChannel channel, final Throwable error) {
        if (channel.getCloseCode() == CloseMessage.MSG_TOO_BIG && error instanceof IOException
                && (WebSocketMessages.MESSAGES.messageToBig(getMaxTextBufferSize()).equals(error.getMessage())
                || WebSocketMessages.MESSAGES.messageToBig(getMaxBinaryBufferSize()).equals(error.getMessage()))) {
            LOG.warn("Client-to-backend message rejected for {} (configured limit {} bytes): {}",
                    pairId, maxMessageSize, error.getMessage());
            // Undertow queued its own 1009 frame without exposing a send callback.
            // Allow time for it to flush, then close even if the peer never replies.
            channel.suspendReceives();
            channel.getIoThread().executeAfter(() -> IoUtils.safeClose(channel), 1, TimeUnit.SECONDS);
            closeBackendForOversize(downstreamChannel);
            return;
        }
        LOG.error("Upstream error for {}", pairId, error);
        IoUtils.safeClose(channel);

        if(!downstreamChannel.isOutputClosed()) {
            LOG.trace("Closing downstream for {} due to upstream error", pairId);
            downstreamChannel.sendClose(CloseMessage.UNEXPECTED_ERROR, "Upstream encountered error");
        }
    }
}
