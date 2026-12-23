package com.example.tokencluster.api;

import com.example.tokencluster.api.dto.CreateTokenRequest;
import com.example.tokencluster.api.dto.LocalTokenRow;
import com.example.tokencluster.api.dto.PayRequest;
import com.example.tokencluster.api.dto.TokenRow;
import com.example.tokencluster.model.ProcessorResult;
import com.example.tokencluster.model.Token;
import com.example.tokencluster.model.TokenStatus;
import com.example.tokencluster.persistence.LocalTokenStore;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api")
public class TokenController {

    private final TokenService tokenService;
    private final LocalTokenStore localStore;

    public TokenController(TokenService tokenService, LocalTokenStore localStore) {
        this.tokenService = tokenService;
        this.localStore = localStore;
    }

    @GetMapping("/tokens")
    public List<TokenRow> list(@RequestParam(required = false) TokenStatus status) {
        return tokenService.list(status);
    }

    @GetMapping("/tokens/{key}")
    public TokenRow get(@PathVariable String key) {
        return tokenService.get(key);
    }

    @PostMapping("/tokens")
    @ResponseStatus(HttpStatus.CREATED)
    public Token create(@RequestBody CreateTokenRequest request) {
        return tokenService.create(request);
    }

    @PostMapping("/tokens/{key}/lock")
    public ProcessorResult lock(@PathVariable String key) {
        return tokenService.lock(key);
    }

    @PostMapping("/tokens/{key}/release")
    public ProcessorResult release(@PathVariable String key, @RequestParam(defaultValue = "false") boolean force) {
        return tokenService.release(key, force);
    }

    @PostMapping("/tokens/{key}/pay")
    public ProcessorResult pay(@PathVariable String key, @RequestBody(required = false) PayRequest request) {
        return tokenService.pay(key, request);
    }

    @PostMapping("/tokens/{key}/issue")
    public ProcessorResult issue(@PathVariable String key) {
        return tokenService.issue(key);
    }

    @PostMapping("/tokens/{key}/void")
    public ProcessorResult voidToken(@PathVariable String key) {
        return tokenService.voidToken(key);
    }

    /** This laptop's H2 copy, to compare with the cluster. Works even when the cluster refuses reads. */
    @GetMapping("/local-db/tokens")
    public List<LocalTokenRow> localTokens() {
        return localStore.findAll().stream()
                .map(e -> new LocalTokenRow(e.getTokenKey(), e.getStatus(), e.getVersion(), e.getTokenDate(), e.getSavedAt()))
                .toList();
    }
}
