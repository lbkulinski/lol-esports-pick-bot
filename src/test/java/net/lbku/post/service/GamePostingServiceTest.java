package net.lbku.post.service;

import net.lbku.discord.client.DiscordWebhookClient;
import net.lbku.discord.exception.DiscordException;
import net.lbku.lol.dto.Game;
import net.lbku.lol.model.ChampionConfig;
import net.lbku.lol.service.ChampionConfigService;
import net.lbku.lol.service.GameService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GamePostingServiceTest {
    private static final ChampionConfig AHRI = new ChampionConfig("1", "Ahri", true);
    private static final ChampionConfig ZED = new ChampionConfig("2", "Zed", true);

    private static final Game FIRST = game("g1", "Faker", "LCK", "https://vod/1");
    private static final Game SECOND = game("g2", "Chovy", "MSI", "https://vod/2");

    private static final String FIRST_CONTENT = "Faker played me at LCK! https://vod/1";
    private static final String SECOND_CONTENT = "Chovy played me at MSI! https://vod/2";

    @Mock
    private ChampionConfigService configService;

    @Mock
    private GameService gameService;

    @Mock
    private DiscordWebhookClient webhookClient;

    @InjectMocks
    private GamePostingService service;

    private static Game game(String id, String player, String tournament, String vod) {
        return new Game(id, player, tournament, Instant.EPOCH, true, vod);
    }

    @Nested
    @DisplayName("postNewGames")
    class PostNewGames {
        @Test
        void postNewGames_noEnabledConfigs_doesNothing() {
            when(configService.getEnabledConfigs()).thenReturn(List.of());

            service.postNewGames();

            verifyNoInteractions(gameService, webhookClient);
        }

        @Test
        void postNewGames_noUnpostedGames_postsAndMarksNothing() {
            when(configService.getEnabledConfigs()).thenReturn(List.of(AHRI));
            when(gameService.findUnpostedGames(AHRI)).thenReturn(List.of());

            service.postNewGames();

            verifyNoInteractions(webhookClient);
            verify(gameService).findUnpostedGames(AHRI);
            verifyNoMoreInteractions(gameService);
        }

        @Test
        void postNewGames_severalGames_postsThenMarksEachInOrder() {
            when(configService.getEnabledConfigs()).thenReturn(List.of(AHRI));
            when(gameService.findUnpostedGames(AHRI)).thenReturn(List.of(FIRST, SECOND));

            service.postNewGames();

            InOrder order = inOrder(webhookClient, gameService);
            order.verify(gameService).findUnpostedGames(AHRI);
            order.verify(webhookClient).post(FIRST_CONTENT);
            order.verify(gameService).markAsPosted(FIRST);
            order.verify(webhookClient).post(SECOND_CONTENT);
            order.verify(gameService).markAsPosted(SECOND);
            verifyNoMoreInteractions(gameService, webhookClient);
        }

        @Test
        void postNewGames_severalConfigs_finishesEachBeforeQueryingTheNext() {
            when(configService.getEnabledConfigs()).thenReturn(List.of(AHRI, ZED));
            when(gameService.findUnpostedGames(AHRI)).thenReturn(List.of(FIRST));
            when(gameService.findUnpostedGames(ZED)).thenReturn(List.of(SECOND));

            service.postNewGames();

            InOrder order = inOrder(webhookClient, gameService);
            order.verify(gameService).findUnpostedGames(AHRI);
            order.verify(webhookClient).post(FIRST_CONTENT);
            order.verify(gameService).markAsPosted(FIRST);
            order.verify(gameService).findUnpostedGames(ZED);
            order.verify(webhookClient).post(SECOND_CONTENT);
            order.verify(gameService).markAsPosted(SECOND);
        }

        @Test
        void postNewGames_webhookFails_propagatesWithoutMarkingOrContinuing() {
            var failure = new DiscordException("boom");
            when(configService.getEnabledConfigs()).thenReturn(List.of(AHRI, ZED));
            when(gameService.findUnpostedGames(AHRI)).thenReturn(List.of(FIRST, SECOND));
            doThrow(failure).when(webhookClient).post(FIRST_CONTENT);

            assertThatThrownBy(service::postNewGames).isSameAs(failure);

            verify(webhookClient).post(FIRST_CONTENT);
            verify(gameService).findUnpostedGames(AHRI);
            verifyNoMoreInteractions(gameService, webhookClient);
        }

        @Test
        void postNewGames_markingFails_propagatesAndStopsPosting() {
            var failure = new IllegalStateException("dynamo down");
            when(configService.getEnabledConfigs()).thenReturn(List.of(AHRI));
            when(gameService.findUnpostedGames(AHRI)).thenReturn(List.of(FIRST, SECOND));
            doThrow(failure).when(gameService).markAsPosted(FIRST);

            assertThatThrownBy(service::postNewGames).isSameAs(failure);

            verify(webhookClient).post(FIRST_CONTENT);
            verifyNoMoreInteractions(webhookClient);
        }
    }
}
