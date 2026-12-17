package kg.tickets.controller;

import kg.tickets.dto.*;
import kg.tickets.service.AuthService;
import kg.tickets.service.ListingService;
import org.springframework.http.HttpStatus;
import java.util.List;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class ListingController {
    private final ListingService listings;
    private final AuthService auth;

    public ListingController(ListingService listings, AuthService auth) {
        this.listings = listings;
        this.auth = auth;
    }

    /** Spring сам заполняет ListingFilter из параметров адреса. */
    @GetMapping("/listings")
    public List<ListingResponse> search(ListingFilter filter) {
        return listings.search(filter);
    }

    @GetMapping("/listings/{id}")
    public ListingResponse one(@PathVariable long id) {
        return listings.one(id);
    }

    @GetMapping("/my/listings")
    public List<ListingResponse> mine(@RequestHeader(value = "Authorization", required = false) String header) {
        return listings.mine(auth.requireUser(header));
    }

    @PostMapping("/listings")
    @ResponseStatus(HttpStatus.CREATED)
    public CreatedListingResponse create(@RequestHeader(value = "Authorization", required = false) String header, @RequestBody ListingRequest request) {
        return listings.create(auth.requireUser(header), request);
    }

    @PutMapping("/listings/{id}")
    public MessageResponse update(@RequestHeader(value = "Authorization", required = false) String header, @PathVariable long id, @RequestBody ListingRequest request) {
        listings.update(auth.requireUser(header), id, request);
        return new MessageResponse("Объявление изменено");
    }

    @DeleteMapping("/listings/{id}")
    public MessageResponse delete(@RequestHeader(value = "Authorization", required = false) String header, @PathVariable long id) {
        listings.delete(auth.requireUser(header), id);
        return new MessageResponse("Объявление удалено");
    }
}
