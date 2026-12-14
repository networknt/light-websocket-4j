package com.networknt.websocket.router;

import io.undertow.websockets.core.CloseMessage;
import io.undertow.websockets.core.WebSocketCallback;
import io.undertow.websockets.core.WebSocketChannel;
import io.undertow.websockets.core.WebSockets;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.xnio.IoUtils;

import java.io.ByteArrayOutputStream;
import java.net.http.WebSocket;
import java.nio.ByteBuffer;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;

/**
 * JDK WebSocket.Listener for the downstream (backend-to-proxy) that forwards
 * messages to the upstream (proxy-to-client) via Undertow WebSocketChannel.
 */
public class DownstreamReceiveListener implements WebSocket.Listener {
    private static final Logger LOG = LoggerFactory.getLogger(DownstreamReceiveListener.class);

    // TODO: Implement routing one downstream channel to multiple clients (i.e. 1 service responding to multiple clients)
    //  See here for more details: https://github.com/networknt/light-websocket-4j/issues/9
    //  Possible hashmap solution using session id:
    //   - hashmap captures session id to upstream channel relation
    private final String pairId;
    private final WebSocketChannel upstreamChannel;
    private static final int RETAINED_CAPACITY = 64 * 1024;

    private final int maxMessageSize;
    private StringBuilder textBuffer;
    private BinaryBuffer binaryBuffer;
    private long textBytes;

    private static final class BinaryBuffer extends ByteArrayOutputStream {
        int capacity() {
            return buf.length;
        }
    }

    public DownstreamReceiveListener(String pairId, WebSocketChannel upstreamChannel) {
        this(pairId, upstreamChannel, WebSocketRouterConfig.DEFAULT_MAX_MESSAGE_SIZE);
    }

    public DownstreamReceiveListener(String pairId, WebSocketChannel upstreamChannel, int maxMessageSize) {
        this.maxMessageSize = maxMessageSize;
        this.pairId = pairId;
        this.upstreamChannel = upstreamChannel;
    }

    @Override
    public void onOpen(WebSocket webSocket) {
        LOG.trace("Downstream connection established for {}", pairId);
        webSocket.request(1);
    }

    @Override
    public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
        textBytes += utf8Bytes(data);
        if (textBytes > maxMessageSize) {
            return rejectMessage(webSocket);
        }

        String message;
        if (last && (textBuffer == null || textBuffer.isEmpty())) {
            message = data.toString();
        } else {
            if (textBuffer == null) {
                textBuffer = new StringBuilder();
            }
            textBuffer.append(data);
            if (!last) {
                webSocket.request(1);
                return CompletableFuture.completedFuture(null);
            }
            message = textBuffer.toString();
            if (textBuffer.capacity() > RETAINED_CAPACITY / Character.BYTES) {
                textBuffer = null;
            } else {
                textBuffer.setLength(0);
            }
        }
        textBytes = 0;

        if(!upstreamChannel.isOpen()) {
            LOG.warn("Upstream is closed. Cannot forward text message for {}", pairId);
            return CompletableFuture.completedFuture(null);
        }

