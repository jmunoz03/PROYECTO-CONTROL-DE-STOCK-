package com.firme38.stock.caja.controller;

import com.firme38.stock.caja.dto.CajaDiagnosticoDTO;
import com.firme38.stock.caja.service.CajaDiagnosticoService;
import com.firme38.stock.caja.util.CajaCalculadora;
import com.firme38.stock.configuracion.service.ConfiguracionNegocioService;
import com.firme38.stock.report.export.ReporteExportService;
import com.firme38.stock.security.AuthUserService;
import com.firme38.stock.security.JwtService;
import com.firme38.stock.security.SecurityConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = CajaDiagnosticoController.class)
@Import(SecurityConfig.class)
class CajaDiagnosticoControllerSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private CajaDiagnosticoService service;

    @MockBean
    private ReporteExportService exportService;

    @MockBean
    private ConfiguracionNegocioService configService;

    @MockBean
    private JwtService jwtService;

    @MockBean
    private AuthUserService authUserService;

    @Test
    void sinTokenDevuelve401() throws Exception {
        mockMvc.perform(get("/api/caja/diagnostico"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(roles = "VENDEDOR")
    void vendedorDevuelve403() throws Exception {
        mockMvc.perform(get("/api/caja/diagnostico"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ENCARGADOSTOCK")
    void encargadoStockDevuelve403() throws Exception {
        mockMvc.perform(get("/api/caja/diagnostico"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMINISTRADOR")
    void administradorDevuelve200() throws Exception {
        when(service.obtener(isNull(), isNull(), isNull())).thenReturn(diagnosticoVacio());
        mockMvc.perform(get("/api/caja/diagnostico"))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "CONSULTA")
    void consultaDevuelve200() throws Exception {
        when(service.obtener(isNull(), isNull(), isNull())).thenReturn(diagnosticoVacio());
        mockMvc.perform(get("/api/caja/diagnostico"))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "ADMINISTRADOR")
    void fechaInvalidaDevuelve400() throws Exception {
        when(service.obtener(any(), any(), any()))
                .thenThrow(new IllegalArgumentException("La fecha 'desde' no puede ser posterior a 'hasta'."));
        mockMvc.perform(get("/api/caja/diagnostico")
                        .param("periodo", "PERSONALIZADO")
                        .param("desde", "2026-12-10")
                        .param("hasta", "2026-12-01"))
                .andExpect(status().isBadRequest());
    }

    private CajaDiagnosticoDTO diagnosticoVacio() {
        return CajaCalculadora.calcular(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30), List.of(), List.of());
    }
}
