package cn.drcomo.crosscommand.proxy;

import cn.drcomo.crosscommand.proxy.config.ProxyConfig;
import cn.drcomo.crosscommand.proxy.dispatch.Aggregator;
import cn.drcomo.crosscommand.proxy.dispatch.AggregationState;
import cn.drcomo.crosscommand.proxy.format.ResultFormatter;
import cn.drcomo.crosscommand.proxy.lang.LangManager;
import cn.drcomo.crosscommand.proxy.protocol.*;
import cn.drcomo.crosscommand.proxy.resolve.TargetResolver;
import cn.drcomo.crosscommand.proxy.transport.BridgeSession;
import cn.drcomo.crosscommand.proxy.transport.ConnectionRegistry;
import cn.drcomo.crosscommand.proxy.transport.ProxyWebSocketServer;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.proxy.server.RegisteredServer;
import com.velocitypowered.api.proxy.server.ServerInfo;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.java_websocket.client.WebSocketClient;
import org.java_websocket.handshake.ServerHandshake;
import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;
import org.slf4j.helpers.NOPLogger;

import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * exec_request / exec_response link integration test.
 * <p>
 * Test scenarios:
 * 1. Bridge authenticates successfully (hello)
 * 2. Bridge sends exec_request (target = self)
 * 3. Proxy dispatches exec message to the target Bridge
 * 4. Bridge sends result back
 * 5. Proxy aggregates and sends exec_response back to requesting Bridge
 * </p>
 */
public class ExecRequestIntegrationTest {

    private static final int PORT = 13365;
    private static final String TOKEN = "TEST_TOKEN_LONG_ENOUGH_FOR_TEST";
    private static final Gson GSON = new Gson();
    private static final String TEST_SERVER = "test-server";

    private ProxyWebSocketServer server;
    private TestBridgeClient bridgeClient;
    private ProxyConfig config;
    private TestConnectionRegistry registry;
    private Aggregator aggregator;

    @Before
    public void setUp() throws Exception {
        Path mockPath = Paths.get("target/test-config");

        // Mock config
        config = new ProxyConfig(mockPath, NOPLogger.NOP_LOGGER) {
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

            @Override
            public int getDispatchTimeoutMs() {
                return 5000;
            }
        };

        // Registry with session tracking
        registry = new TestConnectionRegistry();

        // Mock LangManager
        LangManager mockLang = new LangManager(mockPath, NOPLogger.NOP_LOGGER) {
        };

        // Mock ResultFormatter
        ResultFormatter mockFormatter = new ResultFormatter(config, mockLang) {
        };

        // Create ProxyServer mock that returns registered servers
        ProxyServer proxyServer = createMockProxyServer();

        // Create real Aggregator (not mocked)
        aggregator = new Aggregator(proxyServer, mockFormatter, NOPLogger.NOP_LOGGER);
        aggregator.setRegistry(registry);

        // Create TargetResolver mock that knows about test-server
        TargetResolver targetResolver = new TargetResolver(proxyServer, config, registry);

        // Start server
        server = new ProxyWebSocketServer(config, registry, aggregator, NOPLogger.NOP_LOGGER);
        server.setTargetResolver(targetResolver);
        server.start();

        Thread.sleep(1000);
    }

    @After
    public void tearDown() throws Exception {
        if (bridgeClient != null) {
            try {
                bridgeClient.closeBlocking();
            } catch (Exception e) {
                // ignore
            }
        }
        if (aggregator != null) {
            aggregator.shutdown();
        }
        if (server != null) {
            server.stop(1000);
        }
    }

