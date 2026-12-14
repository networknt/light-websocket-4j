package com.networknt.websocket.router;

import com.networknt.cluster.DiscoverableHost;
import com.networknt.config.Config;
import com.networknt.config.schema.BooleanField;
import com.networknt.config.schema.ConfigSchema;
import com.networknt.config.schema.IntegerField;
import com.networknt.config.schema.MapField;
import com.networknt.config.schema.OutputFormat;
import com.networknt.config.schema.StringField;
import com.networknt.server.ModuleRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.core.JacksonException;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Config class for websocket router.
 *
 */
@ConfigSchema(
        configKey = "websocket-router",
        configName = "websocket-router",
        configDescription = "Light websocket router configuration",
        outputFormats = {OutputFormat.JSON_SCHEMA, OutputFormat.YAML, OutputFormat.CLOUD}
)
public class WebSocketRouterConfig {
    private static final Logger logger = LoggerFactory.getLogger(WebSocketRouterConfig.class);
    public static final String CONFIG_NAME = "websocket-router";
    public static final String DEFAULT_PROTOCOL = "defaultProtocol";
    public static final String DEFAULT_ENV_TAG = "defaultEnvTag";
    public static final String IDLE_TIMEOUT_MS = "idleTimeoutMs";
    public static final int DEFAULT_IDLE_TIMEOUT_MS = 3600000;
    public static final String MAX_MESSAGE_SIZE = "maxMessageSize";
    public static final int DEFAULT_MAX_MESSAGE_SIZE = 16 * 1024 * 1024;
    public static final String SEND_TIMEOUT_MS = "sendTimeoutMs";
    public static final int DEFAULT_SEND_TIMEOUT_MS = 30_000;
    private static final String PATH_PREFIX_SERVICE = "pathPrefixService";

    @BooleanField(
            configFieldName = "enabled",
            externalizedKeyName = "enabled",
            description = "Enable WebSocket Router Handler",
            defaultValue = "true"
    )
    boolean enabled;

    @StringField(
            configFieldName = DEFAULT_PROTOCOL,
            externalizedKeyName = DEFAULT_PROTOCOL,
            description = "Default downstream protocol when not specified in the request. It can be http or https.",
            defaultValue = "http"
    )
    String defaultProtocol;

    @StringField(
            configFieldName = DEFAULT_ENV_TAG,
            externalizedKeyName = DEFAULT_ENV_TAG,
            description = "Default downstream envTag when not specified in the request. Like dev/sit/stg/prd etc."
    )
    String defaultEnvTag;

    @IntegerField(
            configFieldName = IDLE_TIMEOUT_MS,
            externalizedKeyName = IDLE_TIMEOUT_MS,
            description = "Idle timeout in milliseconds for WebSocket connections.",
            defaultValue = "3600000",
            min = 1
    )
    int idleTimeoutMs = DEFAULT_IDLE_TIMEOUT_MS;

    @IntegerField(
            configFieldName = MAX_MESSAGE_SIZE,
            externalizedKeyName = MAX_MESSAGE_SIZE,
            description = "Maximum WebSocket message size in bytes in either direction.",
            defaultValue = "16777216",
            min = 1
    )
    int maxMessageSize = DEFAULT_MAX_MESSAGE_SIZE;

    @IntegerField(
            configFieldName = SEND_TIMEOUT_MS,
            externalizedKeyName = SEND_TIMEOUT_MS,
            description = "Timeout in milliseconds for sending a message to the backend.",
            defaultValue = "30000",
            min = 1
    )
    int sendTimeoutMs = DEFAULT_SEND_TIMEOUT_MS;

    @MapField(
            configFieldName = PATH_PREFIX_SERVICE,
            externalizedKeyName = PATH_PREFIX_SERVICE,
            description = "Map of path prefix to downstream host attributes for routing when service_id header is missing.",
            valueType = DiscoverableHost.class
    )
    Map<String, DiscoverableHost> pathPrefixService;

        private final Map<String, Object> mappedConfig;
    private static volatile WebSocketRouterConfig instance;

    private WebSocketRouterConfig() {
        this(CONFIG_NAME);
    }

    private WebSocketRouterConfig(String configName) {
        mappedConfig = Config.getInstance().getJsonMapConfig(configName);
        setConfigData();
    }

    public static WebSocketRouterConfig load() {
        return load(CONFIG_NAME);
    }

    public static WebSocketRouterConfig load(String configName) {
        if (!CONFIG_NAME.equals(configName)) {
            return new WebSocketRouterConfig(configName);
        }
        WebSocketRouterConfig config = instance;
        if (config == null || config.getMappedConfig() != Config.getInstance().getJsonMapConfig(configName)) {
            synchronized (WebSocketRouterConfig.class) {
                config = instance;
                if (config == null || config.getMappedConfig() != Config.getInstance().getJsonMapConfig(configName)) {
                    config = new WebSocketRouterConfig(configName);
                    instance = config;
                    // Register the module with the new config
                    ModuleRegistry.registerModule(configName, WebSocketRouterConfig.class.getName(), Config.getNoneDecryptedInstance().getJsonMapConfig(configName), null);
                }
            }
        }
        return config;
    }

    public Map<String, Object> getMappedConfig() {
        return mappedConfig;
    }

