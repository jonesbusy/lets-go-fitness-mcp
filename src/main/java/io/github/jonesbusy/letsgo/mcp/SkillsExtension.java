package io.github.jonesbusy.letsgo.mcp;

import io.quarkiverse.mcp.server.JsonRpcErrorCodes;
import io.quarkiverse.mcp.server.McpException;
import io.quarkiverse.mcp.server.McpExtension;
import io.quarkiverse.mcp.server.McpExtensionMethod;
import io.quarkiverse.mcp.server.Resource;
import io.quarkiverse.mcp.server.TextResourceContents;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Serves the bundled {@code lets-go-fitness} skill through the MCP Skills extension
 * ({@code io.modelcontextprotocol/skills}, SEP-2640): {@code skills/list}, {@code skills/get}, and the
 * {@code skill://} resource read with {@code resources/read}.
 */
@McpExtension(id = "io.modelcontextprotocol/skills")
public class SkillsExtension {

    static final String NAME = "lets-go-fitness";
    static final String URI = "skill://" + NAME + "/SKILL.md";
    private static final long TTL_MS = 3_600_000;

    private static final byte[] BYTES = load("/skills/" + NAME + "/SKILL.md");
    static final String TEXT = new String(BYTES, StandardCharsets.UTF_8);
    private static final Skill SKILL =
            new Skill(URI, frontmatter(TEXT), List.of(new SkillResource(URI, "sha256:" + sha256(BYTES), BYTES.length)));

    public record SkillResource(String uri, String digest, long size) {}

    public record Skill(String uri, Map<String, String> frontmatter, List<SkillResource> resources) {}

    public record ListSkillsResult(String resultType, List<Skill> skills, long ttlMs, String cacheScope) {}

    public record GetSkillResult(String resultType, Skill skill, long ttlMs, String cacheScope) {}

    @McpExtensionMethod("skills/list")
    public ListSkillsResult list() {
        return new ListSkillsResult("complete", List.of(SKILL), TTL_MS, "public");
    }

    @McpExtensionMethod("skills/get")
    public GetSkillResult get(String uri) {
        if (!URI.equals(uri)) {
            throw new McpException("Unknown skill: " + uri, JsonRpcErrorCodes.INVALID_PARAMS);
        }
        return new GetSkillResult("complete", SKILL, TTL_MS, "public");
    }

    @Resource(
            uri = URI,
            name = NAME,
            mimeType = "text/markdown",
            description = "Skill: plan a group class at a Lets Go Fitness club with this server's tools")
    TextResourceContents skillFile() {
        return new TextResourceContents(URI, TEXT, "text/markdown");
    }

    /** Flat {@code key: value} YAML frontmatter, which is all this skill uses. */
    static Map<String, String> frontmatter(String markdown) {
        String[] lines = markdown.split("\n");
        if (!lines[0].equals("---")) {
            throw new IllegalStateException("SKILL.md has no frontmatter");
        }
        Map<String, String> fields = new LinkedHashMap<>();
        for (int i = 1; i < lines.length && !lines[i].equals("---"); i++) {
            int colon = lines[i].indexOf(':');
            if (colon > 0) {
                fields.put(
                        lines[i].substring(0, colon).trim(),
                        lines[i].substring(colon + 1).trim());
            }
        }
        if (!NAME.equals(fields.get("name")) || fields.get("description") == null) {
            throw new IllegalStateException("SKILL.md needs name '" + NAME + "' and a description");
        }
        return fields;
    }

    private static byte[] load(String path) {
        try (InputStream in = SkillsExtension.class.getResourceAsStream(path)) {
            if (in == null) {
                throw new IllegalStateException("Missing " + path);
            }
            return in.readAllBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
