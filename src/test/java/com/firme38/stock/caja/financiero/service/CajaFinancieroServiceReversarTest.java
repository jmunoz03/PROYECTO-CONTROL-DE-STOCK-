package com.firme38.stock.caja.financiero.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.firme38.stock.caja.financiero.dto.CajaFinancieroDtos.OperacionResponse;
import com.firme38.stock.caja.financiero.dto.CajaFinancieroRequests.ReversionRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.Types;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/**
 * Reserva 1 de 10.2.1: el SP_Caja_ReversarMovimiento tiene el OUTPUT en la
 * posicion 5 y un parametro de entrada posterior (posicion 6). El helper
 * generico no puede saltear esa posicion, por eso el servicio usa un
 * CallableStatement explicito. Estas pruebas fijan ese contrato.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class CajaFinancieroServiceReversarTest {

    @Mock
    private JdbcTemplate jdbcTemplate;

    @Mock
    private Connection connection;

    @Mock
    private CallableStatement callableStatement;

    private CajaFinancieroService service;

    @BeforeEach
    void setUp() throws Exception {
        service = new CajaFinancieroService(jdbcTemplate, new ObjectMapper());
        when(connection.prepareCall(anyString())).thenReturn(callableStatement);
        when(jdbcTemplate.execute(any(ConnectionCallback.class))).thenAnswer(invocation -> {
            ConnectionCallback<?> callback = invocation.getArgument(0);
            return callback.doInConnection(connection);
        });
        when(callableStatement.getLong(5)).thenReturn(77L);
    }

    @Test
    void asignaOutputEnPosicion5YSesionOpcionalNulaEnPosicion6() throws Exception {
        ReversionRequest request = new ReversionRequest("motivo de prueba", "TEST-CAJA-1021-REV-1", null);

        OperacionResponse response = service.reversarMovimiento(42L, request, 1);

        verify(connection).prepareCall("{call dbo.SP_Caja_ReversarMovimiento(?,?,?,?,?,?)}");
        verify(callableStatement).setLong(1, 42L);
        verify(callableStatement).setInt(2, 1);
        verify(callableStatement).setString(3, "motivo de prueba");
        verify(callableStatement).setString(4, "TEST-CAJA-1021-REV-1");
        verify(callableStatement).registerOutParameter(5, Types.BIGINT);
        verify(callableStatement).setNull(6, Types.INTEGER);
        verify(callableStatement).execute();
        verify(callableStatement).getLong(5);

        assertNotNull(response);
        assertEquals("MovimientoFinanciero", response.entidad());
        assertEquals(77L, response.id());
    }

    @Test
    void asignaSesionDeReversionCuandoSeInforma() throws Exception {
        ReversionRequest request = new ReversionRequest("motivo", "TEST-CAJA-1021-REV-2", 10);

        service.reversarMovimiento(42L, request, 8);

        verify(callableStatement).registerOutParameter(5, Types.BIGINT);
        verify(callableStatement).setInt(6, 10);
        verify(callableStatement, never()).setNull(eq(6), any(Integer.class));
    }
}
