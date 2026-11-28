package net.lbku.discord.client;

import net.lbku.aws.client.SecretsClient;
import net.lbku.aws.dto.AppSecret;
import net.lbku.aws.exception.SecretsClientException;
import net.lbku.discord.exception.DiscordException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;

/** HTTP is served by MockRestServiceServer; nothing leaves the JVM. */
@ExtendWith(MockitoExtension.class)
class DiscordWebhookClientTest {
    private static final String WEBHOOK = "https://discord.example/api/webhooks/123/secret-token";

    private static final String EXECUTE_URL = WEBHOOK + "?wait=true";

    @Mock
    private SecretsClient secretsClient;

    private MockRestServiceServer server;
    private DiscordWebhookClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();

        server = MockRestServiceServer.bindTo(builder).build();
        client = new DiscordWebhookClient(secretsClient, builder);
    }

    private void stubWebhookUrl(String url) {
        var secret = new AppSecret(
            new AppSecret.RollbarSecret("rollbar-token"),
            new AppSecret.DiscordSecret(url));

        when(secretsClient.getAppSecret()).thenReturn(secret);
    }

    @Nested
    @DisplayName("post")
    class Post {
        @ParameterizedTest
        @ValueSource(ints = {200, 204})
        void post_successStatus_sendsContentAsJsonToWebhook(int status) {
            stubWebhookUrl(WEBHOOK);
            server.expect(requestTo(EXECUTE_URL))
                  .andExpect(method(HttpMethod.POST))
                  .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                  .andExpect(content().json("{\"content\": \"hello\"}", JsonCompareMode.STRICT))
                  .andRespond(withStatus(HttpStatus.valueOf(status)));

            client.post("hello");

            server.verify();
        }

        @Test
        void post_webhookUrlWithQuery_keepsItAndAddsWait() {
            stubWebhookUrl(WEBHOOK + "?thread_id=42");
            server.expect(requestTo(WEBHOOK + "?thread_id=42&wait=true"))
                  .andRespond(withStatus(HttpStatus.OK));

            client.post("hello");

            server.verify();
        }

        @ParameterizedTest
        @ValueSource(ints = {400, 401, 404, 429, 500, 503})
        void post_errorStatus_throwsWithoutLeakingWebhookUrl(int status) {
            stubWebhookUrl(WEBHOOK);
            server.expect(requestTo(EXECUTE_URL)).andRespond(withStatus(HttpStatus.valueOf(status)));

            assertThatThrownBy(() -> client.post("hello"))
                .isInstanceOf(DiscordException.class)
                .hasMessage("Failed to post to webhook")
                .hasNoCause();
        }

        @ParameterizedTest
        @ValueSource(ints = {302, 304})
        void post_nonSuccessStatusNotTreatedAsErrorByRestClient_throwsWithStatusCode(int status) {
            stubWebhookUrl(WEBHOOK);
            server.expect(requestTo(EXECUTE_URL)).andRespond(withStatus(HttpStatus.valueOf(status)));

            assertThatThrownBy(() -> client.post("hello"))
                .isInstanceOf(DiscordException.class)
                .hasMessage("Failed to post to webhook. Status code: " + status);
        }

        @Test
        void post_networkError_throwsWithoutLeakingWebhookUrl() {
            stubWebhookUrl(WEBHOOK);
            server.expect(requestTo(EXECUTE_URL))
                  .andRespond(withException(new IOException("connection reset")));

            assertThatThrownBy(() -> client.post("hello"))
                .isInstanceOf(DiscordException.class)
                .hasMessage("Failed to post to webhook")
                .hasNoCause();
        }

        @Test
        void post_unparseableWebhookUrl_throwsInvalidUrlWithoutSendingRequest() {
            stubWebhookUrl("https://discord.example:bad-port/token");

            assertThatThrownBy(() -> client.post("hello"))
                .isInstanceOf(DiscordException.class)
                .hasMessage("The stored Discord webhook URL is invalid")
                .hasNoCause();

            server.verify();
        }

        @ParameterizedTest
        @ValueSource(strings = {"", "not-a-url"})
        void post_relativeWebhookUrl_throwsDiscordException(String url) {
            // No mock server: it would accept a relative URI. A relative URI cannot reach the network.
            var builder = RestClient.builder();
            var realTransportClient = new DiscordWebhookClient(secretsClient, builder);
            stubWebhookUrl(url);

            assertThatThrownBy(() -> realTransportClient.post("hello"))
                .isInstanceOf(DiscordException.class);
        }

        @Test
        void post_nullContent_throwsBeforeReadingSecret() {
            assertThatThrownBy(() -> client.post(null)).isInstanceOf(NullPointerException.class);

            verifyNoInteractions(secretsClient);
            server.verify();
        }

        @Test
        void post_secretLookupFails_propagatesWithoutSendingRequest() {
            var failure = new SecretsClientException("bad secret", new RuntimeException());
            when(secretsClient.getAppSecret()).thenThrow(failure);

            assertThatThrownBy(() -> client.post("hello")).isSameAs(failure);

            server.verify();
        }
    }
}
