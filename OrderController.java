package kg.tickets.controller;

import kg.tickets.dto.BuyResponse;
import kg.tickets.model.Order;
import kg.tickets.service.AuthService;
import kg.tickets.service.OrderService;
import org.springframework.http.HttpStatus;
import java.util.List;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class OrderController {
    private final OrderService orders;
    private final AuthService auth;

    public OrderController(OrderService orders, AuthService auth) {
        this.orders = orders;
        this.auth = auth;
    }

    @PostMapping("/listings/{id}/buy")
    @ResponseStatus(HttpStatus.CREATED)
    public BuyResponse buy(@RequestHeader(value = "Authorization", required = false) String header, @PathVariable long id) {
        return orders.buy(auth.requireUser(header), id);
    }

    @GetMapping("/my/orders")
    public List<Order> mine(@RequestHeader(value = "Authorization", required = false) String header) {
        return orders.mine(auth.requireUser(header));
    }
}
