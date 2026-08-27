package com.firme38.stock.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class TestController {

    @GetMapping("/")
    public String inicio() {
        return "Firme38 Stock funcionando correctamente 🚀";
    }
}