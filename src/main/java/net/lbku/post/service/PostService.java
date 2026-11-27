package net.lbku.post.service;

import net.lbku.discord.client.DiscordWebhookClient;
import net.lbku.lol.model.ChampionConfiguration;
import net.lbku.lol.dto.Game;
import net.lbku.lol.model.PostedGame;
import net.lbku.lol.repository.ChampionConfigurationRepository;
import net.lbku.lol.client.LolFandomClient;
import net.lbku.lol.repository.PostedGameRepository;
import org.jspecify.annotations.NullMarked;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@NullMarked
public final class PostService {
    private static final String CONTENT_TEMPLATE = "%s played me at %s! %s";

    private final DiscordWebhookClient webhookClient;
    private final ChampionConfigurationRepository configRepository;
    private final LolFandomClient lolFandomClient;
    private final PostedGameRepository postedGameRepository;

    @Autowired
    public PostService(
        DiscordWebhookClient webhookClient,
        ChampionConfigurationRepository configRepository,
        LolFandomClient lolFandomClient,
        PostedGameRepository postedGameRepository
    ) {
        this.webhookClient = webhookClient;
        this.configRepository = configRepository;
        this.lolFandomClient = lolFandomClient;
        this.postedGameRepository = postedGameRepository;
    }

    public void postNewGames() {
        this.configRepository.findAll()
                             .forEach(this::postChampionGames);
    }

    private void postChampionGames(ChampionConfiguration config) {
        if (!config.enabled()) {
            return;
        }

        List<Game> games = this.lolFandomClient.getGames(config);

        Set<String> gameIds = games.stream()
                                   .map(Game::id)
                                   .collect(Collectors.toUnmodifiableSet());

        Set<String> existingGameIds = this.postedGameRepository.findAllById(gameIds)
                                                               .stream()
                                                               .map(PostedGame::id)
                                                               .collect(Collectors.toUnmodifiableSet());

        var copy = new ArrayList<>(games);

        copy.sort(Comparator.comparing(Game::timestamp));

        for (Game game : copy) {
            String id = game.id();

            if (existingGameIds.contains(id)) {
                continue;
            }

            var content = CONTENT_TEMPLATE.formatted(game.player(), game.tournament(), game.vod());

            this.webhookClient.post(content);

            var newGame = PostedGame.builder()
                                    .id(id)
                                    .build();

            this.postedGameRepository.save(newGame);

            try {
                Thread.sleep(10_000L);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();

                throw new RuntimeException(e);
            }
        }
    }
}
