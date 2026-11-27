package net.lbku.lol.repository;

import net.lbku.lol.model.ChampionConfig;
import org.jspecify.annotations.NullMarked;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Repository;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedClient;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbTable;
import software.amazon.awssdk.enhanced.dynamodb.TableSchema;

import java.util.List;

@Repository
@NullMarked
public final class ChampionConfigRepository {
    private final DynamoDbTable<ChampionConfig> configs;

    @Autowired
    public ChampionConfigRepository(
        DynamoDbEnhancedClient dynamoDbClient,
        @Value("${app.aws.dynamodb.tables.champion-configurations}") String tableName
    ) {
        var tableSchema = TableSchema.fromImmutableClass(ChampionConfig.class);

        this.configs = dynamoDbClient.table(tableName, tableSchema);
    }

    public List<ChampionConfig> findAll() {
        return this.configs.scan()
                           .items()
                           .stream()
                           .toList();
    }
}
