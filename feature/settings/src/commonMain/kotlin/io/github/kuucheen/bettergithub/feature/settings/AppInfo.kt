package io.github.kuucheen.bettergithub.feature.settings

/**
 * What only the installed app knows. Each platform overrides this.
 *
 * [openLinkSettings] opens the system settings that decide which links this app handles, if there are any.
 */
class AppInfo(val version: String, val openLinkSettings: (() -> Unit)? = null)