    /**
     * Complete link test: exec_request -> exec -> result -> exec_response
     */
    @Test
    public void testExecRequestToExecResponseFullChain() throws Exception {
        // Step 1: Connect and authenticate Bridge
        CountDownLatch authLatch = new CountDownLatch(1);
        CountDownLatch execLatch = new CountDownLatch(1);
        CountDownLatch responseLatch = new CountDownLatch(1);

        AtomicReference<String> receivedExecRequestId = new AtomicReference<>();
        AtomicReference<String> receivedExecServerName = new AtomicReference<>();
        AtomicReference<List<String>> receivedExecCommands = new AtomicReference<>();
        AtomicReference<ExecResponseMessage> receivedExecResponse = new AtomicReference<>();

        bridgeClient = new TestBridgeClient(new URI("ws://127.0.0.1:" + PORT)) {
            @Override
            public void onMessage(String message) {
                JsonObject json = GSON.fromJson(message, JsonObject.class);
                String type = json.get("type").getAsString();

                switch (type) {
                    case "hello_ack":
                        HelloAckMessage ack = GSON.fromJson(message, HelloAckMessage.class);
                        if (ack.isOk()) {
                            authLatch.countDown();
                        }
                        break;

                    case "exec":
                        // Proxy dispatched exec to this Bridge
                        ExecMessage exec = GSON.fromJson(message, ExecMessage.class);
                        receivedExecRequestId.set(exec.getRequestId());
                        receivedExecServerName.set(exec.getServerName());
                        receivedExecCommands.set(exec.getCommands());
                        execLatch.countDown();

                        // Immediately send result back
                        ResultMessage result = ResultMessage.success(
                                exec.getRequestId(),
                                exec.getServerName(),
                                Arrays.asList("Command executed successfully")
                        );
                        send(GSON.toJson(result));
                        break;

                    case "exec_response":
                        // Aggregated response received
                        ExecResponseMessage response = GSON.fromJson(message, ExecResponseMessage.class);
                        receivedExecResponse.set(response);
                        responseLatch.countDown();
                        break;
                }
            }
        };

        bridgeClient.connectBlocking();

        // Send hello message
        JsonObject hello = new JsonObject();
        hello.addProperty("type", "hello");
        hello.addProperty("protocolVersion", 1);
        hello.addProperty("token", TOKEN);
        hello.addProperty("serverName", TEST_SERVER);
        hello.addProperty("bridgeVersion", "1.0.0");
        bridgeClient.send(hello.toString());

        Assert.assertTrue("Authentication should succeed", authLatch.await(5, TimeUnit.SECONDS));

        // Step 2: Send exec_request
        String requestId = "TEST-REQ-001";
        JsonObject execRequest = new JsonObject();
        execRequest.addProperty("type", "exec_request");
        execRequest.addProperty("protocolVersion", 1);
        execRequest.addProperty("requestId", requestId);
        execRequest.addProperty("issuerId", "test-player-uuid");
        execRequest.addProperty("issuerName", "TestPlayer");
        execRequest.addProperty("targetExpr", "server:" + TEST_SERVER);
        JsonArray commands = new JsonArray();
        commands.add("say Hello World");
        execRequest.add("commands", commands);

        bridgeClient.send(execRequest.toString());

        // Step 3: Wait for exec message (Proxy -> Bridge)
        Assert.assertTrue("Should receive exec message", execLatch.await(5, TimeUnit.SECONDS));
        Assert.assertEquals("exec requestId should match", requestId, receivedExecRequestId.get());
        Assert.assertEquals("exec serverName should match", TEST_SERVER, receivedExecServerName.get());
        Assert.assertEquals("exec commands count should match", 1, receivedExecCommands.get().size());
        Assert.assertEquals("exec command should match", "say Hello World", receivedExecCommands.get().get(0));

        // Step 4: Wait for exec_response (Proxy -> Bridge, after aggregation)
        Assert.assertTrue("Should receive exec_response", responseLatch.await(10, TimeUnit.SECONDS));

        ExecResponseMessage response = receivedExecResponse.get();
        Assert.assertNotNull("exec_response should not be null", response);
        Assert.assertEquals("exec_response requestId should match", requestId, response.getRequestId());
        Assert.assertTrue("exec_response should be ok", response.isOk());
        Assert.assertEquals("exec_response should have 1 result", 1, response.getResults().size());

        ExecResponseMessage.ResultItem resultItem = response.getResults().get(0);
        Assert.assertEquals("result serverName should match", TEST_SERVER, resultItem.getServerName());
        Assert.assertTrue("result should be ok", resultItem.isOk());
    }

