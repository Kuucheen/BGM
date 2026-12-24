plugins {
    id("bgm.feature")
}

kotlin {
    android {
        // The library calls libsodium through JNA, which looks classes up by name.
        optimization { consumerKeepRules.apply { publish = true; file("consumer-rules.pro") } }
    }
    sourceSets.commonMain.dependencies {
        // Sealed boxes, the only encryption GitHub accepts for secrets.
        implementation("com.ionspin.kotlin:multiplatform-crypto-libsodium-bindings:0.9.6")
    }
}
