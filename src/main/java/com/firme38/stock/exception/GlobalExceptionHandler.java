package com.firme38.stock.exception;

import com.firme38.stock.service.ProveedorService;
import com.firme38.stock.service.VentaService;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.sql.SQLException;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<String> handleIllegalArgument(IllegalArgumentException ex) {
        return ResponseEntity.badRequest().body(ex.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<String> handleValidation(MethodArgumentNotValidException ex) {
        String message = ex.getBindingResult().getFieldErrors().stream()
                .map(FieldError::getDefaultMessage)
                .filter(m -> m != null && !m.isBlank())
                .distinct()
                .reduce((a, b) -> a + "; " + b)
                .orElse("Solicitud inválida");
        return ResponseEntity.badRequest().body(message);
    }

    @ExceptionHandler(VentaService.VentaNoEncontradaException.class)
    public ResponseEntity<String> handleVentaNoEncontrada(VentaService.VentaNoEncontradaException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ex.getMessage());
    }

    @ExceptionHandler(ProveedorService.ProveedorNoEncontradoException.class)
    public ResponseEntity<String> handleProveedorNoEncontrado(ProveedorService.ProveedorNoEncontradoException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ex.getMessage());
    }

    @ExceptionHandler(DataAccessException.class)
    public ResponseEntity<String> handleDataAccess(DataAccessException ex) {
        String message = extraerMensajeSeguro(ex);
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(message);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<String> handleGeneral(Exception ex) {
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body("Error interno del servidor");
    }

    private String extraerMensajeSeguro(Throwable ex) {
        Throwable actual = ex;
        while (actual != null) {
            if (actual instanceof SQLException sqlEx) {
                String msg = sqlEx.getMessage();
                if (msg != null) {
                    String normalizado = msg.trim();
                    // Mensajes de negocio lanzados por SP con THROW son seguros de mostrar
                    // si no exponen estructura interna. Filtramos patrones sensibles.
                    if (!normalizado.isBlank()
                            && !normalizado.contains("permission was denied")
                            && !normalizado.contains("Server]")
                            && !normalizado.contains("SQLServerException")
                            && !normalizado.contains("SELECT ")
                            && !normalizado.contains("INSERT ")
                            && !normalizado.contains("UPDATE ")
                            && !normalizado.contains("DELETE ")
                            && !normalizado.contains("NEXT VALUE")
                            && !normalizado.contains("dbo.")
                            && !normalizado.contains("firme38_app")) {
                        return normalizado;
                    }
                }
            }
            actual = actual.getCause();
        }
        return "No se pudo completar la operación. Verificá los datos e intentá nuevamente.";
    }
}
