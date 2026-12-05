package com.firme38.stock.finanzas.controller;

import com.firme38.stock.finanzas.FinanzasNotFoundException;
import com.firme38.stock.finanzas.dto.FinanzasDtos.*;
import com.firme38.stock.finanzas.service.*;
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
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {
        ConciliacionController.class,
        ExtractoController.class,
        CuentasPorPagarController.class,
        ReporteFinancieroController.class,
        AlertaController.class,
        FinanzasCatalogoController.class
})
@Import(SecurityConfig.class)
class FinanzasControllerSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private ConciliacionService conciliacionService;

    @MockBean
    private CuentasPorPagarService cuentasPorPagarService;

    @MockBean
    private FinanzasReporteService reporteService;

    @MockBean
    private FinanzasExportService exportService;

    @MockBean
    private AlertaService alertaService;

    @MockBean
    private FinanzasCatalogoService catalogoService;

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
        mockMvc.perform(get("/api/finanzas/conciliaciones"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void consultaPuedeLeerConciliaciones() throws Exception {
        when(conciliacionService.listar(any(), any(), eq(0), eq(20)))
                .thenReturn(PageResponse.of(List.of(), 0, 20, 0));
        mockMvc.perform(get("/api/finanzas/conciliaciones")
                        .with(authentication(auth(3, "CONSULTA"))))
                .andExpect(status().isOk());
    }

    @Test
    void vendedorNoPuedeLeerConciliaciones() throws Exception {
        mockMvc.perform(get("/api/finanzas/conciliaciones")
                        .with(authentication(auth(2, "VENDEDOR"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void consultaNoPuedeCrearConciliacion() throws Exception {
        mockMvc.perform(post("/api/finanzas/conciliaciones")
                        .with(authentication(auth(3, "CONSULTA")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"idCuentaFinanciera":1,"fechaDesde":"2026-01-01","fechaHasta":"2026-01-31",
                                 "saldoInicialInformado":0,"saldoFinalInformado":0,
                                 "claveIdempotencia":"TEST-104-UNIT-CONC-C"}
                                """))
                .andExpect(status().isForbidden());
    }

    @Test
    void administradorPuedeCrearConciliacion() throws Exception {
        when(conciliacionService.crear(any(), eq(1)))
                .thenReturn(new OperacionResponse("Conciliacion", 1L, "Conciliacion creada.", "BORRADOR"));
        mockMvc.perform(post("/api/finanzas/conciliaciones")
                        .with(authentication(auth(1, "ADMINISTRADOR")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"idCuentaFinanciera":1,"fechaDesde":"2026-01-01","fechaHasta":"2026-01-31",
                                 "saldoInicialInformado":0,"saldoFinalInformado":0,
                                 "claveIdempotencia":"TEST-104-UNIT-CONC-A"}
                                """))
                .andExpect(status().isOk());
    }

    @Test
    void laIdentidadDelUsuarioSaleDelPrincipalYNoDelCuerpo() throws Exception {
        when(conciliacionService.crear(any(), eq(1)))
                .thenReturn(new OperacionResponse("Conciliacion", 1L, "Conciliacion creada.", "BORRADOR"));
        mockMvc.perform(post("/api/finanzas/conciliaciones")
                        .with(authentication(auth(1, "ADMINISTRADOR")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"idUsuario":999,"idCuentaFinanciera":1,"fechaDesde":"2026-01-01",
                                 "fechaHasta":"2026-01-31","saldoInicialInformado":0,"saldoFinalInformado":0,
                                 "claveIdempotencia":"TEST-104-UNIT-IDENTIDAD"}
                                """))
                .andExpect(status().isOk());
        verify(conciliacionService).crear(any(), eq(1));
    }

    @Test
    void conciliacionSinClaveDevuelve400() throws Exception {
        mockMvc.perform(post("/api/finanzas/conciliaciones")
                        .with(authentication(auth(1, "ADMINISTRADOR")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"idCuentaFinanciera":1,"fechaDesde":"2026-01-01","fechaHasta":"2026-01-31",
                                 "saldoInicialInformado":0,"saldoFinalInformado":0}
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void conciliacionInexistenteDevuelve404() throws Exception {
        when(conciliacionService.obtener(999)).thenThrow(new FinanzasNotFoundException("La conciliacion no existe."));
        mockMvc.perform(get("/api/finanzas/conciliaciones/999")
                        .with(authentication(auth(1, "ADMINISTRADOR"))))
                .andExpect(status().isNotFound());
    }

    @Test
    void vendedorNoPuedePrevisualizarExtracto() throws Exception {
        mockMvc.perform(post("/api/finanzas/extractos/previsualizar")
                        .with(authentication(auth(2, "VENDEDOR")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"idCuentaFinanciera":1,"nombreArchivo":"e.csv","contenido":"fecha,importe"}
                                """))
                .andExpect(status().isForbidden());
    }

    @Test
    void administradorPuedePrevisualizarExtracto() throws Exception {
        when(conciliacionService.previsualizar(any(), eq(1))).thenReturn(new ExtractoPreviewDTO(
                "a".repeat(64), LocalDateTime.now().plusMinutes(30),
                "e.csv", "a".repeat(64), 1, 1, 0, 0, List.of(), List.of()));
        mockMvc.perform(post("/api/finanzas/extractos/previsualizar")
                        .with(authentication(auth(1, "ADMINISTRADOR")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"idCuentaFinanciera":1,"nombreArchivo":"e.csv",
                                 "contenido":"fecha;importe;descripcion\\n01/01/2026;100,00;Prueba"}
                                """))
                .andExpect(status().isOk());
    }

    @Test
    void administradorPuedeImportarConToken() throws Exception {
        when(conciliacionService.importar(any(), eq(1)))
                .thenReturn(new ImportacionResultDTO(1, 1, 0, 0, "Extracto importado: 1 fila(s)."));
        String token = "a".repeat(64);
        mockMvc.perform(post("/api/finanzas/extractos/importar")
                        .with(authentication(auth(1, "ADMINISTRADOR")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + token
                                + "\",\"observacion\":\"ok\",\"claveIdempotencia\":\"TEST-IMP-UNIT-1\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void administradorPuedeAnularConciliacion() throws Exception {
        when(conciliacionService.anular(eq(1), any(), eq(1)))
                .thenReturn(new OperacionResponse("Conciliacion", 1L, "Conciliacion anulada.", "ANULADA"));
        mockMvc.perform(post("/api/finanzas/conciliaciones/1/anular")
                        .with(authentication(auth(1, "ADMINISTRADOR")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"motivo":"Duplicada","claveIdempotencia":"TEST-ANULA-UNIT-CONC"}
                                """))
                .andExpect(status().isOk());
    }

    @Test
    void consultaNoPuedeAnularConciliacion() throws Exception {
        mockMvc.perform(post("/api/finanzas/conciliaciones/1/anular")
                        .with(authentication(auth(3, "CONSULTA")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"motivo":"Duplicada","claveIdempotencia":"TEST-ANULA-UNIT-CONC"}
                                """))
                .andExpect(status().isForbidden());
    }

    @Test
    void administradorPuedeRefrescarConciliacion() throws Exception {
        when(conciliacionService.refrescar(eq(1), any(), eq(1)))
                .thenReturn(new ConciliacionRefreshDTO(1, 2, 1, new BigDecimal("10.00"),
                        new BigDecimal("-2.00"), "Borrador refrescado."));
        mockMvc.perform(post("/api/finanzas/conciliaciones/1/refrescar")
                        .with(authentication(auth(1, "ADMINISTRADOR")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"claveIdempotencia":"TEST-REFRESCO-UNIT-CONC"}
                                """))
                .andExpect(status().isOk());
    }

    @Test
    void consultaNoPuedeRefrescarConciliacion() throws Exception {
        mockMvc.perform(post("/api/finanzas/conciliaciones/1/refrescar")
                        .with(authentication(auth(3, "CONSULTA")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"claveIdempotencia":"TEST-REFRESCO-UNIT-CONC"}
                                """))
                .andExpect(status().isForbidden());
    }

    @Test
    void refrescoSinClaveDevuelve400() throws Exception {
        mockMvc.perform(post("/api/finanzas/conciliaciones/1/refrescar")
                        .with(authentication(auth(1, "ADMINISTRADOR")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void desasociacionSinMotivoDevuelve400() throws Exception {
        mockMvc.perform(post("/api/finanzas/conciliaciones/1/items/10/desasociar")
                        .with(authentication(auth(1, "ADMINISTRADOR")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"motivo":"   "}
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void administradorPuedeAnularImportacion() throws Exception {
        when(conciliacionService.anularImportacion(eq(1), any(), eq(1)))
                .thenReturn(new OperacionResponse("ExtractoImportacion", 1L, "Importacion anulada.", "ANULADO"));
        mockMvc.perform(post("/api/finanzas/extractos/1/anular")
                        .with(authentication(auth(1, "ADMINISTRADOR")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"motivo":"Error de carga","claveIdempotencia":"TEST-ANULA-UNIT-IMP"}
                                """))
                .andExpect(status().isOk());
    }

    @Test
    void encargadoStockPuedeLeerYCrearObligaciones() throws Exception {
        when(cuentasPorPagarService.listar(any(), any(), any(), any(), any(), eq(0), eq(20)))
                .thenReturn(PageResponse.of(List.of(), 0, 20, 0));
        when(cuentasPorPagarService.crear(any(), eq(4)))
                .thenReturn(new OperacionResponse("ObligacionProveedor", 1L, "Obligacion creada.", "PENDIENTE"));

        mockMvc.perform(get("/api/finanzas/cuentas-por-pagar")
                        .with(authentication(auth(4, "ENCARGADOSTOCK"))))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/finanzas/cuentas-por-pagar")
                        .with(authentication(auth(4, "ENCARGADOSTOCK")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"idProveedor":1,"fechaEmision":"2026-01-01","fechaVencimiento":"2026-01-31",
                                 "importeOriginal":100.00,"claveIdempotencia":"TEST-104-UNIT-OBL-E"}
                                """))
                .andExpect(status().isOk());
    }

    @Test
    void encargadoStockNoPuedePagarObligacion() throws Exception {
        mockMvc.perform(post("/api/finanzas/cuentas-por-pagar/1/pagar")
                        .with(authentication(auth(4, "ENCARGADOSTOCK")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"idMedioPago":1,"idCuentaFinanciera":1,"importe":10.00,
                                 "claveIdempotencia":"TEST-104-UNIT-PAG-E"}
                                """))
                .andExpect(status().isForbidden());
    }

    @Test
    void administradorPuedePagarObligacion() throws Exception {
        when(cuentasPorPagarService.pagar(eq(1), any(), eq(1)))
                .thenReturn(new OperacionResponse("PagoObligacion", 1L, "Pago registrado.", "CONFIRMADO"));
        mockMvc.perform(post("/api/finanzas/cuentas-por-pagar/1/pagar")
                        .with(authentication(auth(1, "ADMINISTRADOR")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"idMedioPago":1,"idCuentaFinanciera":1,"importe":10.00,
                                 "claveIdempotencia":"TEST-104-UNIT-PAG-A"}
                                """))
                .andExpect(status().isOk());
    }

    @Test
    void consultaNoPuedeGenerarAlertas() throws Exception {
        mockMvc.perform(post("/api/finanzas/alertas/generar")
                        .with(authentication(auth(3, "CONSULTA"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void administradorPuedeGenerarAlertas() throws Exception {
        when(alertaService.generar(1))
                .thenReturn(new OperacionResponse("AlertaSistema", null, "Alertas generadas: 0.", "OK"));
        mockMvc.perform(post("/api/finanzas/alertas/generar")
                        .with(authentication(auth(1, "ADMINISTRADOR"))))
                .andExpect(status().isOk());
    }

    @Test
    void consultaPuedeLeerReportes() throws Exception {
        when(reporteService.resumen(any(), any(), any())).thenReturn(new ResumenFinancieroDTO(
                new PeriodoDTO(LocalDate.now(), LocalDate.now(), LocalDate.now(), LocalDate.now()),
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, null, List.of()));
        mockMvc.perform(get("/api/finanzas/reportes/resumen")
                        .param("periodo", "ULTIMOS_30_DIAS")
                        .with(authentication(auth(3, "CONSULTA"))))
                .andExpect(status().isOk());
    }

    @Test
    void vendedorNoPuedeLeerReportes() throws Exception {
        mockMvc.perform(get("/api/finanzas/reportes/resumen")
                        .with(authentication(auth(2, "VENDEDOR"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void catalogoDeCuentasDisponibleParaConsulta() throws Exception {
        when(catalogoService.cuentas()).thenReturn(List.of());
        mockMvc.perform(get("/api/finanzas/catalogos/cuentas")
                        .with(authentication(auth(3, "CONSULTA"))))
                .andExpect(status().isOk());
    }
}
