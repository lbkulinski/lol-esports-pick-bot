package net.lbku.aws.client;

import com.amazonaws.secretsmanager.caching.SecretCache;
import net.lbku.aws.dto.AppSecret;
import net.lbku.aws.exception.SecretsClientException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.MockedConstruction;
import org.mockito.junit.jupiter.MockitoExtension;
import software.amazon.awssdk.services.secretsmanager.SecretsManagerClient;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.when;

/** SecretCache is built inside the constructor, so its construction is intercepted. */
@ExtendWith(MockitoExtension.class)
class SecretsClientTest {
    private static final String SECRET_ID = "app-secret";

    private static final String VALID_JSON = """
        {"rollbar": {"accessToken": "token"},
         "discord": {"webhookUrl": "https://discord.example/hook"},
         "unused": "ignored"}""";

    @Mock
    private SecretsManagerClient secretsManagerClient;

    private MockedConstruction<SecretCache> caches;
    private SecretsClient client;

    @BeforeEach
    void setUp() {
        caches = mockConstruction(SecretCache.class);
        client = new SecretsClient(secretsManagerClient, JsonMapper.builder().build(), SECRET_ID);
    }

    @AfterEach
    void tearDown() {
        caches.close();
    }

    private SecretCache cache() {
        return caches.constructed().getFirst();
    }

    @Nested
    @DisplayName("getAppSecret")
    class GetAppSecret {
        @Test
        void getAppSecret_validJson_returnsParsedSecret() {
            when(cache().getSecretString(SECRET_ID)).thenReturn(VALID_JSON);

            AppSecret secret = client.getAppSecret();

            assertThat(secret).isEqualTo(new AppSecret(
                new AppSecret.RollbarSecret("token"),
                new AppSecret.DiscordSecret("https://discord.example/hook")));
        }

        @Test
        void getAppSecret_secretRotates_returnsLatestCachedValue() {
            when(cache().getSecretString(SECRET_ID))
                .thenReturn(VALID_JSON, VALID_JSON.replace("\"token\"", "\"rotated\""));

            client.getAppSecret();
            AppSecret secret = client.getAppSecret();

            assertThat(secret.rollbar().accessToken()).isEqualTo("rotated");
            assertThat(caches.constructed()).hasSize(1);
        }

        @ParameterizedTest
        @ValueSource(strings = {
            "not json",
            "{}",
            "{\"rollbar\": {\"accessToken\": \"t\"}}",
            "{\"discord\": {\"webhookUrl\": \"u\"}}",
            "{\"rollbar\": {}, \"discord\": {\"webhookUrl\": \"u\"}}",
            "{\"rollbar\": {\"accessToken\": \"t\"}, \"discord\": {}}"
        })
        void getAppSecret_malformedOrIncompleteJson_throwsSecretsClientException(String json) {
            when(cache().getSecretString(SECRET_ID)).thenReturn(json);

            assertThatThrownBy(client::getAppSecret)
                .isInstanceOf(SecretsClientException.class)
                .hasMessage("Failed to parse main application secret JSON")
                .hasCauseInstanceOf(JacksonException.class);
        }

        @ParameterizedTest
        @NullAndEmptySource
        @ValueSource(strings = {"   ", "\n\t"})
        void getAppSecret_nullOrBlankSecretString_throwsSecretsClientException(String secretString) {
            when(cache().getSecretString(SECRET_ID)).thenReturn(secretString);

            assertThatThrownBy(client::getAppSecret)
                .isInstanceOf(SecretsClientException.class)
                .hasMessage("Secret string is null or empty")
                .hasNoCause();
        }

        @Test
        void getAppSecret_cacheFails_propagates() {
            var failure = new IllegalStateException("access denied");
            when(cache().getSecretString(SECRET_ID)).thenThrow(failure);

            assertThatThrownBy(client::getAppSecret).isSameAs(failure);
        }
    }
}
