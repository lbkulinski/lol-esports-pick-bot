package net.lbku.lol.service;

import net.lbku.lol.model.ChampionConfig;
import net.lbku.lol.repository.ChampionConfigRepository;
import org.jspecify.annotations.NullMarked;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@NullMarked
public final class ChampionConfigService {
    private final ChampionConfigRepository configRepository;

    @Autowired
    public ChampionConfigService(ChampionConfigRepository configRepository) {
        this.configRepository = configRepository;
    }

    public List<ChampionConfig> getEnabledConfigs() {
        return this.configRepository.findAll()
                                    .stream()
                                    .filter(ChampionConfig::enabled)
                                    .toList();
    }
}
