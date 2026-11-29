plugins {
    id("java-conventions")
    application
}

dependencies {
    // only for jakarta.inject.Provider in JakartaProviderCommandManager
    implementation("jakarta.inject:jakarta.inject-api:2.0.1")
}

application {
    mainClass.set("dev.shermuhammad.ioc.App")
}
