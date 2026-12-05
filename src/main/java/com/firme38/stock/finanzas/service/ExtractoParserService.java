package com.firme38.stock.finanzas.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.firme38.stock.finanzas.FinanzasNotFoundException;
import com.firme38.stock.finanzas.dto.FinanzasDtos.ExtractoErrorDTO;
import com.firme38.stock.finanzas.dto.FinanzasDtos.ExtractoFilaPreviewDTO;
import com.firme38.stock.finanzas.dto.FinanzasDtos.ExtractoPreviewDTO;
import com.firme38.stock.finanzas.dto.FinanzasRequests.PreviewExtractoRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.sql.Types;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static com.firme38.stock.finanzas.service.FinanzasJdbc.*;

/**
 * Parser de extractos bancarios en texto (CSV/TSV).
 * Valida el archivo y registra una previsualizacion en el servidor.
 * El cliente solo recibe un token; la importacion usa las filas canonicalizadas
 * persistidas en el servidor, nunca las filas enviadas por el navegador.
 */
@Service
@Transactional(readOnly = true)
public class ExtractoParserService {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int VIGENCIA_PREVIEW_MINUTOS = 30;

    private static final DateTimeFormatter[] FECHAS = {
            DateTimeFormatter.ofPattern("dd/MM/yyyy"),
            DateTimeFormatter.ofPattern("dd-MM-yyyy"),
            DateTimeFormatter.ofPattern("dd/MM/yy"),
            DateTimeFormatter.ofPattern("yyyy-MM-dd"),
            DateTimeFormatter.ofPattern("yyyy/MM/dd"),
            DateTimeFormatter.ofPattern("yyyyMMdd")
    };

    private static final int MAX_FILAS = 5000;

    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    public ExtractoParserService(JdbcTemplate jdbcTemplate, ObjectMapper objectMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public ExtractoPreviewDTO previsualizar(PreviewExtractoRequest request, Integer idUsuario) {
        String cuenta = jdbcTemplate.query(
                "SELECT TOP 1 Estado FROM dbo.CuentaFinanciera WHERE IdCuentaFinanciera = ?",
                rs -> rs.next() ? rs.getString(1) : null,
                request.idCuentaFinanciera());
        if (cuenta == null) {
            throw new FinanzasNotFoundException("La cuenta financiera no existe.");
        }
        if (!"ACTIVA".equals(cuenta)) {
            throw new IllegalArgumentException("La cuenta financiera no esta activa.");
        }

        Set<String> existentes = new HashSet<>(jdbcTemplate.queryForList(
                "SELECT ClaveUnica FROM dbo.ExtractoMovimiento " +
                        "WHERE IdCuentaFinanciera = ? AND Estado IN ('PENDIENTE','CONCILIADO','REVISADO')",
                String.class, request.idCuentaFinanciera()));

        String contenido = request.contenido() == null ? "" : request.contenido();
        String hashArchivo = sha256Hex(contenido);
        List<ExtractoErrorDTO> errores = new ArrayList<>();
        List<ExtractoFilaPreviewDTO> filas = new ArrayList<>();
        Set<String> vistas = new HashSet<>();
        int duplicadas = 0;

        List<String> lineas = contenido.lines().map(String::trim).filter(l -> !l.isEmpty()).toList();
        if (lineas.isEmpty()) {
            return new ExtractoPreviewDTO(null, null, request.nombreArchivo(), hashArchivo, 0, 0, 0, 0,
                    List.of(), List.of(new ExtractoErrorDTO(1, "El archivo no contiene datos.")));
        }

        char delimitador = detectarDelimitador(lineas);
        List<List<String>> celdas = new ArrayList<>();
        for (String linea : lineas) {
            celdas.add(separar(linea, delimitador));
        }

        Map<String, Integer> columnas = new LinkedHashMap<>();
        int indiceInicio = 0;
        if (esCabecera(celdas.get(0))) {
            columnas = mapearColumnas(celdas.get(0));
            indiceInicio = 1;
        }

        int nroFilaDatos = 0;
        for (int i = indiceInicio; i < celdas.size(); i++) {
            nroFilaDatos++;
            int nroFila = i + 1;
            List<String> fila = celdas.get(i);
            if (fila.stream().allMatch(String::isBlank)) {
                continue;
            }
            if (filas.size() >= MAX_FILAS) {
                errores.add(new ExtractoErrorDTO(nroFila, "Se supero el limite de " + MAX_FILAS + " filas."));
                break;
            }
            try {
                ExtractoFilaPreviewDTO parseada = parsearFila(nroFila, fila, columnas);
                if (existentes.contains(parseada.claveUnica()) || !vistas.add(parseada.claveUnica())) {
                    duplicadas++;
                    continue;
                }
                filas.add(parseada);
            } catch (IllegalArgumentException e) {
                errores.add(new ExtractoErrorDTO(nroFila, e.getMessage()));
            }
        }

        String token = null;
        LocalDateTime fechaVencimiento = null;
        if (!filas.isEmpty()) {
            token = generarToken();
            registrarPreview(request, idUsuario, hashArchivo, filas, errores.size(), duplicadas,
                    nroFilaDatos, token);
            fechaVencimiento = LocalDateTime.now().plusMinutes(VIGENCIA_PREVIEW_MINUTOS);
        }

        return new ExtractoPreviewDTO(token, fechaVencimiento, request.nombreArchivo(), hashArchivo, nroFilaDatos,
                filas.size(), errores.size(), duplicadas, filas, errores);
    }

    /**
     * Persiste las filas canonicalizadas en el servidor y devuelve solo el hash del token.
     * Una nueva previsualizacion del mismo usuario/cuenta anula la anterior dentro del SP.
     */
    private void registrarPreview(PreviewExtractoRequest request, Integer idUsuario, String hashArchivo,
                                  List<ExtractoFilaPreviewDTO> filas, int filasError, int duplicadas,
                                  int filasTotal, String token) {
        List<Map<String, Object>> canonical = new ArrayList<>();
        for (ExtractoFilaPreviewDTO fila : filas) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("nroFila", fila.nroFila());
            item.put("fecha", fila.fecha().toString());
            item.put("importe", fila.importe());
            item.put("signo", fila.signo());
            item.put("tipo", fila.tipo());
            item.put("descripcion", fila.descripcion());
            item.put("referencia", fila.referencia());
            item.put("idExterno", fila.idExterno());
            item.put("claveUnica", fila.claveUnica());
            canonical.add(item);
        }

        String filasJson = json(objectMapper, canonical);
        String tokenHash = sha256Hex(token);
        String hashFilas = sha256Hex(filasJson);

        Map<Integer, Integer> outs = Map.of(13, Types.BIGINT);
        call(jdbcTemplate, "{call dbo.SP_Fin_Extracto_Preview_Registrar(?,?,?,?,?,?,?,?,?,?,?,?,?)}",
                List.of(p(Types.INTEGER, idUsuario),
                        p(Types.INTEGER, request.idCuentaFinanciera()),
                        p(Types.VARCHAR, request.nombreArchivo()),
                        p(Types.CHAR, hashArchivo),
                        p(Types.CHAR, hashFilas),
                        p(Types.NVARCHAR, filasJson),
                        p(Types.INTEGER, filasTotal),
                        p(Types.INTEGER, filas.size()),
                        p(Types.INTEGER, filasError),
                        p(Types.INTEGER, duplicadas),
                        p(Types.CHAR, tokenHash),
                        p(Types.INTEGER, VIGENCIA_PREVIEW_MINUTOS)),
                outs, cs -> cs.getLong(13));
    }

