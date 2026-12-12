plugins {
	java
	id("org.springframework.boot") version "4.2.0"
	id("io.spring.dependency-management") version "1.1.7"
}

group = "com.toss"
version = "0.0.1-SNAPSHOT"

java {
	toolchain {
		languageVersion = JavaLanguageVersion.of(25)
	}
}

repositories {
	mavenCentral()
}

dependencies {
	implementation("org.springframework.boot:spring-boot-starter-webmvc")
	implementation("org.springframework.boot:spring-boot-starter-jdbc")
	implementation("org.springframework.boot:spring-boot-starter-flyway")
	runtimeOnly("org.flywaydb:flyway-database-postgresql")
	runtimeOnly("org.postgresql:postgresql")
	runtimeOnly("com.h2database:h2")
	testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
	testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.withType<Test> {
	useJUnitPlatform()
}

tasks.processResources {
	from(layout.projectDirectory.dir("../frontend/dist")) {
		into("static")
	}
}

// Compile each inner layer with only its allowed dependencies.
val domainBoundary = tasks.register<JavaCompile>("domainBoundary") {
    options.compilerArgs.addAll(listOf("--limit-modules", "java.base"))
    source("src/main/java/com/toss/toy_project/domain")
    classpath = files()
    destinationDirectory.set(layout.buildDirectory.dir("boundaries/domain"))
}
val applicationBoundary = tasks.register<JavaCompile>("applicationBoundary") {
    options.compilerArgs.addAll(listOf("--limit-modules", "java.base"))
    source("src/main/java/com/toss/toy_project/application")
    classpath = files(domainBoundary.flatMap { it.destinationDirectory })
    destinationDirectory.set(layout.buildDirectory.dir("boundaries/application"))
}
tasks.check { dependsOn(applicationBoundary) }
