plugins {
    `kotlin-dsl`
}

dependencies {
    implementation(libs.plugin.android)
    implementation(libs.plugin.kotlin)
    implementation(libs.plugin.kotlin.compose)
    implementation(libs.plugin.kotlin.serialization)
    implementation(libs.plugin.compose)
    implementation(libs.plugin.apollo)
}

gradlePlugin {
    plugins {
        register("kmpLibrary") {
            id = "bgm.kmp.library"
            implementationClass = "bgm.KmpLibraryPlugin"
        }
        register("kmpCompose") {
            id = "bgm.kmp.compose"
            implementationClass = "bgm.KmpComposePlugin"
        }
        register("androidApplication") {
            id = "bgm.android.application"
            implementationClass = "bgm.AndroidApplicationPlugin"
        }
        register("graphqlSchema") {
            id = "bgm.graphql.schema"
            implementationClass = "bgm.GraphQlSchemaPlugin"
        }
        register("graphql") {
            id = "bgm.graphql"
            implementationClass = "bgm.GraphQlPlugin"
        }
        register("feature") {
            id = "bgm.feature"
            implementationClass = "bgm.FeaturePlugin"
        }
        register("conversationFeature") {
            id = "bgm.feature.conversation"
            implementationClass = "bgm.ConversationFeaturePlugin"
        }
    }
}
