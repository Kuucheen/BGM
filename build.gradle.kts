plugins {
    base
}

tasks.register("compileIos") {
    group = "verification"
    description = "Compiles shared code for iOS (needs -Pbgm.enableIos=true)."
    dependsOn(subprojects.map { p -> p.tasks.matching { it.name == "compileKotlinIosArm64" } })
}
