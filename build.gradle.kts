import org.springframework.boot.gradle.tasks.run.BootRun

plugins {
    kotlin("jvm") version "2.2.20"
    kotlin("plugin.spring") version "2.2.20"
    kotlin("plugin.jpa") version "2.2.20" // @Entity 클래스에 JPA가 쓰는 기본 생성자를 만들어 준다.
    id("org.springframework.boot") version "3.5.7"
    id("io.spring.dependency-management") version "1.1.7"
}

group = "com.example"
version = "0.0.1-SNAPSHOT"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(21)
    }
}

repositories {
    mavenCentral()
}

dependencies {
    implementation("org.springframework.boot:spring-boot-starter-web")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    // data-jpa에 jdbc 스타터가 포함돼 있어 upsert·집계용 JdbcClient도 그대로 쓸 수 있다.
    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
    implementation("com.fasterxml.jackson.module:jackson-module-kotlin")
    implementation("org.jetbrains.kotlin:kotlin-reflect")
    implementation("org.flywaydb:flyway-core")
    implementation("org.flywaydb:flyway-mysql")
    runtimeOnly("com.mysql:mysql-connector-j")

    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation("org.springframework.boot:spring-boot-testcontainers")
    testImplementation("org.jetbrains.kotlin:kotlin-test-junit5")
    testImplementation("org.testcontainers:junit-jupiter")
    testImplementation("org.testcontainers:mysql")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

// Kotlin 클래스는 기본이 final이라 Hibernate 지연 로딩 프록시를 만들 수 없다. 엔티티만 open으로 연다.
allOpen {
    annotation("jakarta.persistence.Entity")
    annotation("jakarta.persistence.MappedSuperclass")
    annotation("jakarta.persistence.Embeddable")
}

kotlin {
    compilerOptions {
        freeCompilerArgs.addAll("-Xjsr305=strict")
    }
}

// 애플리케이션 기본 시간대는 UTC. 한국 시간 변환은 서비스 계층에서만 한다.
tasks.withType<Test> {
    useJUnitPlatform()
    if (name != "testOtherJvmTimeZone") jvmArgs("-Duser.timezone=UTC")
}

// 4단계: JVM 기본 시간대가 UTC도 한국도 아니어도(서머타임이 있는 뉴욕) 저장값과 집계가 같은지 확인한다.
// 실행: ./gradlew testOtherJvmTimeZone (check에도 포함)
val testOtherJvmTimeZone by tasks.registering(Test::class) {
    description = "JVM 기본 시간대를 America/New_York으로 바꿔 시간 관련 테스트를 다시 돌린다."
    group = "verification"
    testClassesDirs = sourceSets["test"].output.classesDirs
    classpath = sourceSets["test"].runtimeClasspath
    jvmArgs("-Duser.timezone=America/New_York")
    filter {
        includeTestsMatching("*KstDateBoundaryTest")
        includeTestsMatching("*SessionTimeZoneTest")
        includeTestsMatching("*JpaMappingTest")
        includeTestsMatching("*DbServerTimeZoneTest")
    }
    shouldRunAfter(tasks.test)
}

tasks.named("check") { dependsOn(testOtherJvmTimeZone) }

tasks.named<BootRun>("bootRun") {
    jvmArgs("-Duser.timezone=UTC")
}
