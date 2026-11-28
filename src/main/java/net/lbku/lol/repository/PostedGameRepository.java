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

import java.util.Collection;
import java.util.List;
import java.util.Objects;

@Repository
@NullMarked
public final class PostedGameRepository {
    private static final int READ_BATCH_SIZE = 100;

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

        List<String> distinctIds = List.copyOf(ids)
                                       .stream()
                                       .distinct()
                                       .toList();

        return ListUtils.partition(distinctIds, READ_BATCH_SIZE)
                        .stream()
                        .map(this::findBatch)
                        .flatMap(List::stream)
                        .toList();
    }

    private List<PostedGame> findBatch(List<String> ids) {
        var builder = ReadBatch.builder(PostedGame.class)
                               .mappedTableResource(this.postedGames);

        ids.stream()
           .map(id -> Key.builder().partitionValue(id).build())
           .forEach(builder::addGetItem);

        ReadBatch readBatch = builder.build();

        var request = BatchGetItemEnhancedRequest.builder()
                                                 .readBatches(readBatch)
                                                 .build();

        return this.dynamoDbClient.batchGetItem(request)
                                  .resultsForTable(this.postedGames)
                                  .stream()
                                  .toList();
    }
}
