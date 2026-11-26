package net.lbku.lol.repository;

import net.lbku.lol.model.PostedGame;
import org.apache.commons.collections4.ListUtils;
import org.jspecify.annotations.NullMarked;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Repository;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedClient;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbTable;
import software.amazon.awssdk.enhanced.dynamodb.Key;
import software.amazon.awssdk.enhanced.dynamodb.TableSchema;
import software.amazon.awssdk.enhanced.dynamodb.model.BatchGetItemEnhancedRequest;
import software.amazon.awssdk.enhanced.dynamodb.model.ReadBatch;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;

@Repository
@NullMarked
public final class PostedGameRepository {
    private static final int READ_BATCH_SIZE = 100;

    private static final int MAX_ATTEMPTS = 3;
    private static final long MAX_DELAY_MS = 10_000;
    private static final long BASE_DELAY_MS = 1_000;
    private static final long MULTIPLIER = 2;

    private final DynamoDbEnhancedClient dynamoDbClient;
    private final DynamoDbTable<PostedGame> postedGames;

    @Autowired
    public PostedGameRepository(
        DynamoDbEnhancedClient dynamoDbClient,
        @Value("${app.aws.dynamodb.tables.posted-games}") String tableName
    ) {
        var tableSchema = TableSchema.fromImmutableClass(PostedGame.class);

        this.dynamoDbClient = dynamoDbClient;
        this.postedGames = dynamoDbClient.table(tableName, tableSchema);
    }

    public void save(PostedGame postedGame) {
        Objects.requireNonNull(postedGame);

        this.postedGames.putItem(postedGame);
    }

    public List<PostedGame> findAllById(Collection<String> ids) {
        Objects.requireNonNull(ids);

        List<String> copy = List.copyOf(ids);

        List<List<String>> partitions = ListUtils.partition(copy, READ_BATCH_SIZE);

        var postedGames = new ArrayList<PostedGame>();

        for (List<String> partition : partitions) {
            List<Key> keys = partition.stream()
                                      .map(id -> Key.builder().partitionValue(id).build())
                                      .toList();

            BatchGetItemResult result = this.getResult(keys);

            postedGames.addAll(result.batch);

            if (!result.unprocessedKeys.isEmpty()) {
                List<PostedGame> retriedGames = this.retryUnprocessedKeys(result.unprocessedKeys);

                postedGames.addAll(retriedGames);
            }
        }

        return List.copyOf(postedGames);
    }

    private BatchGetItemResult getResult(List<Key> keys) {
        var builder = ReadBatch.builder(PostedGame.class)
                               .mappedTableResource(this.postedGames);

        keys.forEach(builder::addGetItem);

        ReadBatch readBatch = builder.build();

        var request = BatchGetItemEnhancedRequest.builder()
                                                 .readBatches(readBatch)
                                                 .build();

        var results = this.dynamoDbClient.batchGetItem(request);

        List<PostedGame> batch = results.resultsForTable(this.postedGames)
                                        .stream()
                                        .toList();

        List<Key> unprocessedKeys = results.stream()
                                           .map(page -> page.unprocessedKeysForTable(this.postedGames))
                                           .flatMap(List::stream)
                                           .toList();

        return new BatchGetItemResult(batch, unprocessedKeys);
    }

    private List<PostedGame> retryUnprocessedKeys(List<Key> unprocessedKeys) {
        List<Key> remainingKeys = new ArrayList<>(unprocessedKeys);

        int attempt = 0;

        var postedGames = new ArrayList<PostedGame>();

        while (!remainingKeys.isEmpty() && attempt < MAX_ATTEMPTS) {
            long backoffDelay = BASE_DELAY_MS + Math.powExact(MULTIPLIER, attempt);

            long delay = Math.min(backoffDelay, MAX_DELAY_MS);

            try {
                //noinspection BusyWait
                Thread.sleep(delay);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();

                throw new RuntimeException(e);
            }

            BatchGetItemResult result = this.getResult(remainingKeys);

            postedGames.addAll(result.batch);

            remainingKeys = result.unprocessedKeys;

            attempt++;
        }

        if (!remainingKeys.isEmpty()) {
            throw new IllegalStateException(
                "BatchGetItem unprocessed key retries exceeded %d attempts".formatted(MAX_ATTEMPTS));
        }

        return postedGames;
    }

    private record BatchGetItemResult(
        List<PostedGame> batch,
        List<Key> unprocessedKeys
    ) {}
}
