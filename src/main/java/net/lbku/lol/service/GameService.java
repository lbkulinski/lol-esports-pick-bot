package net.lbku.lol.service;

import net.lbku.lol.client.LolFandomClient;
import net.lbku.lol.dto.Game;
import net.lbku.lol.model.ChampionConfig;
import net.lbku.lol.model.PostedGame;
import net.lbku.lol.repository.PostedGameRepository;
import org.jspecify.annotations.NullMarked;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@NullMarked
public final class GameService {
    private final LolFandomClient lolFandomClient;
    private final PostedGameRepository postedGameRepository;

    @Autowired
    public GameService(
        LolFandomClient lolFandomClient,
        PostedGameRepository postedGameRepository
    ) {
        this.lolFandomClient = lolFandomClient;
        this.postedGameRepository = postedGameRepository;
    }

    public void markAsPosted(Game game) {
        Objects.requireNonNull(game);

        var newGame = PostedGame.builder()
                                .id(game.id())
                                .build();

        this.postedGameRepository.save(newGame);
    }

    public List<Game> findUnpostedGames(ChampionConfig config) {
        Objects.requireNonNull(config);

        List<Game> games = this.lolFandomClient.getGames(config);

        Set<String> gameIds = games.stream()
                                   .map(Game::id)
                                   .collect(Collectors.toUnmodifiableSet());

        Set<String> existingGameIds = this.postedGameRepository.findAllById(gameIds)
                                                               .stream()
                                                               .map(PostedGame::id)
                                                               .collect(Collectors.toUnmodifiableSet());

        return games.stream()
                    .filter(game -> !existingGameIds.contains(game.id()))
                    .sorted(Comparator.comparing(Game::timestamp))
                    .toList();
    }
}
