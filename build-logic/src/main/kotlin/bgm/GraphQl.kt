package bgm

import com.apollographql.apollo.gradle.api.ApolloExtension
import com.apollographql.apollo.gradle.api.Service
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure

private val stringScalars = listOf(
    "URI", "HTML", "GitObjectID", "GitRefname", "GitTimestamp", "GitSSHRemote",
    "Date", "Base64String", "X509Certificate", "BigInt",
)

private fun Service.mapGitHubScalars() {
    stringScalars.forEach { mapScalarToKotlinString(it) }
    listOf("DateTime", "PreciseDateTime").forEach {
        mapScalar(it, "kotlin.time.Instant", "$BASE_PACKAGE.core.network.InstantAdapter")
    }
}

/** Holds GitHub's public GraphQL schema and generates its enums and input types for all features. */
class GraphQlSchemaPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply("com.apollographql.apollo")
        extensions.configure<ApolloExtension> {
            service("github") {
                packageName.set("$modulePackage.graphql")
                generateApolloMetadata.set(true)
                // Features are siblings, so the types they share have to be generated here.
                alwaysGenerateTypesMatching.set(listOf(".*"))
                mapGitHubScalars()
            }
        }
    }
}

/**
 * Generates Kotlin from the `.graphql` files in `src/commonMain/graphql`, checked against GitHub's public schema.
 * The schema itself lives in `:core:network`. Fragments of the [fragmentModules] can be used too.
 */
internal fun Project.applyGraphQl(vararg fragmentModules: String) {
    pluginManager.apply("com.apollographql.apollo")
    extensions.configure<ApolloExtension> {
        service("github") {
            packageName.set("$modulePackage.graphql")
            // Nullable variables are plain nullable parameters.
            generateOptionalOperationVariables.set(false)
            // Lets modules further down reuse fragments, see core:conversation.
            generateApolloMetadata.set(true)
            dependsOn(project(":core:network"))
            fragmentModules.forEach { dependsOn(project(it)) }
        }
    }
}

class GraphQlPlugin : Plugin<Project> {
    override fun apply(target: Project) = target.applyGraphQl()
}
