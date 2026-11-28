package net.lbku.lol.service;

import net.lbku.lol.client.LolFandomClient;
import net.lbku.lol.dto.Game;
import net.lbku.lol.exception.LolFandomException;
import net.lbku.lol.model.ChampionConfig;
import net.lbku.lol.model.PostedGame;
import net.lbku.lol.repository.PostedGameRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GameServiceTest {
    private static final ChampionConfig CONFIG = new ChampionConfig("1", "Ahri", true);

    private static final Game OLDEST = game("a", "2026-01-01T00:00:00Z");
    private static final Game MIDDLE = game("b", "2026-02-01T00:00:00Z");
    private static final Game NEWEST = game("c", "2026-03-01T00:00:00Z");

    @Mock
    private LolFandomClient lolFandomClient;

    @Mock
    private PostedGameRepository postedGameRepository;

    @InjectMocks
    private GameService service;

    private static Game game(String id, String timestamp) {
        return new Game(id, "Faker", "LCK", Instant.parse(timestamp), true, "https://vod/" + id);
    }

    @Nested
    @DisplayName("markAsPosted")
    class MarkAsPosted {
        @Test
        void markAsPosted_game_savesRecordKeyedByGameId() {
            service.markAsPosted(OLDEST);

            verify(postedGameRepository).save(new PostedGame("a"));
            verifyNoMoreInteractions(postedGameRepository);
            verifyNoInteractions(lolFandomClient);
        }

        @Test
        void markAsPosted_null_throwsAndSavesNothing() {
            assertThatThrownBy(() -> service.markAsPosted(null)).isInstanceOf(NullPointerException.class);

            verifyNoInteractions(postedGameRepository, lolFandomClient);
        }

        @Test
        void markAsPosted_repositoryFails_propagates() {
            var failure = new IllegalStateException("put failed");
            doThrow(failure).when(postedGameRepository).save(new PostedGame("a"));

            assertThatThrownBy(() -> service.markAsPosted(OLDEST)).isSameAs(failure);
        }
    }

    @Nested
    @DisplayName("findUnpostedGames")
    class FindUnpostedGames {
        @Test
        void findUnpostedGames_noneAlreadyPosted_returnsAllOldestFirst() {
            when(lolFandomClient.getGames(CONFIG)).thenReturn(List.of(NEWEST, OLDEST, MIDDLE));
            when(postedGameRepository.findAllById(Set.of("a", "b", "c"))).thenReturn(List.of());

            List<Game> result = service.findUnpostedGames(CONFIG);

            assertThat(result).containsExactly(OLDEST, MIDDLE, NEWEST);
        }

        @Test
        void findUnpostedGames_someAlreadyPosted_excludesThem() {
            when(lolFandomClient.getGames(CONFIG)).thenReturn(List.of(NEWEST, MIDDLE, OLDEST));
            when(postedGameRepository.findAllById(Set.of("a", "b", "c")))
                .thenReturn(List.of(new PostedGame("b")));

            List<Game> result = service.findUnpostedGames(CONFIG);

            assertThat(result).containsExactly(OLDEST, NEWEST);
        }

        @Test
        void findUnpostedGames_allAlreadyPosted_returnsEmptyList() {
            when(lolFandomClient.getGames(CONFIG)).thenReturn(List.of(OLDEST));
            when(postedGameRepository.findAllById(Set.of("a"))).thenReturn(List.of(new PostedGame("a")));

            List<Game> result = service.findUnpostedGames(CONFIG);

            assertThat(result).isEmpty();
        }

        @Test
        void findUnpostedGames_noGames_returnsEmptyList() {
            when(lolFandomClient.getGames(CONFIG)).thenReturn(List.of());
            when(postedGameRepository.findAllById(Set.of())).thenReturn(List.of());

            List<Game> result = service.findUnpostedGames(CONFIG);

            assertThat(result).isEmpty();
        }

        @Test
        void findUnpostedGames_repeatedGameId_looksUpTheIdOnce() {
            when(lolFandomClient.getGames(CONFIG)).thenReturn(List.of(OLDEST, OLDEST));
            when(postedGameRepository.findAllById(Set.of("a"))).thenReturn(List.of(new PostedGame("a")));

            List<Game> result = service.findUnpostedGames(CONFIG);

            assertThat(result).isEmpty();
        }

        @Test
        void findUnpostedGames_null_throwsWithoutCallingCollaborators() {
            assertThatThrownBy(() -> service.findUnpostedGames(null)).isInstanceOf(NullPointerException.class);

            verifyNoInteractions(lolFandomClient, postedGameRepository);
        }

        @Test
        void findUnpostedGames_clientFails_propagatesWithoutQueryingRepository() {
            var failure = new LolFandomException("down", new RuntimeException());
            when(lolFandomClient.getGames(CONFIG)).thenThrow(failure);

            assertThatThrownBy(() -> service.findUnpostedGames(CONFIG)).isSameAs(failure);

            verifyNoInteractions(postedGameRepository);
        }
    }
}
