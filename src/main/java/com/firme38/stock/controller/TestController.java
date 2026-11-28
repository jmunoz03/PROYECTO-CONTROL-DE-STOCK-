package com.firme38.stock.controller;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class TestController {

    @GetMapping("/")
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public String inicio() {
        return "Firme38 Stock funcionando correctamente 🚀";
    }
}