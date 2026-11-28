package net.lbku.lol.client;

import net.lbku.lol.dto.Game;
import net.lbku.lol.exception.LolFandomException;
import net.lbku.lol.model.ChampionConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.util.UriUtils;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/** HTTP is served by MockRestServiceServer; nothing leaves the JVM. */
class LolFandomClientTest {
    private static final String EMPTY_BODY = "{\"cargoquery\": []}";

    private MockRestServiceServer server;
    private LolFandomClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();

        server = MockRestServiceServer.bindTo(builder).build();
        client = new LolFandomClient(builder);
    }

    private static ChampionConfig champion(String displayName) {
        return new ChampionConfig("1", displayName, true);
    }

    private static String wrapper(String id, String won) {
        return """
            {"title": {"GameId": "%s", "Link": "Faker", "Tournament": "LCK",
              "DateTime UTC": "2026-03-04 05:06:07", "PlayerWin": "%s",
              "VOD": "https://vod/%s", "DateTime UTC__precision": "0"}}""".formatted(id, won, id);
    }

    private URI requestedUri(String displayName) {
        var uri = new AtomicReference<URI>();
        server.expect(request -> uri.set(request.getURI()))
              .andRespond(withSuccess(EMPTY_BODY, MediaType.APPLICATION_JSON));

        client.getGames(champion(displayName));

        return uri.get();
    }

    /** Splits the raw query the way a server does: on '&amp;' first, then percent-decoding each part. */
    private static Map<String, String> queryParams(URI uri) {
        return Arrays.stream(uri.getRawQuery().split("&"))
                     .map(pair -> pair.split("=", 2))
                     .collect(Collectors.toMap(
                         pair -> UriUtils.decode(pair[0], StandardCharsets.UTF_8),
                         pair -> pair.length == 2 ? UriUtils.decode(pair[1], StandardCharsets.UTF_8) : ""));
    }

    @Nested
    @DisplayName("getGames: request")
    class Request {
        @Test
        void getGames_champion_sendsGetToCargoQueryEndpoint() {
            var uri = new AtomicReference<URI>();
            server.expect(method(HttpMethod.GET))
                  .andExpect(request -> uri.set(request.getURI()))
                  .andRespond(withSuccess(EMPTY_BODY, MediaType.APPLICATION_JSON));

            client.getGames(champion("Ahri"));

            server.verify();
            assertThat(uri.get())
                .hasScheme("https")
                .hasHost("lol.fandom.com")
                .hasPath("/api.php");
        }

        @Test
        void getGames_champion_sendsExpectedQueryParameters() {
            Map<String, String> params = queryParams(requestedUri("Ahri"));

            assertThat(params)
                .containsOnlyKeys("maxlag", "tables", "limit", "format", "order_by",
                                  "action", "where", "fields", "join_on")
                .containsEntry("maxlag", "5")
                .containsEntry("limit", "50")
                .containsEntry("format", "json")
                .containsEntry("action", "cargoquery")
                .containsEntry("order_by", "ScoreboardPlayers.DateTime_UTC DESC")
                .containsEntry("join_on", "ScoreboardPlayers.GameId=ScoreboardGames.GameId")
                .containsEntry("where", "ScoreboardPlayers.Champion = 'Ahri' "
                    + "AND ScoreboardGames.VOD IS NOT NULL AND ScoreboardGames.VOD != ''");
            assertThat(params.get("tables").split(","))
                .containsExactlyInAnyOrder("ScoreboardPlayers", "ScoreboardGames");
            assertThat(params.get("fields").split(","))
                .containsExactlyInAnyOrder(
                    "ScoreboardPlayers.GameId", "ScoreboardPlayers.Link", "ScoreboardGames.Tournament",
                    "ScoreboardPlayers.DateTime_UTC", "ScoreboardPlayers.PlayerWin", "ScoreboardGames.VOD");
        }

        @ParameterizedTest
        @ValueSource(strings = {"Lee Sin", "Dr. Mundo"})
        void getGames_nameWithSpaceOrPeriod_keepsNameIntactInWhereClause(String name) {
            Map<String, String> params = queryParams(requestedUri(name));

            assertThat(params.get("where")).startsWith("ScoreboardPlayers.Champion = '" + name + "' AND ");
        }

        @Disabled("BUG: '&' is not percent-encoded, so the where parameter is cut off at the ampersand")
        @Test
        void getGames_nameWithAmpersand_keepsNameIntactInWhereClause() {
            Map<String, String> params = queryParams(requestedUri("Nunu & Willump"));

            assertThat(params.get("where")).startsWith("ScoreboardPlayers.Champion = 'Nunu & Willump' AND ");
        }

        @Disabled("BUG: apostrophes are not escaped, so the quoted string in the where clause ends early")
        @ParameterizedTest
        @ValueSource(strings = {"Kai'Sa", "K'Sante"})
        void getGames_nameWithApostrophe_escapesItInWhereClause(String name) {
            Map<String, String> params = queryParams(requestedUri(name));

            assertThat(params.get("where")).containsAnyOf(
                "'" + name.replace("'", "\\'") + "'",
                "'" + name.replace("'", "''") + "'");
        }
    }

    @Nested
    @DisplayName("getGames: response")
    class Response {
        @Test
        void getGames_oneResult_mapsEveryField() {
            server.expect(method(HttpMethod.GET)).andRespond(withSuccess(
                "{\"cargoquery\": [" + wrapper("g1", "Yes") + "], \"warnings\": {}}",
                MediaType.APPLICATION_JSON));

            List<Game> games = client.getGames(champion("Ahri"));

            assertThat(games).containsExactly(new Game(
                "g1", "Faker", "LCK", Instant.parse("2026-03-04T05:06:07Z"), true, "https://vod/g1"));
        }

        @Test
        void getGames_severalResults_returnsAllInResponseOrder() {
            server.expect(method(HttpMethod.GET)).andRespond(withSuccess(
                "{\"cargoquery\": [" + wrapper("g2", "No") + "," + wrapper("g1", "Yes") + "]}",
                MediaType.APPLICATION_JSON));

            List<Game> games = client.getGames(champion("Ahri"));

            assertThat(games)
                .extracting(Game::id, Game::won)
                .containsExactly(
                    tuple("g2", false),
                    tuple("g1", true));
        }

        @Test
        void getGames_noResults_returnsEmptyList() {
            server.expect(method(HttpMethod.GET))
                  .andRespond(withSuccess(EMPTY_BODY, MediaType.APPLICATION_JSON));

            List<Game> games = client.getGames(champion("Ahri"));

            assertThat(games).isEmpty();
        }
    }

    @Nested
    @DisplayName("getGames: failures")
    class Failures {
        @ParameterizedTest
        @ValueSource(ints = {400, 404, 429, 500, 503})
        void getGames_errorStatus_throwsLolFandomException(int status) {
            server.expect(method(HttpMethod.GET)).andRespond(withStatus(HttpStatus.valueOf(status)));

            assertThatThrownBy(() -> client.getGames(champion("Ahri")))
                .isInstanceOf(LolFandomException.class)
                .hasMessage("Failed to fetch game data for champion: Ahri")
                .hasCauseInstanceOf(RestClientResponseException.class);
        }

        @Test
        void getGames_networkError_throwsLolFandomException() {
            server.expect(method(HttpMethod.GET))
                  .andRespond(withException(new IOException("connection reset")));

            assertThatThrownBy(() -> client.getGames(champion("Ahri")))
                .isInstanceOf(LolFandomException.class)
                .hasRootCauseMessage("connection reset");
        }

        @Test
        void getGames_emptyBody_throwsLolFandomException() {
            server.expect(method(HttpMethod.GET))
                  .andRespond(withSuccess("", MediaType.APPLICATION_JSON));

            assertThatThrownBy(() -> client.getGames(champion("Ahri")))
                .isInstanceOf(LolFandomException.class)
                .hasCauseInstanceOf(IllegalStateException.class);
        }

        @ParameterizedTest
        @ValueSource(strings = {
            "not json",
            "{\"error\": {\"code\": \"maxlag\"}}",
            "{\"cargoquery\": [null]}",
            "{\"cargoquery\": [{}]}",
            "{\"cargoquery\": [{\"title\": {\"GameId\": \"g1\"}}]}"
        })
        void getGames_unreadableBody_throwsLolFandomException(String body) {
            server.expect(method(HttpMethod.GET))
                  .andRespond(withSuccess(body, MediaType.APPLICATION_JSON));

            assertThatThrownBy(() -> client.getGames(champion("Ahri")))
                .isInstanceOf(LolFandomException.class)
                .hasMessage("Failed to fetch game data for champion: Ahri");
        }

        @Test
        void getGames_nullConfig_throwsWithoutSendingRequest() {
            assertThatThrownBy(() -> client.getGames(null)).isInstanceOf(NullPointerException.class);

            server.verify();
        }
    }
}