    private static String generarToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        StringBuilder hex = new StringBuilder(64);
        for (byte b : bytes) {
            hex.append(String.format("%02x", b));
        }
        return hex.toString();
    }

    private ExtractoFilaPreviewDTO parsearFila(int nroFila, List<String> fila, Map<String, Integer> columnas) {
        String fechaRaw = valor(fila, columnas, "fecha");
        String descripcion = limpiar(valor(fila, columnas, "descripcion"), 300);
        String referencia = limpiar(valor(fila, columnas, "referencia"), 100);
        String idExterno = limpiar(valor(fila, columnas, "idExterno"), 120);
        String tipoRaw = valor(fila, columnas, "tipo");

        LocalDate fecha = parsearFecha(fechaRaw);
        if (fecha == null) {
            throw new IllegalArgumentException("Fecha invalida: " + texto(fechaRaw));
        }

        BigDecimal importe;
        Integer signo;
        String tipo;
        String debito = valor(fila, columnas, "debito");
        String credito = valor(fila, columnas, "credito");
        if (columnas.containsKey("debito") || columnas.containsKey("credito")) {
            BigDecimal deb = parsearImporte(debito);
            BigDecimal cre = parsearImporte(credito);
            if (deb != null && deb.signum() != 0 && (cre == null || cre.signum() == 0)) {
                importe = deb.abs();
                signo = -1;
                tipo = "DEBITO";
            } else if (cre != null && cre.signum() != 0) {
                importe = cre.abs();
                signo = 1;
                tipo = "CREDITO";
            } else {
                throw new IllegalArgumentException("Importe vacio o invalido.");
            }
        } else {
            String importeRaw = valor(fila, columnas, "importe");
            BigDecimal valorImporte = parsearImporte(importeRaw);
            if (valorImporte == null || valorImporte.signum() == 0) {
                throw new IllegalArgumentException("Importe vacio o invalido.");
            }
            signo = inferirSigno(importeRaw, tipoRaw, valorImporte);
            importe = valorImporte.abs();
            tipo = inferirTipo(tipoRaw, signo);
        }

        if (importe.compareTo(new BigDecimal("0.01")) < 0) {
            throw new IllegalArgumentException("El importe debe ser mayor a cero.");
        }
        if (tipo.length() > 30) {
            tipo = tipo.substring(0, 30);
        }

        String claveUnica = claveUnica(fecha, importe, signo, descripcion, referencia, idExterno);
        return new ExtractoFilaPreviewDTO(nroFila, fecha, importe.setScale(2, RoundingMode.HALF_UP), signo,
                tipo, descripcion, referencia, idExterno, claveUnica);
    }

    private static String valor(List<String> fila, Map<String, Integer> columnas, String clave) {
        Integer indice = columnas.get(clave);
        if (indice == null) {
            /* Sin cabecera: posiciones habituales fecha, descripcion, importe. */
            indice = switch (clave) {
                case "fecha" -> 0;
                case "descripcion" -> 1;
                case "importe" -> 2;
                default -> null;
            };
        }
        if (indice == null || indice >= fila.size()) {
            return null;
        }
        String valor = fila.get(indice);
        return valor == null || valor.isBlank() ? null : valor.trim();
    }

    private static boolean esCabecera(List<String> fila) {
        for (String celda : fila) {
            String normal = normalizar(celda);
            if (normal.contains("fecha") || normal.contains("date") || normal.contains("importe")
                    || normal.contains("monto") || normal.contains("descripcion") || normal.contains("concepto")
                    || normal.equals("debito") || normal.equals("credito")) {
                return true;
            }
        }
        return fila.size() > 0 && parsearFecha(fila.get(0)) == null && !fila.get(0).isBlank();
    }

    private static Map<String, Integer> mapearColumnas(List<String> cabecera) {
        Map<String, Integer> columnas = new LinkedHashMap<>();
        for (int i = 0; i < cabecera.size(); i++) {
            String normal = normalizar(cabecera.get(i));
            if (normal.isBlank()) {
                continue;
            }
            if (normal.contains("fecha") || normal.equals("date")) {
                columnas.putIfAbsent("fecha", i);
            } else if (normal.contains("descripcion") || normal.contains("detalle") || normal.contains("concepto")) {
                columnas.putIfAbsent("descripcion", i);
            } else if (normal.equals("debito") || normal.contains("debitos")) {
                columnas.putIfAbsent("debito", i);
            } else if (normal.equals("credito") || normal.contains("creditos")) {
                columnas.putIfAbsent("credito", i);
            } else if (normal.contains("importe") || normal.contains("monto") || normal.equals("valor")) {
                columnas.putIfAbsent("importe", i);
            } else if (normal.contains("referencia") || normal.equals("ref") || normal.contains("comprobante")) {
                columnas.putIfAbsent("referencia", i);
            } else if (normal.contains("id") || normal.contains("operacion") || normal.contains("nro")) {
                columnas.putIfAbsent("idExterno", i);
            } else if (normal.contains("tipo")) {
                columnas.putIfAbsent("tipo", i);
            } else if (normal.contains("signo")) {
                columnas.putIfAbsent("tipo", i);
            }
        }
        return columnas;
    }

    static char detectarDelimitador(List<String> lineas) {
        char[] candidatos = {';', ',', '\t', '|'};
        int[] conteos = new int[candidatos.length];
        int limite = Math.min(lineas.size(), 10);
        for (int i = 0; i < limite; i++) {
            String linea = lineas.get(i);
            for (int c = 0; c < candidatos.length; c++) {
                conteos[c] += contarFueraDeComillas(linea, candidatos[c]);
            }
        }
        int mejor = 0;
        for (int c = 1; c < candidatos.length; c++) {
            if (conteos[c] > conteos[mejor]) {
                mejor = c;
            }
        }
        return conteos[mejor] == 0 ? ',' : candidatos[mejor];
    }

    private static int contarFueraDeComillas(String linea, char delimitador) {
        int total = 0;
        boolean comillas = false;
        for (int i = 0; i < linea.length(); i++) {
            char c = linea.charAt(i);
            if (c == '"') {
                comillas = !comillas;
            } else if (c == delimitador && !comillas) {
                total++;
            }
        }
        return total;
    }

    static List<String> separar(String linea, char delimitador) {
        List<String> celdas = new ArrayList<>();
        StringBuilder actual = new StringBuilder();
        boolean comillas = false;
        for (int i = 0; i < linea.length(); i++) {
            char c = linea.charAt(i);
            if (c == '"') {
                if (comillas && i + 1 < linea.length() && linea.charAt(i + 1) == '"') {
                    actual.append('"');
                    i++;
                } else {
                    comillas = !comillas;
                }
            } else if (c == delimitador && !comillas) {
                celdas.add(actual.toString().trim());
                actual.setLength(0);
            } else {
                actual.append(c);
            }
        }
        celdas.add(actual.toString().trim());
        return celdas;
    }

    static LocalDate parsearFecha(String valor) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        String limpio = valor.trim();
        int espacio = limpio.indexOf(' ');
        if (espacio > 0) {
            limpio = limpio.substring(0, espacio);
        }
        for (DateTimeFormatter formato : FECHAS) {
            try {
                return LocalDate.parse(limpio, formato);
            } catch (DateTimeParseException ignored) {
                // se intenta el siguiente formato
            }
        }
        return null;
    }

    static BigDecimal parsearImporte(String valor) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        String limpio = valor.trim().replaceAll("[\\s\\u00A0]", "");
        boolean negativo = limpio.startsWith("(") && limpio.endsWith(")");
        limpio = limpio.replace("(", "").replace(")", "");
        limpio = limpio.replaceAll("[^0-9,.'\\-]", "");
        if (limpio.isEmpty() || limpio.equals("-") || limpio.equals(".")) {
            return null;
        }
        int ultimaComa = limpio.lastIndexOf(',');
        int ultimoPunto = limpio.lastIndexOf('.');
        if (ultimaComa >= 0 && ultimoPunto >= 0) {
            if (ultimaComa > ultimoPunto) {
                limpio = limpio.replace(".", "").replace(',', '.');
            } else {
                limpio = limpio.replace(",", "");
            }
        } else if (ultimaComa >= 0) {
            int decimales = limpio.length() - ultimaComa - 1;
            if (decimales == 3 && limpio.indexOf(',') == ultimaComa) {
                limpio = limpio.replace(",", "");
            } else {
                limpio = limpio.replace(',', '.');
            }
        } else if (ultimoPunto >= 0) {
            int decimales = limpio.length() - ultimoPunto - 1;
            if (decimales == 3 && limpio.indexOf('.') == ultimoPunto) {
                limpio = limpio.replace(".", "");
            }
        }
        try {
            BigDecimal importe = new BigDecimal(limpio);
            return negativo ? importe.negate() : importe;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Integer inferirSigno(String importeRaw, String tipoRaw, BigDecimal importe) {
        if (importeRaw != null) {
            String limpio = importeRaw.trim();
            if (limpio.startsWith("-") || (limpio.startsWith("(") && limpio.endsWith(")"))) {
                return -1;
            }
        }
        String tipo = normalizar(tipoRaw);
        if (tipo.contains("debito") || tipo.contains("egreso") || tipo.contains("pago") || tipo.contains("retiro")
                || tipo.contains("extraccion")) {
            return -1;
        }
        if (tipo.contains("credito") || tipo.contains("ingreso") || tipo.contains("cobro")
                || tipo.contains("deposito") || tipo.contains("transferencia recibida")) {
            return 1;
        }
        return importe.signum() < 0 ? -1 : 1;
    }

    private static String inferirTipo(String tipoRaw, Integer signo) {
        if (tipoRaw != null && !tipoRaw.isBlank()) {
            return tipoRaw.trim().toUpperCase(Locale.ROOT);
        }
        return signo != null && signo == 1 ? "CREDITO" : "DEBITO";
    }

    static String claveUnica(LocalDate fecha, BigDecimal importe, Integer signo,
                             String descripcion, String referencia, String idExterno) {
        String base = String.join("|",
                fecha.toString(),
                importe.setScale(2, RoundingMode.HALF_UP).toPlainString(),
                String.valueOf(signo),
                normalizar(descripcion),
                normalizar(referencia),
                normalizar(idExterno));
        return sha256Hex(base);
    }

    static String sha256Hex(String valor) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest(valor.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(bytes.length * 2);
            for (byte b : bytes) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 no disponible.", e);
        }
    }

    private static String normalizar(String valor) {
        if (valor == null) {
            return "";
        }
        return valor.trim().toLowerCase(Locale.ROOT)
                .replace('á', 'a').replace('é', 'e').replace('í', 'i')
                .replace('ó', 'o').replace('ú', 'u').replace('ñ', 'n')
                .replaceAll("\\s+", " ");
    }

    private static String limpiar(String valor, int max) {
        if (valor == null) {
            return null;
        }
        String limpio = valor.trim();
        if (limpio.isEmpty()) {
            return null;
        }
        return limpio.length() > max ? limpio.substring(0, max) : limpio;
    }

    private static String texto(String valor) {
        return valor == null || valor.isBlank() ? "(vacia)" : valor.trim();
    }
}
