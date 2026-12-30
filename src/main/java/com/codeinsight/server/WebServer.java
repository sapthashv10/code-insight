package com.codeinsight.server;

import com.codeinsight.analyzer.ComplexityAnalyzer;
import com.codeinsight.model.FileAnalysisResult;
import com.codeinsight.util.JsonBuilder;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.Executors;

public class WebServer {

    private final int port;
    private final Path webRoot;
    private final ComplexityAnalyzer analyzer = new ComplexityAnalyzer();

    public WebServer(int port, Path webRoot) {
        this.port = port;
        this.webRoot = webRoot;
    }

    public void start() throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("0.0.0.0", port), 0);
        server.setExecutor(Executors.newFixedThreadPool(8));

        server.createContext("/", this::handleRoot);
        server.createContext("/api/health", this::handleHealth);
        server.createContext("/api/presets", this::handlePresets);
        server.createContext("/api/analyze", this::handleAnalyze);
        server.createContext("/api/read-file", this::handleReadFile);

        server.start();
        System.out.println("CodeInsight Live Server running at http://localhost:" + port);
    }

    private void handleRoot(HttpExchange exchange) throws IOException {
        if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendText(exchange, 405, "Method Not Allowed", "text/plain");
            return;
        }
        Path indexPath = webRoot.resolve("index.html");
        if (!Files.exists(indexPath)) {
            sendText(exchange, 404, "index.html not found at " + indexPath, "text/plain");
            return;
        }
        byte[] bytes = Files.readAllBytes(indexPath);
        exchange.getResponseHeaders().set("Content-Type", "text/html; charset=utf-8");
        exchange.sendResponseHeaders(200, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    private void handleHealth(HttpExchange exchange) throws IOException {
        sendJson(exchange, 200, "{\"status\":\"ok\",\"engine\":\"CodeInsight Java 21\"}");
    }

    private void handlePresets(HttpExchange exchange) throws IOException {
        StringBuilder sb = new StringBuilder();
        sb.append("{\n  \"presets\": [\n");
        Path puzzleVerse = Path.of("/home/antigravity/sample-projects/puzzle-verse/backend/src/main/java");
        Path selfSrc = Path.of("/home/antigravity/code-insight/src/main/java");

        boolean first = true;
        if (Files.exists(puzzleVerse)) {
            sb.append("    {\"id\":\"puzzle-verse\",\"label\":\"Puzzle-Verse Backend (Spring Boot)\",\"path\":\"")
              .append(JsonBuilder.escape(puzzleVerse.toString())).append("\"}");
            first = false;
        }
        if (Files.exists(selfSrc)) {
            if (!first) sb.append(",\n");
            sb.append("    {\"id\":\"code-insight\",\"label\":\"CodeInsight Analyzer (Self-Analysis)\",\"path\":\"")
              .append(JsonBuilder.escape(selfSrc.toString())).append("\"}");
        }
        sb.append("\n  ]\n}");
        sendJson(exchange, 200, sb.toString());
    }

    private void handleAnalyze(HttpExchange exchange) throws IOException {
        if ("OPTIONS".equalsIgnoreCase(exchange.getRequestMethod())) {
            addCorsHeaders(exchange);
            exchange.sendResponseHeaders(204, -1);
            return;
        }
        if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendJson(exchange, 405, "{\"error\":\"Use POST /api/analyze\"}");
            return;
        }

        String body = readBody(exchange.getRequestBody());
        String mode = JsonBuilder.extractJsonStringField(body, "mode");
        if (mode == null) mode = "code";

        try {
            if ("path".equalsIgnoreCase(mode)) {
                String pathStr = JsonBuilder.extractJsonStringField(body, "path");
                if (pathStr == null || pathStr.isBlank()) {
                    sendJson(exchange, 400, "{\"error\":\"Missing 'path' field\"}");
                    return;
                }
                Path target = Path.of(pathStr.trim());
                if (!Files.exists(target)) {
                    sendJson(exchange, 404, "{\"error\":\"Path does not exist: " + JsonBuilder.escape(pathStr) + "\"}");
                    return;
                }
                List<FileAnalysisResult> results = analyzer.analyzePath(target);
                if (results.isEmpty()) {
                    sendJson(exchange, 400, "{\"error\":\"No .java files found at: " + JsonBuilder.escape(pathStr) + "\"}");
                    return;
                }
                sendJson(exchange, 200, JsonBuilder.toProjectJson(target.toString(), results));
            } else {
                String code = JsonBuilder.extractJsonStringField(body, "code");
                String fileName = JsonBuilder.extractJsonStringField(body, "fileName");
                if (fileName == null || fileName.isBlank()) fileName = "Sample.java";
                if (code == null || code.isBlank()) {
                    sendJson(exchange, 400, "{\"error\":\"Source code cannot be empty\"}");
                    return;
                }
                FileAnalysisResult result = analyzer.analyzeSource(fileName, "<live-editor>", code);
                sendJson(exchange, 200, JsonBuilder.toProjectJson(fileName, List.of(result)));
            }
        } catch (Exception e) {
            sendJson(exchange, 500, "{\"error\":\"" + JsonBuilder.escape(e.getMessage()) + "\"}");
        }
    }

    private void handleReadFile(HttpExchange exchange) throws IOException {
        if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendJson(exchange, 405, "{\"error\":\"Use POST /api/read-file\"}");
            return;
        }
        String body = readBody(exchange.getRequestBody());
        String pathStr = JsonBuilder.extractJsonStringField(body, "path");
        if (pathStr == null || pathStr.isBlank()) {
            sendJson(exchange, 400, "{\"error\":\"Missing 'path' field\"}");
            return;
        }
        Path p = Path.of(pathStr).normalize().toAbsolutePath();
        if (!p.startsWith("/home/antigravity") || !Files.isRegularFile(p)) {
            sendJson(exchange, 403, "{\"error\":\"File not accessible\"}");
            return;
        }
        String content = Files.readString(p, StandardCharsets.UTF_8);
        sendJson(exchange, 200, "{\"path\":\"" + JsonBuilder.escape(p.toString()) + "\",\"content\":\"" + JsonBuilder.escape(content) + "\"}");
    }

    private String readBody(InputStream is) throws IOException {
        return new String(is.readAllBytes(), StandardCharsets.UTF_8);
    }

    private void addCorsHeaders(HttpExchange exchange) {
        exchange.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
        exchange.getResponseHeaders().set("Access-Control-Allow-Methods", "GET, POST, OPTIONS");
        exchange.getResponseHeaders().set("Access-Control-Allow-Headers", "Content-Type");
    }

    private void sendJson(HttpExchange exchange, int status, String json) throws IOException {
        addCorsHeaders(exchange);
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    private void sendText(HttpExchange exchange, int status, String text, String contentType) throws IOException {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", contentType + "; charset=utf-8");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }
}
