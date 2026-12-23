package io.github.carlosliszt.raven.domain.endpoint;

import io.github.carlosliszt.raven.domain.InvalidRequestException;

import java.net.URI;

public record EndpointUrl(String text, String host) {

    public static EndpointUrl parse(String text) {
        if (text == null) throw new InvalidRequestException("url is required");
        URI url;
        try {
            url = URI.create(text);
        } catch (IllegalArgumentException exception) {
            throw new InvalidRequestException("url is not valid");
        }
        boolean http = "http".equalsIgnoreCase(url.getScheme()) || "https".equalsIgnoreCase(url.getScheme());
        if (!http || url.getHost() == null || url.getUserInfo() != null) {
            throw new InvalidRequestException("url must be an http or https address without credentials");
        }
        return new EndpointUrl(text, url.getHost());
    }
}
