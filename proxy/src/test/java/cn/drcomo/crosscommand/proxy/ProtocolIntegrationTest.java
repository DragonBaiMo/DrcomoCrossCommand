package cn.drcomo.crosscommand.proxy;

import cn.drcomo.crosscommand.proxy.config.ProxyConfig;
import cn.drcomo.crosscommand.proxy.dispatch.Aggregator;
import cn.drcomo.crosscommand.proxy.protocol.*;
import cn.drcomo.crosscommand.proxy.resolve.TargetResolver;
import cn.drcomo.crosscommand.proxy.transport.BridgeSession;
import cn.drcomo.crosscommand.proxy.transport.ConnectionRegistry;
import cn.drcomo.crosscommand.proxy.transport.ProxyWebSocketServer;
import cn.drcomo.crosscommand.proxy.format.ResultFormatter;
import cn.drcomo.crosscommand.proxy.lang.LangManager;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.proxy.server.RegisteredServer;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.java_websocket.client.WebSocketClient;
import org.java_websocket.handshake.ServerHandshake;
import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;
import org.slf4j.Logger;
import org.slf4j.helpers.NOPLogger;

import java.net.URI;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

public class ProtocolIntegrationTest {

    private static final int PORT = 13363;
    private static final String TOKEN = "TEST_TOKEN";
    private static final Gson GSON = new Gson();

    private ProxyWebSocketServer server;
    private TestClient client;

    @Before
    public void setUp() throws Exception {
        // Mock Config
        Path mockPath = Paths.get("target/test-config");
        ProxyConfig config = new ProxyConfig(mockPath, NOPLogger.NOP_LOGGER) {
            @Override
            public int getListenPort() {
                return PORT;
            }
            @Override
            public String getListenHost() {
                return "127.0.0.1";
            }
            @Override
            public String getToken() {
                return TOKEN;
            }
        };

        // Mock Registry
        ConnectionRegistry registry = new ConnectionRegistry(NOPLogger.NOP_LOGGER) {
            @Override
            public void register(BridgeSession session) {
                // No-op for test
            }
            @Override
            public void unregister(BridgeSession session) {
                // No-op for test
            }
            @Override
            public void markReady(BridgeSession session, String serverName) {
                // No-op for test
            }
            @Override
            public BridgeSession getByServerName(String serverName) {
                return null;
            }
        };

        // Mock Aggregator
        // ResultFormatter is a concrete class, so we can't use Proxy.newProxyInstance directly if it's not an interface.
        // But since we can just pass null for constructor args if we are careful.
        // Or we can mock ResultFormatter by subclassing it if it's not final. ResultFormatter is not final.

        // Mock LangManager first as it is needed for ResultFormatter
        LangManager mockLang = new LangManager(mockPath, NOPLogger.NOP_LOGGER) {
             // Override methods if necessary to avoid IO
        };

        ResultFormatter mockFormatter = new ResultFormatter(config, mockLang) {
            // Override methods to do nothing
        };

        Aggregator aggregator = new Aggregator(
                (ProxyServer) java.lang.reflect.Proxy.newProxyInstance(
                        ProtocolIntegrationTest.class.getClassLoader(),
                        new Class[]{ProxyServer.class},
                        (proxy, method, args) -> null),
                mockFormatter,
                NOPLogger.NOP_LOGGER
        ) {
            @Override
            public void onResult(ResultMessage result) {
                // No-op
            }
        };

        // Start Server
        server = new ProxyWebSocketServer(config, registry, aggregator, NOPLogger.NOP_LOGGER);
        server.start();

        // Wait for server to start
        Thread.sleep(1000);
    }

    @After
    public void tearDown() throws Exception {
        if (client != null) {
            client.closeBlocking();
        }
        if (server != null) {
            server.stop(1000);
        }
    }

    @Test
    public void testHandshakeSuccess() throws Exception {
        CountDownLatch latch = new CountDownLatch(1);
        final boolean[] success = {false};

        client = new TestClient(new URI("ws://127.0.0.1:" + PORT)) {
            @Override
            public void onMessage(String message) {
                JsonObject json = GSON.fromJson(message, JsonObject.class);
                String type = json.get("type").getAsString();

                if ("hello_ack".equals(type)) {
                    HelloAckMessage ack = GSON.fromJson(message, HelloAckMessage.class);
                    if (ack.isOk() && "READY".equals(ack.getMessage())) {
                        success[0] = true;
                        latch.countDown();
                    }
                }
            }
        };

        client.connectBlocking();

        // Send Hello Message (Mimicking BridgeWebSocketClient)
        JsonObject hello = new JsonObject();
        hello.addProperty("type", "hello");
        hello.addProperty("protocolVersion", 1);
        hello.addProperty("token", TOKEN);
        hello.addProperty("serverName", "test-server");
        hello.addProperty("bridgeVersion", "1.0.0");

        client.send(hello.toString());

        Assert.assertTrue("Handshake should complete within timeout", latch.await(5, TimeUnit.SECONDS));
        Assert.assertTrue("Handshake should be successful", success[0]);
    }

    @Test
    public void testAuthFailure() throws Exception {
        CountDownLatch latch = new CountDownLatch(1);
        final boolean[] failedCorrectly = {false};

        client = new TestClient(new URI("ws://127.0.0.1:" + PORT)) {
            @Override
            public void onMessage(String message) {
                JsonObject json = GSON.fromJson(message, JsonObject.class);
                String type = json.get("type").getAsString();

                if ("hello_ack".equals(type)) {
                    HelloAckMessage ack = GSON.fromJson(message, HelloAckMessage.class);
                    if (!ack.isOk() && "AUTH_FAILED".equals(ack.getErrorCode())) {
                        failedCorrectly[0] = true;
                        latch.countDown();
                    }
                }
            }
        };

        client.connectBlocking();

        // Send Hello Message with WRONG TOKEN
        JsonObject hello = new JsonObject();
        hello.addProperty("type", "hello");
        hello.addProperty("protocolVersion", 1);
        hello.addProperty("token", "WRONG_TOKEN");
        hello.addProperty("serverName", "test-server");
        hello.addProperty("bridgeVersion", "1.0.0");

        client.send(hello.toString());

        Assert.assertTrue("Should receive error response", latch.await(5, TimeUnit.SECONDS));
        Assert.assertTrue("Should fail with AUTH_FAILED", failedCorrectly[0]);
    }

    // Simple WebSocket Client for testing
    private static class TestClient extends WebSocketClient {
        public TestClient(URI serverUri) {
            super(serverUri);
        }

        @Override
        public void onOpen(ServerHandshake handshakedata) {}

        @Override
        public void onMessage(String message) {}

        @Override
        public void onClose(int code, String reason, boolean remote) {}

        @Override
        public void onError(Exception ex) {}
    }
}
