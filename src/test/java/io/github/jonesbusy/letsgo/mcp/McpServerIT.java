package io.github.jonesbusy.letsgo.mcp;

import static org.assertj.core.api.Assertions.assertThat;

import io.quarkiverse.mcp.server.test.McpAssured;
import io.quarkiverse.mcp.server.test.McpAssured.McpStdioTestClient;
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
                                .containsExactlyInAnyOrderElementsOf(List.of("list_clubs", "list_courses"));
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
}
