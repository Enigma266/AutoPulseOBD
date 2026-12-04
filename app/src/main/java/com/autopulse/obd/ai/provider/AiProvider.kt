package com.autopulse.obd.ai.provider

import com.autopulse.obd.ai.AiProviderConfig
import com.autopulse.obd.ai.DiagnosisAnalysis
import com.autopulse.obd.ai.DiagnosisRequestPayload
import com.autopulse.obd.ai.RemoteConfig

interface AiProvider {
    suspend fun analyze(
        config: AiProviderConfig,
        apiKey: String,
        payload: DiagnosisRequestPayload,
        remoteConfig: RemoteConfig,
        language: String,
    ): DiagnosisAnalysis
}
