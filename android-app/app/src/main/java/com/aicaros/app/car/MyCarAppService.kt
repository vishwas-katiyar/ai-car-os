package com.aicaros.app.car

import androidx.car.app.CarAppService
import androidx.car.app.Session
import androidx.car.app.validation.HostValidator

class MyCarAppService : CarAppService() {
    override fun createHostValidator(): HostValidator {
        // Allows testing on Desktop Head Unit (DHU) and Android Auto Developer Mode.
        // Restrict to ALLOW_ALL_HOSTS_VALIDATOR only for dev/testing builds.
        return HostValidator.ALLOW_ALL_HOSTS_VALIDATOR
    }

    override fun onCreateSession(): Session {
        return CarSession()
    }
}
