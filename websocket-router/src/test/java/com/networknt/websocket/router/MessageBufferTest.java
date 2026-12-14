package com.networknt.websocket.router;

import io.undertow.Undertow;
import io.undertow.Handlers;
import io.undertow.websockets.core.WebSocketChannel;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.nio.ByteBuffer;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class MessageBufferTest {
    private static final int LARGE_SIZE = 70_000;

    @Test
    void forwardsMixedMessagesAndReleasesLargeFragmentBuffers() throws Exception {
        try (var pair = new Pair(2 * LARGE_SIZE)) {
            var receiver = pair.receiver;
            receiver.onText(pair.backend, "hello", true).toCompletableFuture().get(5, TimeUnit.SECONDS);
            assertEquals("hello", pair.next());
            receiver.onBinary(pair.backend, ByteBuffer.wrap(new byte[]{1, 2}), true)
                    .toCompletableFuture().get(5, TimeUnit.SECONDS);
            assertArrayEquals(new byte[]{1, 2}, (byte[]) pair.next());
            assertNull(buffer(receiver, "textBuffer"));
            assertNull(buffer(receiver, "binaryBuffer"));

            receiver.onText(pair.backend, "small", false);
            receiver.onText(pair.backend, " message", true).toCompletableFuture().get(5, TimeUnit.SECONDS);
            assertEquals("small message", pair.next());
            assertTrue(((StringBuilder) buffer(receiver, "textBuffer")).isEmpty());

            var largeText = "x".repeat(LARGE_SIZE);
            receiver.onText(pair.backend, largeText, false);
            receiver.onText(pair.backend, "z", true).toCompletableFuture().get(5, TimeUnit.SECONDS);
            assertEquals(largeText + "z", pair.next());
            assertNull(buffer(receiver, "textBuffer"));

            receiver.onBinary(pair.backend, ByteBuffer.wrap(new byte[]{3}), false);
            receiver.onBinary(pair.backend, ByteBuffer.wrap(new byte[]{4}), true)
                    .toCompletableFuture().get(5, TimeUnit.SECONDS);
            assertArrayEquals(new byte[]{3, 4}, (byte[]) pair.next());
            assertEquals(0, ((java.io.ByteArrayOutputStream) buffer(receiver, "binaryBuffer")).size());

            receiver.onBinary(pair.backend, ByteBuffer.wrap(new byte[LARGE_SIZE]), false);
            receiver.onBinary(pair.backend, ByteBuffer.wrap(new byte[]{5}), true)
                    .toCompletableFuture().get(5, TimeUnit.SECONDS);
            byte[] expected = new byte[LARGE_SIZE + 1];
            expected[LARGE_SIZE] = 5;
            assertArrayEquals(expected, (byte[]) pair.next());
            assertNull(buffer(receiver, "binaryBuffer"));
        }
    }

    @Test
    void rejectsOversizedDownstreamTextByUtf8ByteCount() throws Exception {
        try (var pair = new Pair(4)) {
            pair.receiver.onText(pair.backend, "éé", true).toCompletableFuture().get(5, TimeUnit.SECONDS);
            assertEquals("éé", pair.next());
            pair.receiver.onText(pair.backend, "éé", false);
            pair.receiver.onText(pair.backend, "é", true).toCompletableFuture().get(5, TimeUnit.SECONDS);
            pair.assertOversizeClose();
            assertNull(buffer(pair.receiver, "textBuffer"));
        }
    }

    @Test
    void rejectsOversizedDownstreamBinary() throws Exception {
        try (var pair = new Pair(4)) {
            pair.receiver.onBinary(pair.backend, ByteBuffer.wrap(new byte[5]), true)
                    .toCompletableFuture().get(5, TimeUnit.SECONDS);
            pair.assertOversizeClose();
        }
    }

    @Test
    void rejectsOversizedUpstreamText() throws Exception {
        try (var pair = new Pair(4)) {
            pair.client.sendText("éé", false).get(5, TimeUnit.SECONDS);
            pair.client.sendText("é", true).get(5, TimeUnit.SECONDS);
            pair.assertOversizeClose();
        }
    }

    @Test
    void rejectsOversizedUpstreamBinary() throws Exception {
        try (var pair = new Pair(4)) {
            pair.client.sendBinary(ByteBuffer.wrap(new byte[5]), true).get(5, TimeUnit.SECONDS);
            pair.assertOversizeClose();
        }
    }

    @Test
    void waitsForEachBackendSendBeforeForwardingTheNextMessage() throws Exception {
        try (var pair = new Pair(100)) {
            for (int i = 0; i < 12; i++) {
                if (i % 2 == 0) {
                    pair.client.sendText("message-" + i, true).get(5, TimeUnit.SECONDS);
                } else {
                    pair.client.sendBinary(ByteBuffer.wrap(new byte[]{(byte) i}), true).get(5, TimeUnit.SECONDS);
                }
            }
            for (int i = 0; i < 12; i++) {
                var send = pair.backendSends.poll(5, TimeUnit.SECONDS);
                assertNotNull(send);
                if (i % 2 == 0) {
                    assertEquals("message-" + i, send.message());
                } else {
                    assertArrayEquals(new byte[]{(byte) i}, (byte[]) send.message());
                }
                if (i == 0) {
                    assertNull(pair.backendSends.poll(200, TimeUnit.MILLISECONDS),
                            "No second send may start while the first is pending");
                }
                send.result().complete(pair.backend);
            }
            pair.client.sendClose(1000, "done").get(5, TimeUnit.SECONDS);
            assertEquals(1000, pair.backendClose.get(5, TimeUnit.SECONDS));
        }
    }

    @Test
    void abortsBackendAndClosesClientWhenSendFails() throws Exception {
        try (var pair = new Pair(100)) {
            pair.client.sendText("message", true).get(5, TimeUnit.SECONDS);
            var send = pair.backendSends.poll(5, TimeUnit.SECONDS);
            assertNotNull(send);
            send.result().completeExceptionally(new java.io.IOException("test backend send failure"));
            assertEquals(1011, pair.next());
            pair.backendAborted.get(5, TimeUnit.SECONDS);
            pair.frontendClosed.get(5, TimeUnit.SECONDS);
        }
    }

    @Test
    void closesClientWhenBackendClosesDuringPendingSend() throws Exception {
        for (boolean sendFails : new boolean[]{false, true}) {
            try (var pair = new Pair(100)) {
                pair.client.sendText("pending", true).get(5, TimeUnit.SECONDS);
                var send = pair.backendSends.poll(5, TimeUnit.SECONDS);
                assertNotNull(send);
                pair.backendInputClosed = true;
                pair.receiver.onClose(pair.backend, 1000, "done");
                assertEquals(1000, pair.next());

                if (sendFails) {
                    send.result().completeExceptionally(new java.io.IOException("backend closed"));
                    pair.backendAborted.get(5, TimeUnit.SECONDS);
                } else {
                    send.result().complete(pair.backend);
                }
                pair.frontendClosed.get(5, TimeUnit.SECONDS);
            }
        }
    }

    @Test
    void timesOutStalledBackendSendAndClosesPair() throws Exception {
        try (var pair = new Pair(100, 250)) {
            pair.client.sendBinary(ByteBuffer.wrap(new byte[]{1}), true).get(5, TimeUnit.SECONDS);
            var send = pair.backendSends.poll(5, TimeUnit.SECONDS);
            assertNotNull(send);
            var failure = assertThrows(java.util.concurrent.ExecutionException.class,
                    () -> send.result().get(5, TimeUnit.SECONDS));
            assertInstanceOf(java.util.concurrent.TimeoutException.class, failure.getCause());
            assertEquals(1011, pair.next());
            pair.backendAborted.get(5, TimeUnit.SECONDS);
            pair.frontendClosed.get(5, TimeUnit.SECONDS);
        }
    }

    private record BackendSend(Object message, CompletableFuture<WebSocket> result) {}

    private static Object buffer(DownstreamReceiveListener receiver, String fieldName) throws Exception {
        var field = DownstreamReceiveListener.class.getDeclaredField(fieldName);
        field.setAccessible(true);
        return field.get(receiver);
    }

    private static final class Pair implements AutoCloseable {
        private final LinkedBlockingQueue<Object> received = new LinkedBlockingQueue<>();
        private final CompletableFuture<Void> frontendClosed = new CompletableFuture<>();
        private final LinkedBlockingQueue<BackendSend> backendSends = new LinkedBlockingQueue<>();
        private final CompletableFuture<Integer> backendClose = new CompletableFuture<>();
        private final CompletableFuture<Void> backendAborted = new CompletableFuture<>();
        private final HttpClient httpClient = HttpClient.newHttpClient();
        private final Undertow server;
        private final WebSocket client;
        private final WebSocket backend;
        private final DownstreamReceiveListener receiver;

        private volatile boolean backendInputClosed;

        Pair(int maxMessageSize) throws Exception {
            this(maxMessageSize, WebSocketRouterConfig.DEFAULT_SEND_TIMEOUT_MS);
        }

        Pair(int maxMessageSize, int sendTimeoutMs) throws Exception {
            backend = (WebSocket) Proxy.newProxyInstance(WebSocket.class.getClassLoader(),
                    new Class<?>[]{WebSocket.class}, (socket, method, args) -> switch (method.getName()) {
                        case "request" -> null;
                        case "isOutputClosed" -> backendClose.isDone();
                        case "isInputClosed" -> backendInputClosed;
                        case "sendText", "sendBinary" -> {
                            Object message = args[0];
                            if (message instanceof ByteBuffer buffer) {
                                byte[] bytes = new byte[buffer.remaining()];
                                buffer.duplicate().get(bytes);
                                message = bytes;
                            }
                            var result = new CompletableFuture<WebSocket>();
                            backendSends.add(new BackendSend(message, result));
                            yield result;
                        }
                        case "sendClose" -> {
                            backendClose.complete((Integer) args[0]);
                            yield CompletableFuture.completedFuture(socket);
                        }
                        case "abort" -> {
                            backendAborted.complete(null);
                            yield null;
                        }
                        default -> throw new AssertionError("Unexpected backend operation " + method.getName());
                    });
            var frontend = new CompletableFuture<WebSocketChannel>();
            server = Undertow.builder().addHttpListener(0, "127.0.0.1")
                    .setHandler(Handlers.websocket((exchange, channel) -> {
                        channel.addCloseTask(closed -> frontendClosed.complete(null));
                        channel.getReceiveSetter().set(new UpstreamReceiveListener("test", backend, maxMessageSize, sendTimeoutMs));
                        channel.resumeReceives();
                        frontend.complete(channel);
                    })).build();
            server.start();
            try {
                int port = ((InetSocketAddress) server.getListenerInfo().getFirst().getAddress()).getPort();
                client = httpClient.newWebSocketBuilder()
                        .buildAsync(URI.create("ws://127.0.0.1:" + port), new WebSocket.Listener() {
                            private final StringBuilder text = new StringBuilder();
                            private final java.io.ByteArrayOutputStream binary = new java.io.ByteArrayOutputStream();

                            @Override
                            public java.util.concurrent.CompletionStage<?> onText(WebSocket socket, CharSequence data, boolean last) {
                                text.append(data);
                                if (last) {
                                    received.add(text.toString());
                                    text.setLength(0);
                                }
                                socket.request(1);
                                return null;
                            }

                            @Override
                            public java.util.concurrent.CompletionStage<?> onBinary(WebSocket socket, ByteBuffer data, boolean last) {
                                byte[] bytes = new byte[data.remaining()];
                                data.get(bytes);
                                binary.writeBytes(bytes);
                                if (last) {
                                    received.add(binary.toByteArray());
                                    binary.reset();
                                }
                                socket.request(1);
                                return null;
                            }

                            @Override
                            public java.util.concurrent.CompletionStage<?> onClose(WebSocket socket, int code, String reason) {
                                received.add(code);
                                return null;
                            }
                        }).get(5, TimeUnit.SECONDS);
                receiver = new DownstreamReceiveListener("test", frontend.get(5, TimeUnit.SECONDS), maxMessageSize);
            } catch (Exception failure) {
                server.stop();
                httpClient.close();
                throw failure;
            }
        }

        Object next() throws InterruptedException {
            return received.poll(5, TimeUnit.SECONDS);
        }

        void assertOversizeClose() throws Exception {
            assertEquals(1009, next());
            assertEquals(1008, backendClose.get(5, TimeUnit.SECONDS));
            backendAborted.get(5, TimeUnit.SECONDS);
            frontendClosed.get(5, TimeUnit.SECONDS);
        }

        @Override
        public void close() {
            client.abort();
            server.stop();
            httpClient.close();
        }
    }
}
