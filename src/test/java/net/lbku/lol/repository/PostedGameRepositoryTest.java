package net.lbku.lol.repository;

import net.lbku.lol.model.PostedGame;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedClient;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.BatchGetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.BatchGetItemResponse;
import software.amazon.awssdk.services.dynamodb.model.KeysAndAttributes;
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest;
import software.amazon.awssdk.services.dynamodb.model.PutItemResponse;
import software.amazon.awssdk.services.dynamodb.paginators.BatchGetItemIterable;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Uses a real enhanced client over a mocked low-level client, so key and item mapping are exercised without AWS. */
@ExtendWith(MockitoExtension.class)
class PostedGameRepositoryTest {
    private static final String TABLE = "posted-table";

    @Mock
    private DynamoDbClient dynamoDbClient;

    private PostedGameRepository repository;

    @BeforeEach
    void setUp() {
        var enhancedClient = DynamoDbEnhancedClient.builder()
                                                   .dynamoDbClient(dynamoDbClient)
                                                   .build();

        repository = new PostedGameRepository(enhancedClient, TABLE);
    }

    private static Map<String, AttributeValue> key(String id) {
        return Map.of("id", AttributeValue.fromS(id));
    }

    private static List<String> ids(int count) {
        return IntStream.range(0, count)
                        .mapToObj(i -> "game-" + i)
                        .toList();
    }

    private static BatchGetItemResponse found(String... ids) {
        var items = Arrays.stream(ids)
                          .map(PostedGameRepositoryTest::key)
                          .toList();

        return BatchGetItemResponse.builder()
                                   .responses(Map.of(TABLE, items))
                                   .build();
    }

    private static List<String> requestedIds(BatchGetItemRequest request) {
        return request.requestItems()
                      .get(TABLE)
                      .keys()
                      .stream()
                      .map(k -> k.get("id").s())
                      .toList();
    }

    private void stubBatchPaginator() {
        when(dynamoDbClient.batchGetItemPaginator(any(BatchGetItemRequest.class)))
            .thenAnswer(invocation -> new BatchGetItemIterable(dynamoDbClient, invocation.getArgument(0)));
    }

    @Nested
    @DisplayName("save")
    class Save {
        @Test
        void save_game_putsItemIntoConfiguredTable() {
            var request = ArgumentCaptor.forClass(PutItemRequest.class);
            when(dynamoDbClient.putItem(request.capture())).thenReturn(PutItemResponse.builder().build());

            repository.save(new PostedGame("g1"));

            assertThat(request.getValue().tableName()).isEqualTo(TABLE);
            assertThat(request.getValue().item()).isEqualTo(key("g1"));
        }

        @Test
        void save_null_throwsWithoutCallingDynamo() {
            assertThatThrownBy(() -> repository.save(null)).isInstanceOf(NullPointerException.class);

            verifyNoInteractions(dynamoDbClient);
        }
    }

    @Nested
    @DisplayName("findAllById")
    class FindAllById {
        @Test
        void findAllById_someExist_returnsOnlyThose() {
            var request = ArgumentCaptor.forClass(BatchGetItemRequest.class);
            stubBatchPaginator();
            when(dynamoDbClient.batchGetItem(request.capture())).thenReturn(found("b"));

            List<PostedGame> result = repository.findAllById(List.of("a", "b"));

            assertThat(result).containsExactly(new PostedGame("b"));
            assertThat(requestedIds(request.getValue())).containsExactlyInAnyOrder("a", "b");
        }

        @Test
        void findAllById_duplicateIds_requestsEachKeyOnce() {
            var request = ArgumentCaptor.forClass(BatchGetItemRequest.class);
            stubBatchPaginator();
            when(dynamoDbClient.batchGetItem(request.capture())).thenReturn(found());

            repository.findAllById(List.of("a", "a", "b", "a"));

            assertThat(requestedIds(request.getValue())).containsExactlyInAnyOrder("a", "b");
        }

        @ParameterizedTest(name = "{0} ids use {1} batch(es)")
        @CsvSource({"1, 1", "99, 1", "100, 1", "101, 2", "200, 2", "201, 3"})
        void findAllById_manyIds_splitsIntoBatchesOfAtMostOneHundred(int idCount, int batchCount) {
            var requests = ArgumentCaptor.forClass(BatchGetItemRequest.class);
            stubBatchPaginator();
            when(dynamoDbClient.batchGetItem(requests.capture())).thenReturn(found());

            repository.findAllById(ids(idCount));

            assertThat(requests.getAllValues())
                .hasSize(batchCount)
                .allSatisfy(r -> assertThat(requestedIds(r)).hasSizeLessThanOrEqualTo(100));
            assertThat(requests.getAllValues())
                .flatExtracting(PostedGameRepositoryTest::requestedIds)
                .containsExactlyInAnyOrderElementsOf(ids(idCount));
        }

        @Test
        void findAllById_severalBatches_combinesResults() {
            stubBatchPaginator();
            when(dynamoDbClient.batchGetItem(any(BatchGetItemRequest.class)))
                .thenReturn(found("game-0"), found("game-100"));

            List<PostedGame> result = repository.findAllById(ids(101));

            assertThat(result).containsExactly(new PostedGame("game-0"), new PostedGame("game-100"));
        }

        @Test
        void findAllById_unprocessedKeys_requestsThemAgain() {
            var unprocessed = KeysAndAttributes.builder()
                                               .keys(List.of(key("b")))
                                               .build();
            var partial = found("a").toBuilder()
                                    .unprocessedKeys(Map.of(TABLE, unprocessed))
                                    .build();
            stubBatchPaginator();
            when(dynamoDbClient.batchGetItem(any(BatchGetItemRequest.class))).thenReturn(partial, found("b"));

            List<PostedGame> result = repository.findAllById(List.of("a", "b"));

            assertThat(result).containsExactly(new PostedGame("a"), new PostedGame("b"));
            verify(dynamoDbClient, times(2)).batchGetItem(any(BatchGetItemRequest.class));
        }

        @Test
        void findAllById_empty_returnsEmptyListWithoutCallingDynamo() {
            List<PostedGame> result = repository.findAllById(List.of());

            assertThat(result).isEmpty();
            verifyNoInteractions(dynamoDbClient);
        }

        @Test
        void findAllById_null_throwsWithoutCallingDynamo() {
            assertThatThrownBy(() -> repository.findAllById(null)).isInstanceOf(NullPointerException.class);

            verifyNoInteractions(dynamoDbClient);
        }

        @Test
        void findAllById_nullElement_throwsWithoutCallingDynamo() {
            assertThatThrownBy(() -> repository.findAllById(Arrays.asList("a", null)))
                .isInstanceOf(NullPointerException.class);

            verifyNoInteractions(dynamoDbClient);
        }
    }
}