    public Map<String, DiscoverableHost> getPathPrefixService() {
        return pathPrefixService;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public String getDefaultProtocol() {
        return defaultProtocol;
    }

    public String getDefaultEnvTag() {
        return defaultEnvTag;
    }

    public int getIdleTimeoutMs() {
        return idleTimeoutMs;
    }

    public int getMaxMessageSize() {
        return maxMessageSize;
    }

    public int getSendTimeoutMs() {
        return sendTimeoutMs;
    }

    private void setConfigData() {
        if (mappedConfig != null) {
            Object object = mappedConfig.get("enabled");
            if(object != null) enabled = Config.loadBooleanValue("enabled", object);
            object = mappedConfig.get(DEFAULT_PROTOCOL);
            if(object != null) defaultProtocol = (String)object;
            object = mappedConfig.get(DEFAULT_ENV_TAG);
            if(object != null) defaultEnvTag = (String)object;
            object = mappedConfig.get(IDLE_TIMEOUT_MS);
            if(object != null) idleTimeoutMs = Config.loadIntegerValue(IDLE_TIMEOUT_MS, object);
            object = mappedConfig.get(MAX_MESSAGE_SIZE);
            if (object != null) {
                maxMessageSize = Config.loadIntegerValue(MAX_MESSAGE_SIZE, object);
                if (maxMessageSize < 1) {
                    throw new IllegalArgumentException("maxMessageSize must be positive");
                }
            }
            object = mappedConfig.get(SEND_TIMEOUT_MS);
            if (object != null) {
                sendTimeoutMs = Config.loadIntegerValue(SEND_TIMEOUT_MS, object);
                if (sendTimeoutMs < 1) {
                    throw new IllegalArgumentException("sendTimeoutMs must be positive");
                }
            }
        }
        setPathPrefixService();
    }

    public void setPathPrefixService() {
        pathPrefixService = new HashMap<>();
        if (mappedConfig != null && mappedConfig.get(PATH_PREFIX_SERVICE) != null) {
            if (mappedConfig.get(PATH_PREFIX_SERVICE) instanceof Map) {
                pathPrefixService = normalizePathPrefixService((Map<?, ?>) mappedConfig.get(PATH_PREFIX_SERVICE));
            } else if (mappedConfig.get(PATH_PREFIX_SERVICE) instanceof String) {
                String s = (String)mappedConfig.get(PATH_PREFIX_SERVICE);
                s = s.trim();
                if(logger.isTraceEnabled()) logger.trace("s = {}", s);
                if(s.startsWith("{")) {
                    // json map
                    try {
                        Map<?, ?> parsed = Config.getInstance().getMapper().readValue(s, Map.class);
                        pathPrefixService = normalizePathPrefixService(parsed);
                    } catch (JacksonException e) {
                        logger.error("Unable to read configuration:", e);
                    }
                } else {
                    Map<String, DiscoverableHost> map = new LinkedHashMap<>();
                    for(String keyValue : s.split(" *& *")) {
                        String[] pairs = keyValue.split(" *= *", 2);
                        if (pairs.length != 2) {
                            logger.error("Invalid pathPrefixService key/value segment: {}", keyValue);
                            continue;
                        }
                        map.put(pairs[0], new DiscoverableHost(defaultProtocol, pairs[1], defaultEnvTag));
                    }
                    pathPrefixService = map;
                }
            } else {
                logger.error("pathPrefixService is the wrong type. Only JSON map or YAML map is supported.");
            }
        }
    }

    private Map<String, DiscoverableHost> normalizePathPrefixService(Map<?, ?> configuredMap) {
        Map<String, DiscoverableHost> normalized = new LinkedHashMap<>();
        for (Map.Entry<?, ?> entry : configuredMap.entrySet()) {
            if (entry.getKey() == null) {
                continue;
            }
            DiscoverableHost host = toDiscoverableHost(entry.getValue());
            if (host != null) {
                normalized.put(entry.getKey().toString(), host);
            }
        }
        return normalized;
    }

    private DiscoverableHost toDiscoverableHost(Object rawValue) {
        if (rawValue == null) {
            return null;
        }
        if (rawValue instanceof DiscoverableHost) {
            return (DiscoverableHost) rawValue;
        }
        if (rawValue instanceof String) {
            return new DiscoverableHost(defaultProtocol, (String) rawValue, defaultEnvTag);
        }
        if (rawValue instanceof Map<?, ?>) {
            Map<?, ?> hostMap = (Map<?, ?>) rawValue;
            String serviceId = Objects.toString(hostMap.get("serviceId"), null);
            if(serviceId != null && serviceId.isBlank()) serviceId = null;
            if (serviceId == null) {
                logger.error("Each pathPrefixService entry must define serviceId. entry={}", hostMap);
                return null;
            }
            String protocol = firstNonBlank(hostMap.get("protocol"), defaultProtocol);
            String envTag = firstNonBlank(hostMap.get("envTag"), defaultEnvTag);
            return new DiscoverableHost(protocol, serviceId, envTag);
        }
        logger.error("Unsupported pathPrefixService value type: {}", rawValue.getClass().getName());
        return null;
    }

    private String firstNonBlank(Object... values) {
        for (Object value : values) {
            if (value == null) {
                continue;
            }
            String s = Objects.toString(value, null);
            if (s != null && !s.isBlank()) {
                return s;
            }
        }
        return null;
    }
}
