package com.firme38.stock.exception;

import com.firme38.stock.caja.financiero.CajaFinancieroNotFoundException;
import com.firme38.stock.caja.financiero.service.AuditoriaFinancieraFalloService;
import com.firme38.stock.finanzas.FinanzasNotFoundException;
import com.firme38.stock.security.UserPrincipal;
import com.firme38.stock.service.AuthService;
import com.firme38.stock.service.CategoriaService;
import com.firme38.stock.service.ClienteService;
import com.firme38.stock.service.MarcaService;
import com.firme38.stock.service.ProveedorService;
import com.firme38.stock.service.UsuarioService;
import com.firme38.stock.service.VentaService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.sql.SQLException;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @Autowired(required = false)
    private AuditoriaFinancieraFalloService auditoriaFinancieraFalloService;

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<String> handleIllegalArgument(IllegalArgumentException ex) {
        return ResponseEntity.badRequest().body(ex.getMessage());
    }

    @ExceptionHandler(AuthService.CredencialesInvalidasException.class)
    public ResponseEntity<String> handleCredencialesInvalidas(AuthService.CredencialesInvalidasException ex) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(ex.getMessage());
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<String> handleAuthentication(AuthenticationException ex) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body("No autenticado.");
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<String> handleAccessDenied(AccessDeniedException ex, HttpServletRequest request) {
        registrarAccesoDenegadoFinanciero(request);
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body("No tiene permisos para realizar esta acción.");
    }

    @ExceptionHandler(UsuarioService.UsuarioNoEncontradoException.class)
    public ResponseEntity<String> handleUsuarioNoEncontrado(UsuarioService.UsuarioNoEncontradoException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ex.getMessage());
    }

    @ExceptionHandler(UsuarioService.UsuarioDuplicadoException.class)
    public ResponseEntity<String> handleUsuarioDuplicado(UsuarioService.UsuarioDuplicadoException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(ex.getMessage());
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

    @ExceptionHandler(CategoriaService.CategoriaNoEncontradaException.class)
    public ResponseEntity<String> handleCategoriaNoEncontrada(CategoriaService.CategoriaNoEncontradaException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ex.getMessage());
    }

    @ExceptionHandler(CategoriaService.CategoriaDuplicadaException.class)
    public ResponseEntity<String> handleCategoriaDuplicada(CategoriaService.CategoriaDuplicadaException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(ex.getMessage());
    }

    @ExceptionHandler(MarcaService.MarcaNoEncontradaException.class)
    public ResponseEntity<String> handleMarcaNoEncontrada(MarcaService.MarcaNoEncontradaException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ex.getMessage());
    }

    @ExceptionHandler(MarcaService.MarcaDuplicadaException.class)
    public ResponseEntity<String> handleMarcaDuplicada(MarcaService.MarcaDuplicadaException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(ex.getMessage());
    }

    @ExceptionHandler(ClienteService.ClienteNoEncontradoException.class)
    public ResponseEntity<String> handleClienteNoEncontrado(ClienteService.ClienteNoEncontradoException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ex.getMessage());
    }

    @ExceptionHandler(ClienteService.ClienteDuplicadoException.class)
    public ResponseEntity<String> handleClienteDuplicado(ClienteService.ClienteDuplicadoException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(ex.getMessage());
    }

    @ExceptionHandler(ProveedorService.ProveedorDuplicadoException.class)
    public ResponseEntity<String> handleProveedorDuplicado(ProveedorService.ProveedorDuplicadoException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(ex.getMessage());
    }

    @ExceptionHandler(CajaFinancieroNotFoundException.class)
    public ResponseEntity<String> handleCajaFinancieroNoEncontrado(CajaFinancieroNotFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ex.getMessage());
    }

    @ExceptionHandler(FinanzasNotFoundException.class)
    public ResponseEntity<String> handleFinanzasNoEncontrado(FinanzasNotFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ex.getMessage());
    }

    @ExceptionHandler(DataAccessException.class)
    public ResponseEntity<String> handleDataAccess(DataAccessException ex, HttpServletRequest request) {
        String message = extraerMensajeSeguro(ex);
        registrarFalloFinancieroSiCorresponde(request, ex, message);
        return ResponseEntity.status(mapearEstadoSql(extraerCodigoSql(ex))).body(message);
    }

    /**
     * Traduce los codigos de negocio lanzados con THROW por los SPs de finanzas
     * (Etapa 10.4) al estado HTTP correspondiente. Los codigos fuera de rango
     * conservan el comportamiento historico (400) para no romper otros modulos.
     *
     * 54000-54099 -> 400 validacion
     * 54100-54199 -> 409 conflicto / idempotencia
     * 54200-54209 -> 404 inexistente
     * 54210-54299 -> 409 conflicto de estado
     * 54300-54399 -> 403 permisos de negocio
     */
    private HttpStatus mapearEstadoSql(Integer codigo) {
        if (codigo == null) {
            return HttpStatus.BAD_REQUEST;
        }
        if (codigo >= 54000 && codigo <= 54099) {
            return HttpStatus.BAD_REQUEST;
        }
        if (codigo >= 54100 && codigo <= 54199) {
            return HttpStatus.CONFLICT;
        }
        if (codigo >= 54200 && codigo <= 54209) {
            return HttpStatus.NOT_FOUND;
        }
        if (codigo >= 54210 && codigo <= 54299) {
            return HttpStatus.CONFLICT;
        }
        if (codigo >= 54300 && codigo <= 54399) {
            return HttpStatus.FORBIDDEN;
        }
        return HttpStatus.BAD_REQUEST;
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<String> handleMethodNotSupported(HttpRequestMethodNotSupportedException ex) {
        return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED).body("Método HTTP no soportado para este endpoint.");
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<String> handleNoResource(NoResourceFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body("Recurso no encontrado.");
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<String> handleNotReadable(HttpMessageNotReadableException ex) {
        return ResponseEntity.badRequest().body("El cuerpo de la solicitud es inválido o está mal formado.");
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<String> handleMissingParam(MissingServletRequestParameterException ex) {
        return ResponseEntity.badRequest().body("Falta un parámetro requerido: " + ex.getParameterName());
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<String> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        return ResponseEntity.badRequest()
                .body("El parámetro '" + ex.getName() + "' tiene un formato inválido.");
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<String> handleGeneral(Exception ex) {
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body("Error interno del servidor");
    }

    private void registrarFalloFinancieroSiCorresponde(HttpServletRequest request, DataAccessException ex, String mensajeSeguro) {
        if (auditoriaFinancieraFalloService == null || request == null) return;
        String uri = request.getRequestURI();
        if (uri == null || !(uri.contains("/api/caja/financiero") || uri.contains("/api/finanzas"))) return;
        try {
            Integer idUsuario = obtenerUsuarioIdActual();
            Integer codigoError = extraerCodigoSql(ex);
            String operacion = request.getMethod() + " " + uri;
            String detalle = "msg=" + recortarSeguro(mensajeSeguro, 300);
            auditoriaFinancieraFalloService.registrarFallo(idUsuario, operacion, "EndpointFinanciero", null, null, codigoError, detalle);
        } catch (Exception ignored) {
            // Nunca enmascarar la excepción original.
        }
    }

    private void registrarAccesoDenegadoFinanciero(HttpServletRequest request) {
        if (auditoriaFinancieraFalloService == null || request == null) return;
        String uri = request.getRequestURI();
        if (uri == null || !(uri.contains("/api/caja/financiero") || uri.contains("/api/finanzas"))) return;
        try {
            Integer idUsuario = obtenerUsuarioIdActual();
            String operacion = request.getMethod() + " " + uri;
            auditoriaFinancieraFalloService.registrarFallo(idUsuario, operacion, "EndpointFinanciero",
                    null, null, 403, "msg=permiso denegado / no autorizado");
        } catch (Exception ignored) {
            // Nunca enmascarar la excepción original.
        }
    }

    private Integer obtenerUsuarioIdActual() {
        try {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            if (auth != null && auth.getPrincipal() instanceof UserPrincipal up) {
                return up.getId();
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private Integer extraerCodigoSql(Throwable ex) {
        Throwable actual = ex;
        while (actual != null) {
            if (actual instanceof SQLException sqlEx) {
                return sqlEx.getErrorCode();
            }
            actual = actual.getCause();
        }
        return null;
    }

    private String recortarSeguro(String value, int max) {
        if (value == null) return null;
        String v = value.replaceAll("[\\r\\n\\t]+", " ").trim();
        return v.length() > max ? v.substring(0, max) : v;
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
