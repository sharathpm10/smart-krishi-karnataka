package com.smartkrishi.speech;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Settings under "app.speech." in application.yml: the OPTIONAL Kannada voice from Microsoft Azure Speech.
 * It is used only when the user's own device has no Kannada voice.
 *
 * @param azureKey       Azure Speech resource key. SECRET: only in .env (AZURE_SPEECH_KEY), never in code or chat.
 *                       Empty = the cloud voice is off and the app uses only the device's own voices.
 * @param azureRegion    the region of the Azure Speech resource, e.g. centralindia
 * @param voice          the Azure neural voice, kn-IN-SapnaNeural (female) or kn-IN-GaganNeural (male)
 * @param baseUrl        empty = https://{region}.tts.speech.microsoft.com (tests point this at a fake local server)
 * @param maxChars       longest text sent in one request
 * @param perUserPerHour requests one user may make per hour (protects the free monthly quota)
 * @param timeoutSeconds how long to wait for Azure
 */
@ConfigurationProperties(prefix = "app.speech")
public record SpeechProperties(String azureKey, String azureRegion, String voice, String baseUrl, int maxChars,
                               int perUserPerHour, int timeoutSeconds) {

    public boolean cloudConfigured() {
        return azureKey != null && !azureKey.isBlank() && azureRegion != null && !azureRegion.isBlank();
    }

    public String endpoint() {
        String base = baseUrl == null || baseUrl.isBlank()
                ? "https://" + azureRegion.trim() + ".tts.speech.microsoft.com" : baseUrl.trim();
        return base.replaceAll("/+$", "") + "/cognitiveservices/v1";
    }
}