        LOG.trace("Forwarding text from downstream to upstream for {}", pairId);
        CompletableFuture<Void> future = new CompletableFuture<>();
        WebSockets.sendText(message, upstreamChannel, new WebSocketCallback<>() {
            @Override
            public void complete(WebSocketChannel channel, Void context) {
                webSocket.request(1);
                future.complete(null);
            }

            @Override
            public void onError(WebSocketChannel channel, Void context, Throwable throwable) {
                LOG.error("Failed to forward text message to upstream for {}", pairId, throwable);
                webSocket.request(1);
                future.complete(null);
            }
        });
        return future;
    }

    @Override
    public CompletionStage<?> onBinary(WebSocket webSocket, ByteBuffer data, boolean last) {
        int buffered = binaryBuffer == null ? 0 : binaryBuffer.size();
        if (data.remaining() > maxMessageSize - buffered) {
            return rejectMessage(webSocket);
        }

        byte[] bytes = new byte[data.remaining()];
        data.get(bytes);
        if (!last || buffered != 0) {
            if (binaryBuffer == null) {
                binaryBuffer = new BinaryBuffer();
            }
            binaryBuffer.writeBytes(bytes);
            if (!last) {
                webSocket.request(1);
                return CompletableFuture.completedFuture(null);
            }
            bytes = binaryBuffer.toByteArray();
            if (binaryBuffer.capacity() > RETAINED_CAPACITY) {
                binaryBuffer = null;
            } else {
                binaryBuffer.reset();
            }
        }

        if(!upstreamChannel.isOpen()) {
            LOG.warn("Upstream is closed. Cannot forward binary message for {}", pairId);
            return CompletableFuture.completedFuture(null);
        }

        LOG.trace("Forwarding binary from downstream to upstream for {}", pairId);
        CompletableFuture<Void> future = new CompletableFuture<>();
        WebSockets.sendBinary(ByteBuffer.wrap(bytes), upstreamChannel, new WebSocketCallback<>() {
            @Override
            public void complete(WebSocketChannel channel, Void context) {
                webSocket.request(1);
                future.complete(null);
            }

            @Override
            public void onError(WebSocketChannel channel, Void context, Throwable throwable) {
                LOG.error("Failed to forward binary message to upstream for {}", pairId, throwable);
                webSocket.request(1);
                future.complete(null);
            }
        });
        return future;
    }

    private long utf8Bytes(CharSequence data) {
        // A surrogate pair can straddle callbacks. Account for the extra byte
        // when its low surrogate arrives.
        char previous = textBuffer == null || textBuffer.isEmpty()
                ? 0 : textBuffer.charAt(textBuffer.length() - 1);
        long bytes = 0;
        for (int i = 0; i < data.length(); i++) {
            char current = data.charAt(i);
            if (current < 0x80 || (Character.isHighSurrogate(previous) && Character.isLowSurrogate(current))) {
                bytes++;
            } else {
                bytes += current < 0x800 ? 2 : 3;
            }
            previous = current;
        }
        return bytes;
    }

    private CompletionStage<?> rejectMessage(WebSocket webSocket) {
        LOG.warn("Backend-to-client message exceeded the {} byte limit for {}", maxMessageSize, pairId);
        textBuffer = null;
        binaryBuffer = null;
        textBytes = 0;
        if (upstreamChannel.isOpen()) {
            upstreamChannel.suspendReceives();
            WebSockets.sendClose(CloseMessage.MSG_TOO_BIG, "Message too big", upstreamChannel,
                    new WebSocketCallback<>() {
                        @Override
                        public void complete(WebSocketChannel channel, Void context) {
                            IoUtils.safeClose(channel);
                        }

                        @Override
                        public void onError(WebSocketChannel channel, Void context, Throwable error) {
                            IoUtils.safeClose(channel);
                        }
                    });
        }
        return UpstreamReceiveListener.closeBackendForOversize(webSocket);
    }

    @Override
    public CompletionStage<?> onClose(WebSocket webSocket, int statusCode, String reason) {
        if(!upstreamChannel.isOpen()) {
            return CompletableFuture.completedFuture(null);
        }

        if(!reason.isEmpty()) {
            LOG.trace("Downstream closed {}. Code: {}. Reason: {}", pairId, statusCode, reason);
        } else {
            LOG.trace("Downstream closed {}. Code: {}. No reason given", pairId, statusCode);
        }
        LOG.trace("Closing upstream for {} due to downstream close", pairId);
        WebSockets.sendClose(statusCode, reason, upstreamChannel, null);
        return CompletableFuture.completedFuture(null);
    }

    @Override
    public void onError(WebSocket webSocket, Throwable error) {
        LOG.error("Downstream error for {}", pairId, error);

        if (upstreamChannel.isOpen() && !upstreamChannel.isCloseFrameSent()) {
            LOG.trace("Closing upstream for {} due to downstream error", pairId);
            WebSockets.sendClose(CloseMessage.UNEXPECTED_ERROR, "Downstream encountered error", upstreamChannel, null);
        }
    }
}
