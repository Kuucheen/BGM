package io.github.kuucheen.bettergithub.feature.auth

/** The OAuth app behind "Sign in with GitHub". The app overrides this; without a [clientId] only tokens can be used. */
class OAuthConfig(val clientId: String)
