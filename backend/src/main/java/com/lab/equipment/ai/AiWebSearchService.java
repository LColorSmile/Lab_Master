package com.lab.equipment.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.stereotype.Service;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.nio.charset.StandardCharsets;
import java.util.*;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;
import java.io.StringReader;

@Service
@Slf4j
@RequiredArgsConstructor
public class AiWebSearchService {
    private final AiModelClient modelClient;
    private final ObjectMapper objectMapper;

    /** LLM 调用超时时间（秒），超时即熔断，走本地规则/兜底降级 */
    @org.springframework.beans.factory.annotation.Value("${lab.ai.timeout-seconds:30}")
    private long aiTimeoutSeconds = 30;

    @org.springframework.beans.factory.annotation.Value("${spring.ai.openai.api-key:}")
    private String openAiApiKey;

    @org.springframework.beans.factory.annotation.Value("${spring.ai.openai.base-url:https://api.deepseek.com}")
    private String openAiBaseUrl;

    @org.springframework.beans.factory.annotation.Value("${lab.ai.web-search.model:deepseek-flash}")
    private String webSearchModel;

    @org.springframework.beans.factory.annotation.Value("${lab.ai.web-search.enabled:true}")
    private boolean webSearchEnabled;

    @org.springframework.beans.factory.annotation.Value("${lab.ai.web-search.native-enabled:false}")
    private boolean nativeWebSearchEnabled;

