package com.smartkrishi.trade;

import com.smartkrishi.trade.TradeDtos.CancelRequest;
import com.smartkrishi.trade.TradeDtos.CreateListingRequest;
import com.smartkrishi.trade.TradeDtos.ListingDto;
import com.smartkrishi.trade.TradeDtos.OfferDto;
import com.smartkrishi.trade.TradeDtos.OfferRequest;
import com.smartkrishi.trade.TradeDtos.OrderDto;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * FARMER   POST /api/farmer/listings                   create a listing
 * FARMER   GET  /api/farmer/listings                   my listings
 * FARMER   POST /api/farmer/listings/{id}/withdraw     withdraw (closes its open offers)
 * BUYER    GET  /api/buyer/listings?cropId&districtId  browse open listings
 * BUYER    POST /api/buyer/listings/{id}/offers        make an offer
 * both     GET  /api/offers                            my negotiations
 * both     POST /api/offers/{id}/counter|accept|reject   answer when it is my turn
 * BUYER    POST /api/offers/{id}/withdraw              withdraw my offer
 * both     GET  /api/orders, /api/orders/{id}          my orders (with the other side's phone)
 * both     POST /api/orders/{id}/cancel                cancel before pickup
 * BUYER    POST /api/orders/{id}/delivered             confirm the crop arrived
 */
@RestController
public class TradeController {

    private final ListingService listings;
    private final OfferService offers;
    private final OrderService orders;

    public TradeController(ListingService listings, OfferService offers, OrderService orders) {
        this.listings = listings;
        this.offers = offers;
        this.orders = orders;
    }

    @PostMapping("/api/farmer/listings")
    @ResponseStatus(HttpStatus.CREATED)
    public ListingDto createListing(@Valid @RequestBody CreateListingRequest req, HttpServletRequest http) {
        return listings.create(req, http);
    }

    @GetMapping("/api/farmer/listings")
    public List<ListingDto> myListings() {
        return listings.mine();
    }

    @PostMapping("/api/farmer/listings/{id}/withdraw")
    public ListingDto withdrawListing(@PathVariable long id, HttpServletRequest http) {
        return listings.withdraw(id, http);
    }

    @GetMapping("/api/buyer/listings")
    public List<ListingDto> browse(@RequestParam(required = false) Long cropId,
                                   @RequestParam(required = false) Long districtId) {
        return listings.browse(cropId, districtId);
    }

    @PostMapping("/api/buyer/listings/{id}/offers")
    @ResponseStatus(HttpStatus.CREATED)
    public OfferDto makeOffer(@PathVariable long id, @Valid @RequestBody OfferRequest req, HttpServletRequest http) {
        return offers.create(id, req, http);
    }

    @GetMapping("/api/offers")
    public List<OfferDto> myOffers() {
        return offers.mine();
    }

    @PostMapping("/api/offers/{id}/counter")
    public OfferDto counter(@PathVariable long id, @Valid @RequestBody OfferRequest req, HttpServletRequest http) {
        return offers.counter(id, req, http);
    }

    @PostMapping("/api/offers/{id}/accept")
    public OfferDto accept(@PathVariable long id, HttpServletRequest http) {
        return offers.accept(id, http);
    }

    @PostMapping("/api/offers/{id}/reject")
    public OfferDto reject(@PathVariable long id, HttpServletRequest http) {
        return offers.reject(id, http);
    }

    @PostMapping("/api/offers/{id}/withdraw")
    public OfferDto withdrawOffer(@PathVariable long id, HttpServletRequest http) {
        return offers.withdraw(id, http);
    }

    @GetMapping("/api/orders")
    public List<OrderDto> myOrders() {
        return orders.mine();
    }

    @GetMapping("/api/orders/{id}")
    public OrderDto order(@PathVariable long id) {
        return orders.get(id);
    }

    @PostMapping("/api/orders/{id}/cancel")
    public OrderDto cancel(@PathVariable long id, @Valid @RequestBody(required = false) CancelRequest req,
                           HttpServletRequest http) {
        return orders.cancel(id, req == null ? null : req.reason(), http);
    }

    @PostMapping("/api/orders/{id}/delivered")
    public OrderDto delivered(@PathVariable long id, HttpServletRequest http) {
        return orders.markDelivered(id, http);
    }
}
