package net.lbku.lol.service;

import net.lbku.lol.model.ChampionConfig;
import net.lbku.lol.repository.ChampionConfigRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ChampionConfigServiceTest {
    private static final ChampionConfig AHRI = new ChampionConfig("1", "Ahri", true);
    private static final ChampionConfig BARD = new ChampionConfig("2", "Bard", false);
    private static final ChampionConfig ZED = new ChampionConfig("3", "Zed", true);

    @Mock
    private ChampionConfigRepository configRepository;

    @InjectMocks
    private ChampionConfigService service;

    @Nested
    @DisplayName("getEnabledConfigs")
    class GetEnabledConfigs {
        @Test
        void getEnabledConfigs_mixedConfigs_returnsOnlyEnabledInRepositoryOrder() {
            when(configRepository.findAll()).thenReturn(List.of(ZED, BARD, AHRI));

            List<ChampionConfig> result = service.getEnabledConfigs();

            assertThat(result).containsExactly(ZED, AHRI);
        }

        @Test
        void getEnabledConfigs_allDisabled_returnsEmptyList() {
            when(configRepository.findAll()).thenReturn(List.of(BARD));

            List<ChampionConfig> result = service.getEnabledConfigs();

            assertThat(result).isEmpty();
        }

        @Test
        void getEnabledConfigs_noConfigs_returnsEmptyList() {
            when(configRepository.findAll()).thenReturn(List.of());

            List<ChampionConfig> result = service.getEnabledConfigs();

            assertThat(result).isEmpty();
        }

        @Test
        void getEnabledConfigs_result_isUnmodifiable() {
            when(configRepository.findAll()).thenReturn(List.of(AHRI));

            List<ChampionConfig> result = service.getEnabledConfigs();

            assertThatThrownBy(() -> result.add(ZED)).isInstanceOf(UnsupportedOperationException.class);
        }

        @Test
        void getEnabledConfigs_repositoryFails_propagates() {
            var failure = new IllegalStateException("scan failed");
            when(configRepository.findAll()).thenThrow(failure);

            assertThatThrownBy(service::getEnabledConfigs).isSameAs(failure);
        }
    }
}
