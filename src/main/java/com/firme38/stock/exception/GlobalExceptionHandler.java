package com.firme38.stock.exception;

import com.firme38.stock.service.ProveedorService;
import com.firme38.stock.service.VentaService;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.sql.SQLException;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<String> handleIllegalArgument(IllegalArgumentException ex) {
        return ResponseEntity.badRequest().body(ex.getMessage());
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
        String message = extraerMensajeSql(ex);
        if (message == null || message.isBlank()) {
            message = "Error al acceder a la base de datos";
        }
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(message);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<String> handleGeneral(Exception ex) {
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body("Error interno del servidor");
    }

    private String extraerMensajeSql(Throwable ex) {
        Throwable actual = ex;
        while (actual != null) {
            if (actual instanceof SQLException sqlEx) {
                String msg = sqlEx.getMessage();
                if (msg != null && !msg.isBlank()) {
                    return msg;
                }
            }
            actual = actual.getCause();
        }
        return ex.getMessage();
    }
}
