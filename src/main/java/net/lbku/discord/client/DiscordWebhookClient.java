package net.lbku.discord.client;

import net.lbku.aws.client.SecretsClient;
import net.lbku.discord.dto.PostContentRequest;
import net.lbku.discord.exception.DiscordException;
import org.jspecify.annotations.NullMarked;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.util.InvalidUrlException;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.util.Objects;

@Component
@NullMarked
public final class DiscordWebhookClient {
    private final SecretsClient secretsClient;
    private final RestClient restClient;

    @Autowired
    public DiscordWebhookClient(
        SecretsClient secretsClient,
        RestClient.Builder builder
    ) {
        this.secretsClient = secretsClient;
        this.restClient = builder.build();
    }

    public void post(String content) {
        Objects.requireNonNull(content);

        String webhookUrl = this.secretsClient.getAppSecret()
                                              .discord()
                                              .webhookUrl();

        URI uri;

        try {
            uri = UriComponentsBuilder.fromUriString(webhookUrl)
                                      .queryParam("wait", "true")
                                      .build()
                                      .toUri();
        } catch (InvalidUrlException e) {
            throw new DiscordException("The stored Discord webhook URL is invalid");
        }

        var request = new PostContentRequest(content);

        HttpStatusCode statusCode;

        try {
            statusCode = this.restClient.post()
                                        .uri(uri)
                                        .body(request)
                                        .retrieve()
                                        .toBodilessEntity()
                                        .getStatusCode();
        } catch (RestClientException e) {
            throw new DiscordException("Failed to post to webhook");
        }

        if (!statusCode.is2xxSuccessful()) {
            throw new DiscordException("Failed to post to webhook. Status code: %d".formatted(statusCode.value()));
        }
    }
}
