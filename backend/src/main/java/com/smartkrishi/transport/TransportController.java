package com.smartkrishi.transport;

import com.smartkrishi.trade.OrderService;
import com.smartkrishi.trade.TradeDtos.OrderDto;
import com.smartkrishi.transport.TransportDtos.AcceptRequest;
import com.smartkrishi.transport.TransportDtos.TransportDto;
import com.smartkrishi.transport.TransportDtos.TransportRequestBody;
import com.smartkrishi.transport.TransportDtos.VehicleDto;
import com.smartkrishi.transport.TransportDtos.VehicleRequest;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * farmer/buyer  POST /api/orders/{id}/transport               request a vehicle (fare fixed now)
 * farmer/buyer  POST /api/transport-requests/{id}/cancel       cancel before pickup
 * TRANSPORTER   GET/POST /api/transport/vehicles               my vehicles
 * TRANSPORTER   GET  /api/transport/requests/open              open trips (verified transporters only)
 * TRANSPORTER   POST /api/transport/requests/{id}/accept       take a trip with one of my vehicles
 * TRANSPORTER   GET  /api/transport/jobs                       my trips, with contacts and map link
 * TRANSPORTER   POST /api/transport/jobs/{id}/picked-up|delivered
 */
@RestController
public class TransportController {

    private final TransportService service;
    private final OrderService orders;

    public TransportController(TransportService service, OrderService orders) {
        this.service = service;
        this.orders = orders;
    }

    @PostMapping("/api/orders/{id}/transport")
    @ResponseStatus(HttpStatus.CREATED)
    public OrderDto request(@PathVariable long id, @Valid @RequestBody TransportRequestBody req, HttpServletRequest http) {
        service.request(id, req, http);
        return orders.get(id);
    }

    @PostMapping("/api/transport-requests/{id}/cancel")
    public void cancel(@PathVariable long id, HttpServletRequest http) {
        service.cancel(id, http);
    }

    @GetMapping("/api/transport/vehicles")
    public List<VehicleDto> vehicles() {
        return service.myVehicles();
    }

    @PostMapping("/api/transport/vehicles")
    @ResponseStatus(HttpStatus.CREATED)
    public VehicleDto addVehicle(@Valid @RequestBody VehicleRequest req, HttpServletRequest http) {
        return service.addVehicle(req, http);
    }

    @GetMapping("/api/transport/requests/open")
    public List<TransportDto> open() {
        return service.openRequests();
    }

    @PostMapping("/api/transport/requests/{id}/accept")
    public TransportDto accept(@PathVariable long id, @Valid @RequestBody AcceptRequest req, HttpServletRequest http) {
        return service.accept(id, req.vehicleId(), http);
    }

    @GetMapping("/api/transport/jobs")
    public List<TransportDto> jobs() {
        return service.myJobs();
    }

    @PostMapping("/api/transport/jobs/{id}/picked-up")
    public TransportDto pickedUp(@PathVariable long id, HttpServletRequest http) {
        return service.advance(id, "PICKED_UP", http);
    }

    @PostMapping("/api/transport/jobs/{id}/delivered")
    public TransportDto delivered(@PathVariable long id, HttpServletRequest http) {
        return service.advance(id, "DELIVERED", http);
    }
}
