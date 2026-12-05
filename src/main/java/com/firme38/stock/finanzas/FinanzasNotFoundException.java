package com.firme38.stock.finanzas;

/**
 * Recurso financiero inexistente en la Etapa 10.4.
 * El manejador central lo traduce a HTTP 404.
 */
public class FinanzasNotFoundException extends RuntimeException {

    public FinanzasNotFoundException(String message) {
        super(message);
    }
}
