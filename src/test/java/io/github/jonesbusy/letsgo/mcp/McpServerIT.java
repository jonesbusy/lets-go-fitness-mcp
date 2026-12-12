package io.github.jonesbusy.letsgo.mcp;

import static org.assertj.core.api.Assertions.assertThat;

import io.quarkiverse.mcp.server.test.McpAssured;
import io.quarkiverse.mcp.server.test.McpAssured.McpStdioTestClient;
import io.vertx.core.json.JsonObject;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class McpServerIT {

    private static LocalSite site;

    @BeforeAll
    static void start() throws Exception {
        site = new LocalSite();
    }

    @AfterAll
    static void stop() {
        site.close();
    }

    @Test
    void exposesReadOnlyTools() {
        String runner = System.getProperty("runner.jar", "target/lets-go-fitness-mcp-runner.jar");
        assertThat(Path.of(runner)).exists();
        try (McpStdioTestClient client = McpAssured.newStdioClient()
                .setCommand("java", "-jar", runner)
                .setEnvironment(Map.of("LETSGO_BASE_URL", site.url(), "LC_ALL", "C"))
                .build()
                .connect()) {
            client.when()
                    .toolsList(page -> {
                        assertThat(page.tools().stream().map(t -> t.name()).toList())
                                .containsExactlyInAnyOrderElementsOf(
                                        List.of("list_clubs", "list_courses", "find_course"));
                        page.tools()
                                .forEach(t -> assertThat(t.annotations().get().readOnlyHint())
                                        .isTrue());
                    })
                    .toolsCall("list_courses", Map.of("club", "nyon"), r -> {
                        assertThat(r.isError()).isFalse();
                        assertThat(r.structuredContent().toString()).contains("\"count\":47");
                    })
                    .toolsCall("list_courses", Map.of("club", "lausanne"), r -> {
                        assertThat(r.isError()).isTrue();
                        assertThat(r.content().get(0).asText().text()).contains("ambiguous");
                    })
                    .toolsCall("list_courses", Map.of("club", "nyon", "day", "1999-01-01"), r -> {
                        assertThat(r.isError()).isTrue();
                    })
                    .toolsCall("find_course", Map.of("club", "preverenges", "course", "CONDITIONING"), r -> {
                        assertThat(r.isError()).isFalse();
                        assertThat(r.structuredContent().toString()).contains("\"slug\":\"morges\"");
                    })
                    .toolsCall("list_clubs", Map.of("query", "preverenges"), r -> {
                        assertThat(r.isError()).isFalse();
                        assertThat(r.structuredContent().toString()).contains("\"count\":1");
                    })
                    // Accents must survive even when the JVM runs in a POSIX locale (LC_ALL=C above).
                    .toolsCall("list_clubs", Map.of("query", "Préverenges"), r -> {
                        assertThat(r.structuredContent().toString()).contains("Préverenges");
                    })
                    .thenAssertResults();
        }
    }

    @Test
    void servesTheSkillOverTheSkillsExtension() throws Exception {
        String runner = System.getProperty("runner.jar", "target/lets-go-fitness-mcp-runner.jar");
        byte[] skill = SkillsExtension.class
                .getResourceAsStream("/skills/lets-go-fitness/SKILL.md")
                .readAllBytes();
        String digest = "sha256:"
                + java.util.HexFormat.of()
                        .formatHex(java.security.MessageDigest.getInstance("SHA-256")
                                .digest(skill));
        try (McpStdioTestClient client = McpAssured.newStdioClient()
                .setCommand("java", "-jar", runner)
                .setEnvironment(Map.of("LETSGO_BASE_URL", site.url()))
                .build()
                .connect()) {
            client.when()
                    .message(client.newRequest("skills/list").put("params", new JsonObject()))
                    .withAssert(response -> {
                        JsonObject result = response.getJsonObject("result");
                        assertThat(result.getString("resultType")).isEqualTo("complete");
                        assertThat(result.getString("cacheScope")).isEqualTo("public");
                        JsonObject entry = result.getJsonArray("skills").getJsonObject(0);
                        assertThat(entry.getString("uri")).isEqualTo("skill://lets-go-fitness/SKILL.md");
                        assertThat(entry.getJsonObject("frontmatter").getString("name"))
                                .isEqualTo("lets-go-fitness");
                        JsonObject file = entry.getJsonArray("resources").getJsonObject(0);
                        assertThat(file.getString("digest")).isEqualTo(digest);
                        assertThat(file.getLong("size")).isEqualTo(skill.length);
                    })
                    .send()
                    .message(client.newRequest("skills/get")
                            .put("params", new JsonObject().put("uri", "skill://nope/SKILL.md")))
                    .withErrorAssert(error -> assertThat(error.code()).isEqualTo(-32602))
                    .send()
                    .resourcesRead(
                            "skill://lets-go-fitness/SKILL.md",
                            r -> assertThat(r.contents().get(0).asText().text())
                                    .isEqualTo(new String(skill, java.nio.charset.StandardCharsets.UTF_8)))
                    .thenAssertResults();
        }
    }
}
