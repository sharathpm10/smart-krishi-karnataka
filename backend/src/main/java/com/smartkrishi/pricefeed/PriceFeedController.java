package com.smartkrishi.pricefeed;

import com.smartkrishi.auth.CurrentUser;
import com.smartkrishi.pricefeed.PriceFeedService.Alias;
import com.smartkrishi.pricefeed.PriceFeedService.AliasRequest;
import com.smartkrishi.pricefeed.PriceFeedService.Run;
import com.smartkrishi.pricefeed.PriceFeedService.Status;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Admin only (/api/admin/**).
 * GET    /api/admin/price-feed                 status, last runs, names not matched yet
 * POST   /api/admin/price-feed/run             import now
 * POST   /api/admin/price-feed/aliases         {kind, externalName, targetId | ignore:true}
 * DELETE /api/admin/price-feed/aliases/{id}
 * The API key itself is never sent to the browser; only whether one is set.
 */
@RestController
@RequestMapping("/api/admin/price-feed")
public class PriceFeedController {

    private final PriceFeedService feed;

    public PriceFeedController(PriceFeedService feed) {
        this.feed = feed;
    }

    @GetMapping
    public Status status() {
        return feed.status();
    }

    @PostMapping("/run")
    public Run run() {
        return feed.runNow(CurrentUser.id());
    }

    @PostMapping("/aliases")
    @ResponseStatus(HttpStatus.CREATED)
    public Alias addAlias(@RequestBody AliasRequest request) {
        return feed.addAlias(request, CurrentUser.id());
    }

    @DeleteMapping("/aliases/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteAlias(@PathVariable long id) {
        feed.deleteAlias(id, CurrentUser.id());
    }
}
