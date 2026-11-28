package net.lbku.post.service;

import net.lbku.discord.client.DiscordWebhookClient;
import net.lbku.lol.dto.Game;
import net.lbku.lol.model.ChampionConfig;
import net.lbku.lol.service.ChampionConfigService;
import net.lbku.lol.service.GameService;
import org.jspecify.annotations.NullMarked;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
@NullMarked
public final class GamePostingService {
    private static final String CONTENT_TEMPLATE = "%s played me at %s! %s";

    private final ChampionConfigService configService;
    private final GameService gameService;
    private final DiscordWebhookClient webhookClient;

    @Autowired
    public GamePostingService(
        ChampionConfigService configService,
        GameService gameService,
        DiscordWebhookClient webhookClient
    ) {
        this.configService = configService;
        this.gameService = gameService;
        this.webhookClient = webhookClient;
    }

    public void postNewGames() {
        for (ChampionConfig config : this.configService.getEnabledConfigs()) {
            for (Game game : this.gameService.findUnpostedGames(config)) {
                this.postGame(game);

                this.gameService.markAsPosted(game);
            }
        }
    }

    private void postGame(Game game) {
        var content = CONTENT_TEMPLATE.formatted(game.player(), game.tournament(), game.vod());

        this.webhookClient.post(content);
    }
}
