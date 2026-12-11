package com.brewdeck.brewdeck_api.auth;

/** {@code open}: anyone can sign up in this environment (flag {@code auth-registration}). */
public record RegistrationStatusResponse(boolean open) {}
