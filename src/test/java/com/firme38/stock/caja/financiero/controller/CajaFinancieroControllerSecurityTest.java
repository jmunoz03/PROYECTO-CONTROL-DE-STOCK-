package com.firme38.stock.caja.financiero.controller;

import com.firme38.stock.caja.financiero.CajaFinancieroNotFoundException;
import com.firme38.stock.caja.financiero.dto.CajaFinancieroDtos.*;
import com.firme38.stock.caja.financiero.service.CajaFinancieroService;
import com.firme38.stock.security.AuthUserService;
import com.firme38.stock.security.JwtService;
import com.firme38.stock.security.SecurityConfig;
import com.firme38.stock.security.UserPrincipal;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = CajaFinancieroController.class)
@Import(SecurityConfig.class)
class CajaFinancieroControllerSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private CajaFinancieroService service;

    @MockBean
    private JwtService jwtService;

    @MockBean
    private AuthUserService authUserService;

    private UsernamePasswordAuthenticationToken auth(int id, String rol) {
        UserPrincipal principal = new UserPrincipal(id, rol.toLowerCase(), "hash", "Test", "User",
                "test@firme38.local", rol, 1, true);
        return new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());
    }

    @Test
    void sinTokenDevuelve401() throws Exception {
        mockMvc.perform(get("/api/caja/financiero/cajas"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void vendedorPuedeListarCajas() throws Exception {
        when(service.listarCajas()).thenReturn(List.of());
        mockMvc.perform(get("/api/caja/financiero/cajas")
                        .with(authentication(auth(2, "VENDEDOR"))))
                .andExpect(status().isOk());
    }

    @Test
    void consultaNoPuedeVerResumenFinanciero() throws Exception {
        mockMvc.perform(get("/api/caja/financiero/resumen")
                        .with(authentication(auth(3, "CONSULTA"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void encargadoStockNoPuedeVerResumenFinanciero() throws Exception {
        mockMvc.perform(get("/api/caja/financiero/resumen")
                        .with(authentication(auth(4, "ENCARGADOSTOCK"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void vendedorNoPuedeRegistrarMovimientoManual() throws Exception {
        mockMvc.perform(post("/api/caja/financiero/movimientos")
                        .with(authentication(auth(2, "VENDEDOR")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"idCuentaFinanciera":1,"tipoMovimiento":"INGRESO","signo":1,
                                 "importe":100.00,"claveIdempotencia":"TEST-CAJA-102-UNIT-MOV-V"}
                                """))
                .andExpect(status().isForbidden());
    }

    @Test
    void administradorPuedeRegistrarMovimientoManual() throws Exception {
        when(service.registrarMovimiento(any(), eq(1)))
                .thenReturn(new OperacionResponse("MovimientoFinanciero", 10L, "Movimiento registrado."));
        mockMvc.perform(post("/api/caja/financiero/movimientos")
                        .with(authentication(auth(1, "ADMINISTRADOR")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"idCuentaFinanciera":1,"tipoMovimiento":"INGRESO","signo":1,
                                 "importe":100.00,"claveIdempotencia":"TEST-CAJA-102-UNIT-MOV-A"}
                                """))
                .andExpect(status().isOk());
    }

    @Test
    void vendedorNoPuedeRegistrarRetiro() throws Exception {
        mockMvc.perform(post("/api/caja/financiero/retiros")
                        .with(authentication(auth(2, "VENDEDOR")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"idSesionCaja":1,"importe":50.00,"claveIdempotencia":"TEST-CAJA-102-UNIT-RET-V"}
                                """))
                .andExpect(status().isForbidden());
    }

    @Test
    void administradorPuedeRegistrarRetiro() throws Exception {
        when(service.registrarRetiro(any(), eq(1)))
                .thenReturn(new OperacionResponse("MovimientoFinanciero", 11L, "Retiro registrado."));
        mockMvc.perform(post("/api/caja/financiero/retiros")
                        .with(authentication(auth(1, "ADMINISTRADOR")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"idSesionCaja":1,"importe":50.00,"claveIdempotencia":"TEST-CAJA-102-UNIT-RET-A"}
                                """))
                .andExpect(status().isOk());
    }

    @Test
    void vendedorPuedeAbrirSesion() throws Exception {
        when(service.abrirSesion(any(), eq(2)))
                .thenReturn(new OperacionResponse("SesionCaja", 1L, "Sesión de caja abierta."));
        mockMvc.perform(post("/api/caja/financiero/sesiones")
                        .with(authentication(auth(2, "VENDEDOR")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"idCaja":1,"importeInicial":1000.00,"observaciones":"turno",
                                 "claveIdempotencia":"TEST-CAJA-102-UNIT-OPEN-V"}
                                """))
                .andExpect(status().isOk());
    }

    @Test
    void vendedorPuedeCerrarSuSesion() throws Exception {
        when(service.cerrarSesion(eq(5), any(), eq(2)))
                .thenReturn(new CierreSesionResponse(5, new BigDecimal("1000.00"),
                        new BigDecimal("1000.00"), BigDecimal.ZERO, "CERRADA"));
        mockMvc.perform(post("/api/caja/financiero/sesiones/5/cerrar")
                        .with(authentication(auth(2, "VENDEDOR")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"importeContado":1000.00,"claveIdempotencia":"TEST-CAJA-102-UNIT-CLOSE-V"}
                                """))
                .andExpect(status().isOk());
    }

    @Test
    void vendedorPuedeRegistrarCobroDeVenta() throws Exception {
        when(service.registrarPagoVenta(any(), eq(2)))
                .thenReturn(new OperacionResponse("PagoVenta", 1L, "Cobro de venta registrado."));
        mockMvc.perform(post("/api/caja/financiero/pagos-venta")
                        .with(authentication(auth(2, "VENDEDOR")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"idVenta":8,"idMedioPago":1,"idCuentaFinanciera":1,
                                 "importeAplicado":100.00,"importeRecibido":100.00,
                                 "claveIdempotencia":"TEST-CAJA-102-UNIT-PV-V"}
                                """))
                .andExpect(status().isOk());
    }

    @Test
    void vendedorNoPuedeRegistrarPagoDeCompra() throws Exception {
        mockMvc.perform(post("/api/caja/financiero/pagos-compra")
                        .with(authentication(auth(2, "VENDEDOR")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"idCompra":2,"idMedioPago":1,"idCuentaFinanciera":1,
                                 "importe":100.00,"claveIdempotencia":"TEST-CAJA-102-UNIT-PC-V"}
                                """))
                .andExpect(status().isForbidden());
    }

    @Test
    void administradorPuedeRegistrarPagoDeCompra() throws Exception {
        when(service.registrarPagoCompra(any(), eq(1)))
                .thenReturn(new OperacionResponse("PagoCompra", 1L, "Pago de compra registrado."));
        mockMvc.perform(post("/api/caja/financiero/pagos-compra")
                        .with(authentication(auth(1, "ADMINISTRADOR")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"idCompra":2,"idMedioPago":1,"idCuentaFinanciera":1,
                                 "importe":100.00,"claveIdempotencia":"TEST-CAJA-102-UNIT-PC-A"}
                                """))
                .andExpect(status().isOk());
    }

    @Test
    void vendedorPuedeRegistrarGasto() throws Exception {
        when(service.registrarGasto(any(), eq(2)))
                .thenReturn(new OperacionResponse("Gasto", 1L, "Gasto registrado."));
        mockMvc.perform(post("/api/caja/financiero/gastos")
                        .with(authentication(auth(2, "VENDEDOR")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"idCategoriaGasto":1,"concepto":"Limpieza","importe":500.00,
                                 "idMedioPago":1,"idCuentaFinanciera":1,
                                 "claveIdempotencia":"TEST-CAJA-102-UNIT-GASTO-V"}
                                """))
                .andExpect(status().isOk());
    }

    @Test
    void solicitudSinClaveIdempotenciaDevuelve400() throws Exception {
        mockMvc.perform(post("/api/caja/financiero/gastos")
                        .with(authentication(auth(2, "VENDEDOR")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"idCategoriaGasto":1,"concepto":"Limpieza","importe":500.00,
                                 "idMedioPago":1,"idCuentaFinanciera":1}
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void sesionInexistenteDevuelve404() throws Exception {
        when(service.obtenerSesion(999))
                .thenThrow(new CajaFinancieroNotFoundException("La sesión de caja no existe."));
        mockMvc.perform(get("/api/caja/financiero/sesiones/999")
                        .with(authentication(auth(2, "VENDEDOR"))))
                .andExpect(status().isNotFound());
    }

    @Test
    void vendedorPuedeConsultarPendienteDeVenta() throws Exception {
        when(service.pendienteVenta(8))
                .thenReturn(new PendienteVentaDTO(8, new BigDecimal("18000.00"),
                        BigDecimal.ZERO, new BigDecimal("18000.00")));
        mockMvc.perform(get("/api/caja/financiero/ventas/8/pendiente")
                        .with(authentication(auth(2, "VENDEDOR"))))
                .andExpect(status().isOk());
    }

    @Test
    void resumenDevuelveEstructuraSeparada() throws Exception {
        when(service.resumen()).thenReturn(new ResumenFinancieroDTO(
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                List.of(), null, null, LocalDateTime.now()));
        mockMvc.perform(get("/api/caja/financiero/resumen")
                        .with(authentication(auth(1, "ADMINISTRADOR"))))
                .andExpect(status().isOk());
    }

    /* ------------------------------------------------------------------ */
    /* Operativa 10.3                                                      */
    /* ------------------------------------------------------------------ */

    @Test
    void consultaNoPuedeVerOperativaDeCaja() throws Exception {
        for (String path : List.of(
                "/api/caja/financiero/sesiones/historial",
                "/api/caja/financiero/sesiones/10/resumen",
                "/api/caja/financiero/sesiones/10/detalle",
                "/api/caja/financiero/balance",
                "/api/caja/financiero/ventas-cobro",
                "/api/caja/financiero/movimientos")) {
            mockMvc.perform(get(path).with(authentication(auth(3, "CONSULTA"))))
                    .andExpect(status().isForbidden());
        }
    }

    @Test
    void vendedorPuedeVerHistorialDeSesiones() throws Exception {
        when(service.historialSesiones(any(), any(), any(), any())).thenReturn(List.of());
        mockMvc.perform(get("/api/caja/financiero/sesiones/historial")
                        .with(authentication(auth(2, "VENDEDOR"))))
                .andExpect(status().isOk());
    }

    @Test
    void vendedorPuedeVerResumenDeSesion() throws Exception {
        when(service.sesionResumen(10)).thenReturn(new SesionResumenDTO(
                10, 1, "Caja Principal", "ABIERTA", "Test User",
                LocalDateTime.now(), null, new BigDecimal("1000.00"),
                BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("1000.00"),
                null, null, BigDecimal.ZERO, 0, BigDecimal.ZERO, 0,
                BigDecimal.ZERO, 0, BigDecimal.ZERO, BigDecimal.ZERO, 0, 0, null));
        mockMvc.perform(get("/api/caja/financiero/sesiones/10/resumen")
                        .with(authentication(auth(2, "VENDEDOR"))))
                .andExpect(status().isOk());
    }

    @Test
    void resumenDeSesionInexistenteDevuelve404() throws Exception {
        when(service.sesionResumen(999))
                .thenThrow(new CajaFinancieroNotFoundException("La sesión de caja no existe."));
        mockMvc.perform(get("/api/caja/financiero/sesiones/999/resumen")
                        .with(authentication(auth(2, "VENDEDOR"))))
                .andExpect(status().isNotFound());
    }

    @Test
    void vendedorPuedeVerDetalleDeSesion() throws Exception {
        when(service.sesionDetalle(10)).thenReturn(new SesionDetalleDTO(
                null, null, List.of(), List.of(), List.of(), List.of(), List.of()));
        mockMvc.perform(get("/api/caja/financiero/sesiones/10/detalle")
                        .with(authentication(auth(2, "VENDEDOR"))))
                .andExpect(status().isOk());
    }

    @Test
    void vendedorPuedeVerBalance() throws Exception {
        when(service.balance(any(), any())).thenReturn(new BalanceDTO(
                LocalDate.now(), LocalDate.now(), LocalDateTime.now(), BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                List.of(), List.of(), List.of(), List.of()));
        mockMvc.perform(get("/api/caja/financiero/balance")
                        .param("desde", "2026-01-01")
                        .param("hasta", "2026-01-31")
                        .with(authentication(auth(2, "VENDEDOR"))))
                .andExpect(status().isOk());
    }

    @Test
    void balanceConFechaInvalidaDevuelve400() throws Exception {
        mockMvc.perform(get("/api/caja/financiero/balance")
                        .param("desde", "no-es-fecha")
                        .with(authentication(auth(2, "VENDEDOR"))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void vendedorPuedeVerVentasACobrar() throws Exception {
        when(service.listarVentasCobro(any(), any(), any(), any(), eq(true))).thenReturn(List.of());
        mockMvc.perform(get("/api/caja/financiero/ventas-cobro")
                        .with(authentication(auth(2, "VENDEDOR"))))
                .andExpect(status().isOk());
    }

    @Test
    void vendedorPuedeFiltrarMovimientos() throws Exception {
        when(service.listarMovimientos(any(), any(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(List.of());
        mockMvc.perform(get("/api/caja/financiero/movimientos")
                        .param("tipo", "COBRO_VENTA")
                        .param("estado", "CONFIRMADO")
                        .param("desde", "2026-01-01")
                        .param("hasta", "2026-01-31")
                        .with(authentication(auth(2, "VENDEDOR"))))
                .andExpect(status().isOk());
    }
}
