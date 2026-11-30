plugins {
    id("java-conventions")
    application
}

dependencies {
    // only for @PostConstruct / @PreDestroy (Spring 7 targets Jakarta EE 11, i.e. annotation-api 3.0)
    implementation("jakarta.annotation:jakarta.annotation-api:3.0.0")
}

application {
    mainClass.set("dev.shermuhammad.ioc.App")
}
