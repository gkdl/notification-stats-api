package com.example.notificationstats

import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import

/**
 * 실제 MySQL(Testcontainers)에 붙는 통합 테스트에 붙인다.
 */
@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.RUNTIME)
@SpringBootTest
@Import(TestcontainersConfiguration::class)
annotation class IntegrationTest
