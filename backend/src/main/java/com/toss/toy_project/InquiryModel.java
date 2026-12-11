package com.toss.toy_project;

import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Locale;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
class InquiryModel {
    private final RestClient client;
    private final String model;

    InquiryModel(@Value("${desk.ai.model:}") String model,
                 @Value("${desk.ai.url:http://127.0.0.1:11434}") String url) {
        URI endpoint = URI.create(url);
        if (!"http".equals(endpoint.getScheme()) || !"127.0.0.1".equals(endpoint.getHost())
                || endpoint.getRawUserInfo() != null || endpoint.getRawQuery() != null
                || endpoint.getRawFragment() != null || !endpoint.getRawPath().isEmpty()) {
            throw new IllegalArgumentException("desk.ai.url must point to the local Ollama server at 127.0.0.1");
        }
        if (!model.isBlank() && (!model.matches("[a-zA-Z0-9._-]+(:[a-zA-Z0-9._-]+)?")
                || model.toLowerCase(Locale.ROOT).contains("cloud"))) {
            throw new IllegalArgumentException("desk.ai.model must name a local model");
        }
        this.model = model;
        var factory = new JdkClientHttpRequestFactory(
            HttpClient.newBuilder()
                .proxy(HttpClient.Builder.NO_PROXY)
                .followRedirects(HttpClient.Redirect.NEVER)
                .connectTimeout(Duration.ofSeconds(4))
                .build());
        factory.setReadTimeout(Duration.ofSeconds(45));
        this.client = RestClient.builder().baseUrl(url).requestFactory(factory).build();
    }

    record Result(String response) {}

    String name() {
        return model;
    }

    String generate(String instruction, String input) {
        return generate(instruction, input, false);
    }

    String generate(String instruction, String input, boolean json) {
        if (model.isBlank()) {
            return null;
        }
        try {
            var request = new java.util.HashMap<String, Object>(Map.of(
                "model", model, "system", instruction, "prompt", input, "stream", false,
                "think", false, "options", Map.of("temperature", 0, "num_predict", 400)
            ));
            if (json) {
                request.put("format", "json");
            }
            Result result = client.post().uri("/api/generate").body(request).retrieve().body(Result.class);
            return result == null || result.response() == null ? null : result.response().strip();
        } catch (RestClientException e) {
            return null;
        }
    }
}