    private static final HttpClient WEB_HTTP_CLIENT = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(8))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    public record WebSearchResult(String answer, List<Map<String, Object>> sources) {}
    private record WebSearchEntry(String title, String url, String description) {}

    /**
     * 可选使用服务商 Responses API 的原生 web_search 工具联网检索。
     * 只有返回正文且至少有一个真实 URL 时才视为成功，防止把无出处的模型回答标记成联网结果。
     */
    public WebSearchResult search(String question) {
        if (!webSearchEnabled || question == null || question.isBlank()
                || openAiApiKey == null || openAiApiKey.isBlank()) {
            return null;
        }

        if (nativeWebSearchEnabled) {
            WebSearchResult nativeResult = modelClient.execute(() -> performWebSearch(question),
                    Math.min(Math.max(aiTimeoutSeconds, 10), 45));
            if (nativeResult != null) return nativeResult;
        }

        // DeepSeek 不支持原生 web_search；使用公开搜索结果摘要作为资料来源。
        try {
            return searchWebWithBingRss(question);
        } catch (Exception e) {
            log.warn("Bing RSS 联网检索失败，转为普通 AI 回答: {}", e.getMessage());
            return null;
        }
    }

    private WebSearchResult performWebSearch(String question) throws Exception {
        String endpoint = openAiBaseUrl.replaceAll("/+$", "") + "/v1/responses";
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", webSearchModel);
        body.put("tools", List.of(Map.of("type", "web_search")));
        body.put("input", "请查询网络后回答下面的问题。优先采用设备厂家、政府、高校或专业机构资料；回答简洁，并确保每项主要结论有来源依据。问题：" + question);
        body.put("max_output_tokens", 1600);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(endpoint))
                .timeout(Duration.ofSeconds(Math.min(Math.max(aiTimeoutSeconds, 10), 45)))
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + openAiApiKey)
                .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(body)))
                .build();
        HttpResponse<String> response = WEB_HTTP_CLIENT.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            log.warn("模型网关联机搜索返回 HTTP {}: {}", response.statusCode(), abbreviate(response.body(), 300));
            return null;
        }

        com.fasterxml.jackson.databind.JsonNode root = objectMapper.readTree(response.body());
        String answer = root.path("output_text").asText("");
        LinkedHashMap<String, String> urls = new LinkedHashMap<>();

        for (com.fasterxml.jackson.databind.JsonNode output : root.path("output")) {
            if ("message".equals(output.path("type").asText())) {
                for (com.fasterxml.jackson.databind.JsonNode content : output.path("content")) {
                    if (answer.isBlank() && content.hasNonNull("text")) answer = content.path("text").asText();
                    collectCitationUrls(content.path("annotations"), urls);
                }
            }
            com.fasterxml.jackson.databind.JsonNode action = output.path("action");
            if (action.hasNonNull("url")) addWebUrl(urls, action.path("url").asText(), action.path("url").asText());
            collectSourceNodes(output.path("sources"), urls);
        }
        collectSourceNodes(root.path("sources"), urls);

        if (answer.isBlank() || urls.isEmpty()) return null;
        List<Map<String, Object>> sources = new ArrayList<>();
        int index = 1;
        for (Map.Entry<String, String> entry : urls.entrySet()) {
            Map<String, Object> source = new LinkedHashMap<>();
            source.put("index", index++);
            source.put("title", entry.getValue());
            source.put("sourceName", "联网资料");
            source.put("sourceUrl", entry.getKey());
            source.put("category", "WEB");
            sources.add(source);
            if (sources.size() >= 6) break;
        }
        return new WebSearchResult(answer, sources);
    }

    private WebSearchResult searchWebWithBingRss(String question) throws Exception {
        String searchUrl = "https://www.bing.com/search?format=rss&q="
                + URLEncoder.encode(question, StandardCharsets.UTF_8);
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(searchUrl))
                .timeout(Duration.ofSeconds(15))
                .header("User-Agent", "Mozilla/5.0 LabEquipmentKnowledgeAssistant/1.0")
                .GET()
                .build();
        HttpResponse<String> response = WEB_HTTP_CLIENT.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() < 200 || response.statusCode() >= 300) return null;

        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
        factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
        org.w3c.dom.Document document = factory.newDocumentBuilder()
                .parse(new InputSource(new StringReader(response.body())));
        NodeList items = document.getElementsByTagName("item");
        List<WebSearchEntry> entries = new ArrayList<>();
        for (int i = 0; i < items.getLength() && entries.size() < 5; i++) {
            org.w3c.dom.Element item = (org.w3c.dom.Element) items.item(i);
            String title = childText(item, "title");
            String url = childText(item, "link");
            String description = stripHtml(childText(item, "description"));
            if (!title.isBlank() && (url.startsWith("https://") || url.startsWith("http://"))) {
                entries.add(new WebSearchEntry(title, url, description));
            }
        }
        if (entries.isEmpty()) return null;

        StringBuilder context = new StringBuilder();
        List<Map<String, Object>> sources = new ArrayList<>();
        for (int i = 0; i < entries.size(); i++) {
            WebSearchEntry entry = entries.get(i);
            context.append("[网络来源").append(i + 1).append("] ")
                    .append(entry.title()).append('\n')
                    .append(entry.description()).append('\n')
                    .append(entry.url()).append("\n\n");
            Map<String, Object> source = new LinkedHashMap<>();
            source.put("index", i + 1);
            source.put("title", entry.title());
            source.put("sourceName", "Bing 搜索结果");
            source.put("sourceUrl", entry.url());
            source.put("category", "WEB");
            sources.add(source);
        }

        String prompt = """
                你是实验室器材管理系统的资料整理助手。只能根据下方联网检索摘要回答问题。
                每项主要结论必须标注对应的 [网络来源1] 等编号；资料不足时直接说明不足，不得自行补充具体参数。
                涉及设备和试剂时优先提醒用户以厂家说明书、SDS 或所在实验室制度为准。

                联网检索摘要：
                %s
                """.formatted(context);
        String answer = modelClient.chat(List.of(new SystemMessage(prompt), new UserMessage(question)), aiTimeoutSeconds);
        if (answer == null || answer.isBlank()) {
            answer = "已找到以下可能相关的网络资料，但 AI 暂时无法完成整理，请打开来源自行判断。";
        }
        return new WebSearchResult(answer, sources);
    }

    private String childText(org.w3c.dom.Element parent, String tagName) {
        NodeList nodes = parent.getElementsByTagName(tagName);
        return nodes.getLength() == 0 ? "" : nodes.item(0).getTextContent().trim();
    }

    private String stripHtml(String value) {
        if (value == null) return "";
        return value.replaceAll("<[^>]+>", " ")
                .replace("&nbsp;", " ")
                .replace("&amp;", "&")
                .replaceAll("\\s+", " ")
                .trim();
    }

    private void collectCitationUrls(com.fasterxml.jackson.databind.JsonNode nodes, Map<String, String> urls) {
        if (!nodes.isArray()) return;
        for (com.fasterxml.jackson.databind.JsonNode node : nodes) {
            com.fasterxml.jackson.databind.JsonNode citation = node.has("url_citation") ? node.path("url_citation") : node;
            addWebUrl(urls, citation.path("url").asText(""), citation.path("title").asText(""));
        }
    }

    private void collectSourceNodes(com.fasterxml.jackson.databind.JsonNode nodes, Map<String, String> urls) {
        if (!nodes.isArray()) return;
        for (com.fasterxml.jackson.databind.JsonNode node : nodes) {
            addWebUrl(urls, node.path("url").asText(""), node.path("title").asText(""));
        }
    }

    private void addWebUrl(Map<String, String> urls, String rawUrl, String title) {
        if (rawUrl == null || !(rawUrl.startsWith("https://") || rawUrl.startsWith("http://"))) return;
        String cleanUrl = rawUrl.replaceFirst("#ws_call_id=.*$", "");
        String displayTitle = title == null || title.isBlank() ? URI.create(cleanUrl).getHost() : title;
        urls.putIfAbsent(cleanUrl, displayTitle);
    }

    private String abbreviate(String value, int maxLength) {
        if (value == null || value.length() <= maxLength) return value;
        return value.substring(0, maxLength) + "...";
    }

}
