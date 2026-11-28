package net.lbku.aws.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.jspecify.annotations.NullMarked;

import java.util.Objects;

@JsonIgnoreProperties(ignoreUnknown = true)
@NullMarked
public record AppSecret(
    RollbarSecret rollbar,
    DiscordSecret discord
) {
    public AppSecret {
        Objects.requireNonNull(rollbar);
        Objects.requireNonNull(discord);
    }

    public record RollbarSecret(String accessToken) {
        public RollbarSecret {
            Objects.requireNonNull(accessToken);
        }

        @Override
        public String toString() {
            return "RollbarSecret{accessToken=***}";
        }
    }

    public record DiscordSecret(String webhookUrl) {
        public DiscordSecret {
            Objects.requireNonNull(webhookUrl);
        }

        @Override
        public String toString() {
            return "DiscordSecret{webhookUrl=***}";
        }
    }
}
