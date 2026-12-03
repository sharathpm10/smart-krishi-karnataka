package com.smartkrishi.speech;

import com.smartkrishi.auth.CurrentUser;
import java.util.Map;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * GET  /api/speech/status   is the online Kannada voice set up? (any logged-in user)
 * POST /api/speech/kannada  {"text": "..."} -> audio/mpeg (any logged-in user)
 */
@RestController
public class SpeechController {

    public record SpeakRequest(String text) {
    }

    private final SpeechService speech;

    public SpeechController(SpeechService speech) {
        this.speech = speech;
    }

    @GetMapping("/api/speech/status")
    public Map<String, Object> status() {
        return Map.of("kannadaCloud", speech.available(), "provider", "Microsoft Azure Speech",
                "voice", speech.available() ? speech.voice() : "");
    }

    @PostMapping("/api/speech/kannada")
    public ResponseEntity<byte[]> kannada(@RequestBody SpeakRequest req) {
        byte[] audio = speech.kannada(CurrentUser.id(), req == null ? null : req.text());
        return ResponseEntity.ok().contentType(MediaType.parseMediaType("audio/mpeg"))
                .cacheControl(CacheControl.noStore()).body(audio);
    }
}
