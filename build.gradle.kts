plugins {
    java
}

subprojects {
    apply(plugin = "java")

    group = "com.flamingo"
    version = "0.1.0"

    repositories {
        mavenCentral()
    }
}
