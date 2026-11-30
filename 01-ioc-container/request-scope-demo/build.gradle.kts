plugins {
    id("java-conventions")
    application
}

dependencies {
    // Spring Boot 4.2.0 is the Boot line built on Spring Framework 7.1.0 (the version in buildSrc).
    // The BOM aligns every Boot module, Tomcat, Jackson and the test libraries with it.
    implementation(platform("org.springframework.boot:spring-boot-dependencies:4.2.0"))
    // Spring MVC + embedded Tomcat + Jackson: the web-aware context that registers the request scope.
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    // spring-test (MockMvc, MockHttpServletRequest), @SpringBootTest and @AutoConfigureMockMvc.
    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
}

application {
    mainClass.set("dev.shermuhammad.ioc.App")
}
