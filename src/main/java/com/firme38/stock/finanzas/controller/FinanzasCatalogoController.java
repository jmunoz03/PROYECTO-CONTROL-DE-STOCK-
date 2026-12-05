package com.firme38.stock.finanzas.controller;

import com.firme38.stock.finanzas.dto.FinanzasDtos.*;
import com.firme38.stock.finanzas.service.FinanzasCatalogoService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Catalogos de solo lectura para las pantallas de finanzas.
 */
@RestController
@RequestMapping("/api/finanzas/catalogos")
public class FinanzasCatalogoController {

    private static final String LECTURA = "hasAnyRole('ADMINISTRADOR','CONSULTA','ENCARGADOSTOCK')";

    private final FinanzasCatalogoService service;

    public FinanzasCatalogoController(FinanzasCatalogoService service) {
        this.service = service;
    }

    @GetMapping("/cuentas")
    @PreAuthorize(LECTURA)
    public List<CuentaResumenDTO> cuentas() {
        return service.cuentas();
    }

    @GetMapping("/medios-pago")
    @PreAuthorize(LECTURA)
    public List<MedioPagoResumenDTO> mediosPago() {
        return service.mediosPago();
    }

    @GetMapping("/proveedores")
    @PreAuthorize(LECTURA)
    public List<ProveedorResumenDTO> proveedores() {
        return service.proveedores();
    }
}
