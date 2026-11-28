package net.lbku.discord.dto;

import org.jspecify.annotations.NullMarked;

import java.util.Objects;

@NullMarked
public record PostContentRequest(String content) {
    public PostContentRequest {
        Objects.requireNonNull(content);
    }
}
