package com.example.Lost.Found.controller;

import com.example.Lost.Found.dto.MatchResponse;
import com.example.Lost.Found.service.MatchService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/items")
@RequiredArgsConstructor
public class MatchController {
    private final MatchService matches;

    @GetMapping("/{id}/matches")
    public List<MatchResponse> matches(@AuthenticationPrincipal UserDetails me, @PathVariable Long id) {
        return matches.forItem(me.getUsername(), id);
    }
}
