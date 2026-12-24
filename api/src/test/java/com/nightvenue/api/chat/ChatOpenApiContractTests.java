package com.nightvenue.api.chat;

import com.nightvenue.api.TestcontainersConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.core.io.ClassPathResource;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.yaml.snakeyaml.Yaml;

import java.io.InputStream;
import java.lang.reflect.RecordComponent;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
@ActiveProfiles("test")
@Testcontainers
class ChatOpenApiContractTests {

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping handlerMapping;

    @Autowired
    private MockMvc mvc;

    @SuppressWarnings("unchecked")
    private Map<String, Object> loadSpec() throws Exception {
        try (InputStream in = new ClassPathResource("static/openapi.yaml").getInputStream()) {
            return new Yaml().load(in);
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> chatPostOperation(Map<String, Object> spec) {
        Map<String, Object> paths = (Map<String, Object>) spec.get("paths");
        Map<String, Object> chatPath = (Map<String, Object>) paths.get("/chat");
        return (Map<String, Object>) chatPath.get("post");
    }

    @Test
    void routeDeclaredInSpec() throws Exception {
        boolean appHasRoute = handlerMapping.getHandlerMethods().keySet().stream()
                .anyMatch(info -> info.getPatternValues().contains("/api/v1/chat")
                        && info.getMethodsCondition().getMethods().contains(RequestMethod.POST));
        assertTrue(appHasRoute, "Application must register POST /api/v1/chat");

        Map<String, Object> spec = loadSpec();
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> servers = (List<Map<String, Object>>) spec.get("servers");
        String basePath = servers != null && !servers.isEmpty() ? String.valueOf(servers.get(0).get("url")) : "";
        assertEquals("/api/v1", basePath, "OpenAPI server base path must be /api/v1");
        assertTrue(chatPostOperation(spec) != null, "OpenAPI spec must declare POST /chat");
    }

    @Test
    void statusCodesDeclaredInSpec() throws Exception {
        Set<String> expected = Set.of("200", "400", "401", "404", "422", "429", "503");
        @SuppressWarnings("unchecked")
        Map<String, Object> responses = (Map<String, Object>) chatPostOperation(loadSpec()).get("responses");
        Set<String> actual = responses.keySet().stream().map(String::valueOf).collect(Collectors.toSet());

        Set<String> missing = new LinkedHashSet<>(expected);
        missing.removeAll(actual);
        Set<String> extra = new LinkedHashSet<>(actual);
        extra.removeAll(expected);

        assertEquals(expected, actual, "Status code mismatch; missing=" + missing + ", extra=" + extra);
    }

    @Test
    void requestSchemaNamesMatchRecordComponents() throws Exception {
        Map<String, Object> spec = loadSpec();
        @SuppressWarnings("unchecked")
        Map<String, Object> components = (Map<String, Object>) spec.get("components");
        @SuppressWarnings("unchecked")
        Map<String, Object> schemas = (Map<String, Object>) components.get("schemas");
        @SuppressWarnings("unchecked")
        Map<String, Object> chatRequestSchema = (Map<String, Object>) schemas.get("ChatRequest");
        @SuppressWarnings("unchecked")
        Map<String, Object> properties = (Map<String, Object>) chatRequestSchema.get("properties");
        Set<String> componentNames = Arrays.stream(ChatRequest.class.getRecordComponents())
                .map(RecordComponent::getName)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        assertEquals(componentNames, new LinkedHashSet<>(properties.keySet()),
                "ChatRequest property names must match record component names");
        Set<String> expectedRequired = new LinkedHashSet<>(componentNames);
        expectedRequired.remove("lastIntent");
        assertEquals(expectedRequired, new LinkedHashSet<>((List<String>) chatRequestSchema.get("required")),
                "ChatRequest required names must keep venueId and message required (only lastIntent is optional)");
    }

    @Test
    void responseSchemaMatchesRecordComponents() throws Exception {
        Map<String, Object> spec = loadSpec();
        @SuppressWarnings("unchecked")
        Map<String, Object> components = (Map<String, Object>) spec.get("components");
        @SuppressWarnings("unchecked")
        Map<String, Object> schemas = (Map<String, Object>) components.get("schemas");

        @SuppressWarnings("unchecked")
        Map<String, Object> chatResponseSchema = (Map<String, Object>) schemas.get("ChatResponse");
        @SuppressWarnings("unchecked")
        Map<String, Object> responseProperties = (Map<String, Object>) chatResponseSchema.get("properties");
        Set<String> responseComponentNames = Arrays.stream(ChatResponse.class.getRecordComponents())
                .map(RecordComponent::getName)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        assertEquals(responseComponentNames, new LinkedHashSet<>(responseProperties.keySet()),
                "ChatResponse property names must match record component names");
        @SuppressWarnings("unchecked")
        List<String> responseRequired = (List<String>) chatResponseSchema.get("required");
        assertTrue(responseRequired.contains("quickReplies"),
                "ChatResponse must require quickReplies");
        @SuppressWarnings("unchecked")
        Map<String, Object> quickRepliesProperty = (Map<String, Object>) responseProperties.get("quickReplies");
        assertEquals("array", quickRepliesProperty.get("type"));
        assertEquals(3, quickRepliesProperty.get("maxItems"));
        @SuppressWarnings("unchecked")
        Map<String, Object> quickRepliesItems = (Map<String, Object>) quickRepliesProperty.get("items");
        assertEquals("#/components/schemas/QuickReply", quickRepliesItems.get("$ref"));

        @SuppressWarnings("unchecked")
        Map<String, Object> quickReplySchema = (Map<String, Object>) schemas.get("QuickReply");
        @SuppressWarnings("unchecked")
        Map<String, Object> quickReplyProperties = (Map<String, Object>) quickReplySchema.get("properties");
        Set<String> quickReplyComponentNames = Arrays.stream(QuickReply.class.getRecordComponents())
                .map(RecordComponent::getName)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        assertEquals(quickReplyComponentNames, new LinkedHashSet<>(quickReplyProperties.keySet()),
                "QuickReply property names must match record component names");
        assertEquals(quickReplyComponentNames,
                new LinkedHashSet<>((List<String>) quickReplySchema.get("required")),
                "QuickReply required names must match record component names");
        @SuppressWarnings("unchecked")
        Map<String, Object> labelProperty = (Map<String, Object>) quickReplyProperties.get("label");
        assertEquals(80, labelProperty.get("maxLength"));
        @SuppressWarnings("unchecked")
        Map<String, Object> messageProperty = (Map<String, Object>) quickReplyProperties.get("message");
        assertEquals(500, messageProperty.get("maxLength"));
    }

    @Test
    void requiredFieldsRejectedByEndpoint() throws Exception {
        Map<String, Object> spec = loadSpec();
        @SuppressWarnings("unchecked")
        Map<String, Object> components = (Map<String, Object>) spec.get("components");
        @SuppressWarnings("unchecked")
        Map<String, Object> schemas = (Map<String, Object>) components.get("schemas");
        @SuppressWarnings("unchecked")
        Map<String, Object> chatRequestSchema = (Map<String, Object>) schemas.get("ChatRequest");
        @SuppressWarnings("unchecked")
        List<String> required = (List<String>) chatRequestSchema.get("required");
        @SuppressWarnings("unchecked")
        Map<String, Object> responses = (Map<String, Object>) chatPostOperation(spec).get("responses");

        Map<String, String> requests = Map.of(
                "venueId", "{\"message\":\"hi\"}",
                "message", "{\"venueId\":1}"
        );
        for (String field : required) {
            int status = mvc.perform(post("/api/v1/chat")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(requests.get(field)))
                    .andReturn().getResponse().getStatus();
            assertEquals(422, status, "Missing " + field + " must match validationAndNotFoundCases");
            assertTrue(responses.containsKey(String.valueOf(status)),
                    "POST /chat must declare status " + status);
        }
    }
}
