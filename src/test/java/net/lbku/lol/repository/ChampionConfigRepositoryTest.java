package net.lbku.lol.repository;

import net.lbku.lol.model.ChampionConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedClient;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ScanRequest;
import software.amazon.awssdk.services.dynamodb.model.ScanResponse;
import software.amazon.awssdk.services.dynamodb.paginators.ScanIterable;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Uses a real enhanced client over a mocked low-level client, so item mapping is exercised without AWS. */
@ExtendWith(MockitoExtension.class)
class ChampionConfigRepositoryTest {
    @Mock
    private DynamoDbClient dynamoDbClient;

    private ChampionConfigRepository repository;

    @BeforeEach
    void setUp() {
        var enhancedClient = DynamoDbEnhancedClient.builder()
                                                   .dynamoDbClient(dynamoDbClient)
                                                   .build();

        repository = new ChampionConfigRepository(enhancedClient, "configs-table");
    }

    private static Map<String, AttributeValue> item(String id, String displayName, boolean enabled) {
        return Map.of(
            "id", AttributeValue.fromS(id),
            "displayName", AttributeValue.fromS(displayName),
            "enabled", AttributeValue.fromBool(enabled));
    }

    private void stubScanPaginator() {
        when(dynamoDbClient.scanPaginator(any(ScanRequest.class)))
            .thenAnswer(invocation -> new ScanIterable(dynamoDbClient, invocation.getArgument(0)));
    }

    @Nested
    @DisplayName("findAll")
    class FindAll {
        @Test
        void findAll_items_mapsEveryAttributeIncludingDisabledOnes() {
            stubScanPaginator();
            when(dynamoDbClient.scan(any(ScanRequest.class))).thenReturn(ScanResponse.builder()
                .items(List.of(item("1", "Ahri", true), item("2", "Bard", false)))
                .build());

            List<ChampionConfig> result = repository.findAll();

            assertThat(result).containsExactly(
                new ChampionConfig("1", "Ahri", true),
                new ChampionConfig("2", "Bard", false));
        }

        @Test
        void findAll_emptyTable_returnsEmptyListFromConfiguredTable() {
            var request = ArgumentCaptor.forClass(ScanRequest.class);
            stubScanPaginator();
            when(dynamoDbClient.scan(request.capture())).thenReturn(ScanResponse.builder().build());

            List<ChampionConfig> result = repository.findAll();

            assertThat(result).isEmpty();
            assertThat(request.getValue().tableName()).isEqualTo("configs-table");
        }

        @Test
        void findAll_severalPages_returnsItemsFromAllPages() {
            stubScanPaginator();
            when(dynamoDbClient.scan(any(ScanRequest.class))).thenReturn(
                ScanResponse.builder()
                            .items(List.of(item("1", "Ahri", true)))
                            .lastEvaluatedKey(Map.of("id", AttributeValue.fromS("1")))
                            .build(),
                ScanResponse.builder()
                            .items(List.of(item("2", "Zed", true)))
                            .build());

            List<ChampionConfig> result = repository.findAll();

            assertThat(result).extracting(ChampionConfig::id).containsExactly("1", "2");
            verify(dynamoDbClient, times(2)).scan(any(ScanRequest.class));
        }
    }
}