    /**
     * Test exec_request before authentication.
     */
    @Test
    public void testExecRequestBeforeAuth() throws Exception {
        CountDownLatch errorLatch = new CountDownLatch(1);
        AtomicReference<String> errorCode = new AtomicReference<>();

        bridgeClient = new TestBridgeClient(new URI("ws://127.0.0.1:" + PORT)) {
            @Override
            public void onMessage(String message) {
                JsonObject json = GSON.fromJson(message, JsonObject.class);
                String type = json.get("type").getAsString();

                if ("error".equals(type)) {
                    errorCode.set(json.get("errorCode").getAsString());
                    errorLatch.countDown();
                }
            }
        };

        bridgeClient.connectBlocking();

        // Send exec_request without authentication
        JsonObject execRequest = new JsonObject();
        execRequest.addProperty("type", "exec_request");
        execRequest.addProperty("protocolVersion", 1);
        execRequest.addProperty("requestId", "TEST-REQ-002");
        execRequest.addProperty("issuerId", "test-player-uuid");
        execRequest.addProperty("issuerName", "TestPlayer");
        execRequest.addProperty("targetExpr", "server:" + TEST_SERVER);
        JsonArray commands = new JsonArray();
        commands.add("say Hello");
        execRequest.add("commands", commands);

        bridgeClient.send(execRequest.toString());

        Assert.assertTrue("Should receive error", errorLatch.await(5, TimeUnit.SECONDS));
        Assert.assertEquals("Error code should be AUTH_REQUIRED", "AUTH_REQUIRED", errorCode.get());
    }

    /**
     * Test exec_request with invalid target.
     */
    @Test
    public void testExecRequestInvalidTarget() throws Exception {
        CountDownLatch authLatch = new CountDownLatch(1);
        CountDownLatch errorLatch = new CountDownLatch(1);
        AtomicReference<String> errorCode = new AtomicReference<>();

        bridgeClient = new TestBridgeClient(new URI("ws://127.0.0.1:" + PORT)) {
            @Override
            public void onMessage(String message) {
                JsonObject json = GSON.fromJson(message, JsonObject.class);
                String type = json.get("type").getAsString();

                if ("hello_ack".equals(type)) {
                    HelloAckMessage ack = GSON.fromJson(message, HelloAckMessage.class);
                    if (ack.isOk()) {
                        authLatch.countDown();
                    }
                } else if ("exec_response".equals(type)) {
                    ExecResponseMessage resp = GSON.fromJson(message, ExecResponseMessage.class);
                    if (!resp.isOk()) {
                        errorCode.set(resp.getErrorCode());
                        errorLatch.countDown();
                    }
                }
            }
        };

        bridgeClient.connectBlocking();

        // Authenticate
        JsonObject hello = new JsonObject();
        hello.addProperty("type", "hello");
        hello.addProperty("protocolVersion", 1);
        hello.addProperty("token", TOKEN);
        hello.addProperty("serverName", TEST_SERVER);
        hello.addProperty("bridgeVersion", "1.0.0");
        bridgeClient.send(hello.toString());

        Assert.assertTrue("Authentication should succeed", authLatch.await(5, TimeUnit.SECONDS));

        // Send exec_request with invalid target
        JsonObject execRequest = new JsonObject();
        execRequest.addProperty("type", "exec_request");
        execRequest.addProperty("protocolVersion", 1);
        execRequest.addProperty("requestId", "TEST-REQ-003");
        execRequest.addProperty("issuerId", "test-player-uuid");
        execRequest.addProperty("issuerName", "TestPlayer");
        execRequest.addProperty("targetExpr", "server:nonexistent-server");
        JsonArray commands = new JsonArray();
        commands.add("say Hello");
        execRequest.add("commands", commands);

        bridgeClient.send(execRequest.toString());

        Assert.assertTrue("Should receive error response", errorLatch.await(5, TimeUnit.SECONDS));
        Assert.assertEquals("Error code should be TARGET_ERROR", "TARGET_ERROR", errorCode.get());
    }

