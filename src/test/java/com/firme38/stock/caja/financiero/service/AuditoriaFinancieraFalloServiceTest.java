package com.firme38.stock.caja.financiero.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.lang.reflect.Method;
import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Types;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/**
 * Reserva 1 de 10.2.1: prueba unitaria del cliente de auditoria de fallos.
 * Verifica que la escritura use el SP con EXECUTE AS OWNER, que los parametros
 * viajen en el orden correcto, que se saniticen secretos y que un fallo de
 * auditoria nunca enmascare el error original.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AuditoriaFinancieraFalloServiceTest {

    @Mock
    private JdbcTemplate jdbcTemplate;

    @Mock
    private Connection connection;

    @Mock
    private CallableStatement callableStatement;

    private AuditoriaFinancieraFalloService service;

    @BeforeEach
    void setUp() throws Exception {
        service = new AuditoriaFinancieraFalloService(jdbcTemplate);
        when(connection.prepareCall(anyString())).thenReturn(callableStatement);
        when(jdbcTemplate.execute(any(ConnectionCallback.class))).thenAnswer(invocation -> {
            ConnectionCallback<?> callback = invocation.getArgument(0);
            return callback.doInConnection(connection);
        });
    }

    @Test
    void usaTransaccionIndependienteRequiresNew() throws Exception {
        Method method = AuditoriaFinancieraFalloService.class.getMethod("registrarFallo",
                Integer.class, String.class, String.class, String.class, String.class, Integer.class, String.class);
        Transactional tx = method.getAnnotation(Transactional.class);
        assertNotNull(tx, "registrarFallo debe declarar @Transactional");
        assertEquals(Propagation.REQUIRES_NEW, tx.propagation(),
                "La auditoria debe persistir en transaccion independiente");
    }

    @Test
    void invocaSpConParametrosEnOrden() throws Exception {
        service.registrarFallo(8, "REGISTRAR_PAGO_COMPRA", "Compra", "23",
                "TEST-CAJA-1021-CLAVE", 52718, "detalle seguro");

        verify(connection).prepareCall("{call dbo.SP_AuditoriaFinancieraFallo_Registrar(?,?,?,?,?,?,?)}");
        verify(callableStatement).setInt(1, 8);
        verify(callableStatement).setString(2, "REGISTRAR_PAGO_COMPRA");
        verify(callableStatement).setString(3, "Compra");
        verify(callableStatement).setString(4, "23");
        verify(callableStatement).setString(5, "TEST-CAJA-1021-CLAVE");
        verify(callableStatement).setInt(6, 52718);
        verify(callableStatement).setString(7, "detalle seguro");
        verify(callableStatement).execute();
    }

    @Test
    void parametrosOpcionalesNulosViajanComoNull() throws Exception {
        service.registrarFallo(null, "OPERACION", null, null, null, null, null);

        verify(callableStatement).setNull(1, Types.INTEGER);
        verify(callableStatement).setString(2, "OPERACION");
        verify(callableStatement).setNull(3, Types.VARCHAR);
        verify(callableStatement).setNull(4, Types.VARCHAR);
        verify(callableStatement).setNull(5, Types.VARCHAR);
        verify(callableStatement).setNull(6, Types.INTEGER);
        verify(callableStatement).setNull(7, Types.VARCHAR);
    }

    @Test
    void saneaSecretosYNormalizaEspacios() throws Exception {
        service.registrarFallo(1, "PAGO", "Compra", "1", "k",
                50000, "password=Secreta123 token: abcd JWT=zzz\n\tresto  ok");

        ArgumentCaptor<String> detalle = ArgumentCaptor.forClass(String.class);
        verify(callableStatement).setString(eq(7), detalle.capture());
        String valor = detalle.getValue();

        assertFalse(valor.contains("Secreta123"), "No debe persistir el password");
        assertFalse(valor.contains("abcd"), "No debe persistir el token");
        assertFalse(valor.contains("zzz"), "No debe persistir el JWT");
        assertTrue(valor.contains("[REDACTED]"), "Debe marcar los valores redactados");
        assertFalse(valor.contains("\n"), "No debe contener saltos de linea");
        assertFalse(valor.contains("\t"), "No debe contener tabulaciones");
    }

    @Test
    void recortaCamposALongitudDeColumna() throws Exception {
        String operacion = "X".repeat(150);
        String entidad = "Y".repeat(150);
        String idEntidad = "Z".repeat(150);
        String clave = "K".repeat(150);

        service.registrarFallo(1, operacion, entidad, idEntidad, clave, 1, "detalle");

        ArgumentCaptor<String> op = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> ent = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> ide = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> key = ArgumentCaptor.forClass(String.class);
        verify(callableStatement).setString(eq(2), op.capture());
        verify(callableStatement).setString(eq(3), ent.capture());
        verify(callableStatement).setString(eq(4), ide.capture());
        verify(callableStatement).setString(eq(5), key.capture());

        assertEquals(100, op.getValue().length());
        assertEquals(100, ent.getValue().length());
        assertEquals(100, ide.getValue().length());
        assertEquals(100, key.getValue().length());
    }

    @Test
    void falloDeAuditoriaNoEnmascaraErrorOriginal() throws Exception {
        when(callableStatement.execute()).thenThrow(new SQLException("permiso denegado"));

        assertDoesNotThrow(() -> service.registrarFallo(1, "PAGO", "Compra", "1", "k", 50000, "detalle"),
                "Un fallo al auditar nunca debe propagarse al flujo principal");
        verify(callableStatement).execute();
    }
}
