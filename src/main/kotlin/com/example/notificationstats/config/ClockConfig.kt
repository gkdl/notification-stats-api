package com.example.notificationstats.config

import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import java.time.Clock

/**
 * 현재 시각은 항상 Clock으로 얻는다. 테스트에서는 고정된 Clock으로 바꿔 끼운다.
 */
@Configuration(proxyBeanMethods = false)
class ClockConfig {

    @Bean
    fun clock(): Clock = Clock.systemUTC()
}
