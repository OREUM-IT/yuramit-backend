package com.oreumit.yuramit.global.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.oreumit.yuramit.TestcontainersConfiguration;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class SwaggerConfigTest {

  @Autowired private MockMvc mockMvc;
  @Autowired private ObjectMapper objectMapper;

  @Test
  @DisplayName("API 문서의 스키마 참조는 모두 components에 있다")
  void everySchemaReferenceResolves() throws Exception {
    JsonNode doc = apiDocs();
    JsonNode schemas = doc.get("components").get("schemas");
    Set<String> refs = new TreeSet<>();
    collectRefs(doc, refs);

    assertThat(refs).contains("#/components/schemas/RemovedPlace");
    assertThat(refs)
        .allSatisfy(
            ref ->
                assertThat(schemas.has(ref.substring(ref.lastIndexOf('/') + 1))).as(ref).isTrue());
  }

  @Test
  @DisplayName("일정 API 문서는 410 PLACE_REMOVED 응답을 적는다")
  void documentsPlaceRemoved() throws Exception {
    JsonNode gone =
        apiDocs().get("paths").get("/api/v1/itinerary").get("post").get("responses").get("410");

    assertThat(gone).isNotNull();
    assertThat(gone.get("content").get("application/json").get("examples").has("PLACE_REMOVED"))
        .isTrue();
  }

  private JsonNode apiDocs() throws Exception {
    String body =
        mockMvc
            .perform(get("/v3/api-docs"))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString(StandardCharsets.UTF_8);
    return objectMapper.readTree(body);
  }

  private void collectRefs(JsonNode node, Set<String> refs) {
    if (node.isObject() && node.has("$ref")) {
      refs.add(node.get("$ref").asString());
    }
    for (JsonNode child : node) {
      collectRefs(child, refs);
    }
  }
}
