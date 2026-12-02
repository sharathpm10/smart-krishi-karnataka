package com.smartkrishi.insights;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.Map;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * any user   GET /api/forecast?cropId&marketId&horizon=7   price forecast with backtest accuracy
 * ADMIN      GET /api/admin/anomalies?days=7                prices that look unusual
 * BUYER      GET /api/buyer/matches                         suggested listings with reasons
 * any user   POST /api/assistant/chat {message}             rule-based answers from the app's data
 */
@RestController
public class InsightsController {

    private final InsightsService insights;
    private final MatchService matches;
    private final AssistantService assistant;

    public record ChatRequest(@NotBlank(message = "REQUIRED") @Size(max = 300, message = "TOO_LONG") String message) {
    }

    public InsightsController(InsightsService insights, MatchService matches, AssistantService assistant) {
        this.insights = insights;
        this.matches = matches;
        this.assistant = assistant;
    }

    @PostMapping("/api/assistant/chat")
    public Map<String, Object> chat(@Valid @RequestBody ChatRequest req) {
        return assistant.answer(req.message());
    }

    @GetMapping("/api/forecast")
    public Map<String, Object> forecast(@RequestParam long cropId, @RequestParam long marketId,
                                        @RequestParam(defaultValue = "7") int horizon) {
        return insights.forecast(cropId, marketId, Math.max(1, Math.min(14, horizon)));
    }

    @GetMapping("/api/admin/anomalies")
    public Map<String, Object> anomalies(@RequestParam(defaultValue = "7") int days) {
        return insights.anomalies(Math.max(1, Math.min(60, days)));
    }

    @GetMapping("/api/buyer/matches")
    public Map<String, Object> matches() {
        return matches.forMe();
    }
}
