package com.firme38.stock.caja.financiero;

/**
 * Recurso financiero inexistente. El manejador central lo traduce a HTTP 404.
 */
public class CajaFinancieroNotFoundException extends RuntimeException {

    public CajaFinancieroNotFoundException(String message) {
        super(message);
    }
}