    /**
     * Test exec_request with missing fields.
     */
    @Test
    public void testExecRequestMissingFields() throws Exception {
        CountDownLatch authLatch = new CountDownLatch(1);
        CountDownLatch errorLatch = new CountDownLatch(1);
        AtomicReference<String> errorCode = new AtomicReference<>();

        bridgeClient = new TestBridgeClient(new URI("ws://127.0.0.1:" + PORT)) {
            @Override
            public void onMessage(String message) {
                JsonObject json = GSON.fromJson(message, JsonObject.class);
                String type = json.get("type").getAsString();

                if ("hello_ack".equals(type)) {
                    HelloAckMessage ack = GSON.fromJson(message, HelloAckMessage.class);
                    if (ack.isOk()) {
                        authLatch.countDown();
                    }
                } else if ("exec_response".equals(type)) {
                    ExecResponseMessage resp = GSON.fromJson(message, ExecResponseMessage.class);
                    if (!resp.isOk()) {
                        errorCode.set(resp.getErrorCode());
                        errorLatch.countDown();
                    }
                }
            }
        };

        bridgeClient.connectBlocking();

        // Authenticate
        JsonObject hello = new JsonObject();
        hello.addProperty("type", "hello");
        hello.addProperty("protocolVersion", 1);
        hello.addProperty("token", TOKEN);
        hello.addProperty("serverName", TEST_SERVER);
        hello.addProperty("bridgeVersion", "1.0.0");
        bridgeClient.send(hello.toString());

        Assert.assertTrue("Authentication should succeed", authLatch.await(5, TimeUnit.SECONDS));

        // Send exec_request without commands
        JsonObject execRequest = new JsonObject();
        execRequest.addProperty("type", "exec_request");
        execRequest.addProperty("protocolVersion", 1);
        execRequest.addProperty("requestId", "TEST-REQ-004");
        execRequest.addProperty("issuerId", "test-player-uuid");
        execRequest.addProperty("issuerName", "TestPlayer");
        execRequest.addProperty("targetExpr", "server:" + TEST_SERVER);
        // Missing commands field

        bridgeClient.send(execRequest.toString());

        Assert.assertTrue("Should receive error response", errorLatch.await(5, TimeUnit.SECONDS));
        Assert.assertEquals("Error code should be BAD_REQUEST", "BAD_REQUEST", errorCode.get());
    }

    /**
     * Create a mock ProxyServer that returns registered servers.
     */
    private ProxyServer createMockProxyServer() {
        return (ProxyServer) java.lang.reflect.Proxy.newProxyInstance(
                ExecRequestIntegrationTest.class.getClassLoader(),
                new Class[]{ProxyServer.class},
                (proxy, method, args) -> {
                    if ("getServer".equals(method.getName()) && args != null && args.length == 1) {
                        String serverName = (String) args[0];
                        if (TEST_SERVER.equals(serverName)) {
                            return Optional.of(createMockRegisteredServer(serverName));
                        }
                        return Optional.empty();
                    }
                    if ("getConsoleCommandSource".equals(method.getName())) {
                        return null;
                    }
                    if ("getPlayer".equals(method.getName())) {
                        return Optional.empty();
                    }
                    return null;
                }
        );
    }

    /**
     * Create a mock RegisteredServer.
     */
    private RegisteredServer createMockRegisteredServer(String name) {
        return (RegisteredServer) java.lang.reflect.Proxy.newProxyInstance(
                ExecRequestIntegrationTest.class.getClassLoader(),
                new Class[]{RegisteredServer.class},
                (proxy, method, args) -> {
                    if ("getServerInfo".equals(method.getName())) {
                        return new ServerInfo(name, new InetSocketAddress("127.0.0.1", 25565));
                    }
                    return null;
                }
        );
    }

    /**
     * Test ConnectionRegistry that tracks sessions properly.
     */
    private static class TestConnectionRegistry extends ConnectionRegistry {
        private final Map<String, BridgeSession> sessionsByServerName = new ConcurrentHashMap<>();
        private final Map<String, BridgeSession> sessionsById = new ConcurrentHashMap<>();

        public TestConnectionRegistry() {
            super(NOPLogger.NOP_LOGGER);
        }

        @Override
        public void register(BridgeSession session) {
            sessionsById.put(session.getSessionId(), session);
        }

        @Override
        public void unregister(BridgeSession session) {
            sessionsById.remove(session.getSessionId());
            String serverName = session.getServerName();
            if (serverName != null) {
                sessionsByServerName.remove(serverName);
            }
        }

        @Override
        public void markReady(BridgeSession session, String serverName) {
            session.setServerName(serverName);
            session.setState(BridgeSession.State.READY);
            sessionsByServerName.put(serverName, session);
        }

        @Override
        public BridgeSession getByServerName(String serverName) {
            BridgeSession session = sessionsByServerName.get(serverName);
            if (session != null && session.isReady()) {
                return session;
            }
            return null;
        }

        @Override
        public boolean isReady(String serverName) {
            BridgeSession session = sessionsByServerName.get(serverName);
            return session != null && session.isReady();
        }

        @Override
        public Set<String> getReadyServerNames() {
            Set<String> result = new HashSet<>();
            for (Map.Entry<String, BridgeSession> entry : sessionsByServerName.entrySet()) {
                if (entry.getValue().isReady()) {
                    result.add(entry.getKey());
                }
            }
            return result;
        }
    }

    /**
     * Test WebSocket client simulating Bridge.
     */
    private static class TestBridgeClient extends WebSocketClient {
        public TestBridgeClient(URI serverUri) {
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
